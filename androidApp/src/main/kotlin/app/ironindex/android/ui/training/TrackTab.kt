package app.ironindex.android.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.components.NumberStepper
import app.ironindex.android.ui.components.ReorderableList
import app.ironindex.android.ui.components.SetFields
import app.ironindex.android.ui.components.SetCompletion
import app.ironindex.android.ui.components.SetRow
import app.ironindex.android.ui.format.setValues
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.model.DistanceUnit

/**
 * The Track tab (Detail §4.2, FR-011): fields for the exercise type with the unit as a label, steppers by the
 * exercise's increment, Save / Clear (Update / Delete with a set selected), then the day's sets with comment buttons,
 * drag and Move up / Move down. After a save the list scrolls to the saved row.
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

    var order by remember(sets) { mutableStateOf(sets) }
    ReorderableList(
        items = order,
        key = { it.id },
        state = listState,
        onMove = { from, to ->
            order = order.toMutableList().apply { add(to, removeAt(from)) }
            viewModel.reorderSets(order.map { it.id })
        },
        contentPadding = PaddingValues(bottom = 24.dp),
        header = {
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
                    onSave = viewModel::save,
                    onClear = { if (selected != null) confirmDelete = true else viewModel.clear() },
                )
                CompletionCounts(sets = sets, markSetsComplete = settings.markSetsComplete)
                if (sets.isEmpty()) {
                    Text(
                        stringResource(R.string.track_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
        },
    ) { set, index, handle, moveActions ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, end = IronTheme.spacing.screenMargin),
        ) {
            handle()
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
                modifier = Modifier.weight(1f).then(moveActions),
            )
        }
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

/** Save / Clear, or Update / Delete while a set is selected (Detail §4.2). */
@Composable
private fun Actions(editing: Boolean, onSave: () -> Unit, onClear: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 16.dp)) {
        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
        ) {
            Text(
                stringResource(if (editing) R.string.track_update else R.string.track_save).uppercase(),
                style = IronTheme.numerals.saveLabel,
            )
        }
        OutlinedButton(
            onClick = onClear,
            colors = if (editing) {
                ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            } else {
                ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
            },
            modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
        ) {
            Text(
                stringResource(if (editing) R.string.track_delete else R.string.track_clear).uppercase(),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
