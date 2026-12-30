package app.liftmatrix.android.ui.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.perf.BenchmarkTags
import app.liftmatrix.android.perf.Interaction
import app.liftmatrix.android.perf.Interactions
import app.liftmatrix.android.perf.endsInteractionWhenDrawn
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.ReorderableList
import app.liftmatrix.android.ui.components.SetCompletion
import app.liftmatrix.android.ui.components.SetFields
import app.liftmatrix.android.ui.components.SetRow
import app.liftmatrix.android.ui.format.setValues
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.STEPPER_RESTACK_FONT_SCALE

/**
 * The Track tab (Detail §4.2, FR-011, logging design): a card per field with the unit in its label, steppers by the
 * exercise's increment, Save / Clear (Update / Delete with a set selected), then, under a divider, the day's sets with
 * comment buttons, press-and-hold drag and Move up / Move down. After a save the list scrolls to the saved row.
 */
@Suppress("LongMethod")
@Composable
fun TrackTab(
    viewModel: TrainingViewModel,
    exercise: TrainingExercise,
    settings: TrackSettings,
    scrollToSetId: Long?,
    scrollRequest: Int,
) {
    val sets by viewModel.daySets.collectAsStateWithLifecycle()
    val comments by viewModel.dayComments.collectAsStateWithLifecycle()
    val selected = viewModel.selectedSetId
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var commentFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(scrollRequest, sets) {
        val index = sets.indexOfFirst { it.id == scrollToSetId }
        if (scrollRequest > 0 && index >= 0) listState.animateScrollToItem(index + 1)
    }

    // A timed Save ends when the list is first drawn with the set it saved (T181): [scrollRequest] counts saves.
    var savesBeforeTap by remember { mutableIntStateOf(-1) }
    val saveShown = savesBeforeTap >= 0 && scrollRequest > savesBeforeTap && sets.any { it.id == scrollToSetId }

    var order by remember(sets) { mutableStateOf(sets) }
    ReorderableList(
        items = order,
        key = { it.id },
        state = listState,
        modifier = Modifier.endsInteractionWhenDrawn(Interaction.SET_SAVE, saveShown),
        onMove = { from, to ->
            order = order.toMutableList().apply { add(to, removeAt(from)) }
            viewModel.reorderSets(order.map { it.id })
        },
        contentPadding = PaddingValues(bottom = LIST_BOTTOM),
        // No handle: press and hold a row to drag it (Detail §4.2, logging design). Move up / Move down stay.
        dragOnLongPress = true,
        header = {
            Column {
                Column(Modifier.padding(horizontal = IronTheme.spacing.screenMargin)) {
                    SetFields(
                        form = viewModel,
                        type = exercise.type,
                        weightUnit = exercise.weightUnit,
                        weightIncrement = exercise.weightIncrement,
                        numbers = viewModel.numbers,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Actions(
                        editing = selected != null,
                        onSave = {
                            savesBeforeTap = scrollRequest
                            Interactions.begin(Interaction.SET_SAVE)
                            viewModel.save()
                        },
                        onClear = { if (selected != null) confirmDelete = true else viewModel.clear() },
                    )
                    CompletionCounts(sets = sets, markSetsComplete = settings.markSetsComplete)
                }
                HorizontalDivider(Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(LIST_TOP))
                if (sets.isEmpty()) {
                    Text(
                        stringResource(R.string.track_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin, vertical = 16.dp),
                    )
                }
            }
        },
    ) { set, index, _, moveActions ->
        SetRow(
            number = index + 1,
            values = setValues(set.values, exercise.type, exercise.weightUnit, viewModel.numbers),
            isPersonalRecord = set.isPersonalRecord,
            isPlanned = set.isPending,
            isSelected = set.id == selected,
            hasComment = set.id in comments,
            onCommentClick = { commentFor = set.id },
            completion = if (settings.markSetsComplete) {
                SetCompletion(set.isComplete) { viewModel.setComplete(set, it) }
            } else {
                null
            },
            onClick = { viewModel.select(set) },
            modifier = Modifier
                .padding(horizontal = LIST_SIDE, vertical = ROW_GAP / 2)
                .then(moveActions),
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.track_delete_title),
            message = stringResource(R.string.track_delete_message),
            confirmLabel = stringResource(R.string.track_delete),
            destructive = true,
            onConfirm = {
                viewModel.deleteSelected()
                confirmDelete = false
            },
            onDismiss = { confirmDelete = false },
        )
    }
    commentFor?.let { setId ->
        val number = sets.indexOfFirst { it.id == setId } + 1
        SetCommentDialog(
            setNumber = number,
            existing = comments[setId],
            onSave = { viewModel.saveComment(setId, it) },
            onDelete = { viewModel.deleteComment(setId) },
            onDismiss = { commentFor = null },
        )
    }
}

/**
 * Save / Clear, or Update / Delete while a set is selected (Detail §4.2). Save takes two thirds of the row; Clear has a
 * 1 dp outline border, and Delete an error-coloured border and label. At ≥ 150 % font scale the two stack full width
 * (logging design, "Logging at 200% text").
 */
@Composable
private fun Actions(editing: Boolean, onSave: () -> Unit, onClear: () -> Unit) {
    val stacked = LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE
    val gap = Arrangement.spacedBy(IronTheme.spacing.inCardBlockGap)
    val top = Modifier.padding(top = ACTIONS_TOP)
    if (stacked) {
        Column(verticalArrangement = gap, modifier = top) {
            SaveButton(editing, onSave, Modifier.fillMaxWidth())
            ClearButton(editing, onClear, Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = gap, modifier = top) {
            SaveButton(editing, onSave, Modifier.weight(2f))
            ClearButton(editing, onClear, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SaveButton(editing: Boolean, onSave: () -> Unit, modifier: Modifier) {
    Button(
        onClick = onSave,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = ACTION_PADDING,
        modifier = modifier.testTag(BenchmarkTags.TRACK_SAVE).heightIn(min = IronTheme.spacing.primaryButton),
    ) {
        Text(
            stringResource(if (editing) R.string.track_update else R.string.track_save),
            style = IronTheme.numerals.saveLabel,
        )
    }
}

@Composable
private fun ClearButton(editing: Boolean, onClear: () -> Unit, modifier: Modifier) {
    val colour = if (editing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val edge = if (editing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    OutlinedButton(
        onClick = onClear,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colour),
        border = BorderStroke(1.dp, edge),
        contentPadding = ACTION_PADDING,
        modifier = modifier.heightIn(min = IronTheme.spacing.primaryButton),
    ) {
        Text(
            stringResource(if (editing) R.string.track_delete else R.string.track_clear),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

// Logging design: Save / Clear 10 dp below the cards with 16 dp side padding; the set list 4 dp below its divider,
// 8 dp from the screen's sides, 4 dp between rows and 16 dp at the end.
private val ACTIONS_TOP = 10.dp
private val ACTION_PADDING = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
private val LIST_TOP = 2.dp
private val LIST_SIDE = 8.dp
private val ROW_GAP = 4.dp
private val LIST_BOTTOM = 16.dp
