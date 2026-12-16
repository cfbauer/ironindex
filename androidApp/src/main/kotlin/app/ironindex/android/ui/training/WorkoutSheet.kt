package app.ironindex.android.ui.training

import androidx.compose.foundation.background
import app.ironindex.android.ui.theme.SheetMainActionStyle
import app.ironindex.android.ui.theme.SheetActionStyle
import app.ironindex.android.ui.exercises.CategoryDot
import androidx.compose.ui.semantics.heading
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.format.dayTitle
import app.ironindex.android.ui.format.dotText
import app.ironindex.android.ui.format.listText
import app.ironindex.android.ui.theme.IronShapes
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.model.LoggedSet

/** One exercise in the workout sheet. */
private data class SheetExercise(val id: Long, val counted: Int, val complete: Int, val planned: Int)

/** The day's exercises in position order (minimum id), with the current one added at the end if it has no sets yet. */
private fun dayOrder(daySets: List<LoggedSet>, current: Long): List<SheetExercise> {
    val byExercise = daySets.groupBy { it.exerciseId }
    val logged = daySets.sortedBy { it.id }.map { it.exerciseId }.distinct()
    val ids = if (current in logged) logged else logged + current
    return ids.map { id ->
        val sets = byExercise[id].orEmpty()
        SheetExercise(id, sets.count { it.isCounted }, sets.count { it.isComplete }, sets.count { it.isPending })
    }
}

/**
 * The slim workout bar pinned to the training screen's bottom edge (FR-010b, Detail §4.1): `Workout · n of m` with a
 * drag handle and no date. TalkBack reads it as one button ("Workout, exercise 2 of 5, open"). Tapping it opens the
 * workout sheet.
 */
@Composable
fun WorkoutBar(
    viewModel: TrainingViewModel,
    onSwitchExercise: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onGoToDayView: () -> Unit,
) {
    val daySets by viewModel.allDaySets.collectAsStateWithLifecycle()
    val current = viewModel.exercise.collectAsStateWithLifecycle().value?.id ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    val order = dayOrder(daySets, current)
    val position = order.indexOfFirst { it.id == current } + 1
    val description = stringResource(R.string.workout_bar_description, position, order.size)

    Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = IronTheme.spacing.workoutBar)
                .clickable { open = true }
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick { open = true; true }
                },
        ) {
            Column(Modifier.padding(start = 20.dp, end = 8.dp)) {
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .size(width = 32.dp, height = 4.dp)
                        .clip(IronTheme.shapes.full)
                        .background(MaterialTheme.colorScheme.outline)
                        .align(Alignment.CenterHorizontally),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.workout_bar), style = MaterialTheme.typography.titleSmall)
                    Text(
                        " " + stringResource(R.string.workout_bar_position, position, order.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(painterResource(R.drawable.ic_expand_less), contentDescription = null)
                }
            }
        }
    }

    if (open) {
        WorkoutSheet(
            viewModel = viewModel,
            order = order,
            current = current,
            onSwitch = { id ->
                open = false
                if (id != current) onSwitchExercise(id)
            },
            onAddExercise = {
                open = false
                onAddExercise()
            },
            onGoToDayView = {
                open = false
                onGoToDayView()
            },
            onDismiss = { open = false },
        )
    }
}

/**
 * The workout sheet (Detail §4.1, logging design): opened fully, with the date being logged as its header ("Today" on
 * the current date, else the date; never "Yesterday" or "Tomorrow"), the day's exercises with their category and set
 * counts, the current one outlined, then *Add exercise* and *Go to day view*.
 */
@Suppress("LongParameterList")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutSheet(
    viewModel: TrainingViewModel,
    order: List<SheetExercise>,
    current: Long,
    onSwitch: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onGoToDayView: () -> Unit,
    onDismiss: () -> Unit,
) {
    val date by viewModel.date.collectAsStateWithLifecycle()
    val today = viewModel.today()
    val title = dayTitle(date, today)
    val isToday = date == today
    val header = if (isToday) title.title else title.fullDate
    val spokenHeader = if (isToday) title.spoken else title.fullDate
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = IronShapes.sheet,
        containerColor = with(MaterialTheme.colorScheme) {
            if (IronTheme.colors.isDark) surfaceContainer else surfaceContainerLow
        },
    ) {
        Column(Modifier.padding(bottom = 16.dp)) {
            Text(
                header,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(start = SHEET_TEXT_INSET, end = SHEET_TEXT_INSET, bottom = 10.dp)
                    .semantics {
                        heading()
                        contentDescription = spokenHeader
                    },
            )
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(order, key = { it.id }) { item ->
                    SheetRow(
                        name = viewModel.exerciseName(item.id),
                        category = viewModel.exerciseCategory(item.id),
                        item = item,
                        selected = item.id == current,
                    ) { onSwitch(item.id) }
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SheetActions(onAddExercise = onAddExercise, onGoToDayView = onGoToDayView)
        }
    }
}

/** *Add exercise* and *Go to day view*: 48 dp pills sharing the row, stacked when each would be under 140 dp. */
@Composable
private fun SheetActions(onAddExercise: () -> Unit, onGoToDayView: () -> Unit) {
    val add: @Composable (Modifier) -> Unit = { modifier ->
        Button(
            onClick = onAddExercise,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = SHEET_ACTION_PADDING,
            modifier = modifier.heightIn(min = IronTheme.spacing.secondaryButton),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.workout_sheet_add),
                style = SheetMainActionStyle,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    val dayView: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(
            onClick = onGoToDayView,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            contentPadding = SHEET_ACTION_PADDING,
            modifier = modifier.heightIn(min = IronTheme.spacing.secondaryButton),
        ) { Text(stringResource(R.string.workout_sheet_day_view), style = SheetActionStyle) }
    }
    BoxWithConstraints(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
        val gap = IronTheme.spacing.inCardBlockGap
        if (maxWidth >= SHEET_ACTION_MIN * 2 + gap) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                add(Modifier.weight(1f))
                dayView(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                add(Modifier.fillMaxWidth())
                dayView(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SheetRow(
    name: String,
    category: SheetCategory?,
    item: SheetExercise,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val counts = buildList {
        add(pluralStringResource(R.plurals.sets_count, item.counted, item.counted))
        if (item.complete > 0) {
            val total = item.counted + item.planned
            add(pluralStringResource(R.plurals.track_counts_complete, total, item.complete, total))
        }
        if (item.planned > 0) add(pluralStringResource(R.plurals.track_counts_planned, item.planned, item.planned))
    }.let { dotText(it) }
    val currentLabel = stringResource(R.string.workout_sheet_current)
    val spoken = listText(listOfNotNull(name, category?.name, counts, currentLabel))
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .heightIn(min = SHEET_ROW_HEIGHT)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier
                        .background(scheme.surfaceContainerHighest)
                        .border(2.dp, IronTheme.colors.rowSelectedOutline, shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .semantics {
                this.selected = selected
                if (selected) contentDescription = spoken
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            if (category != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CategoryDot(category.colour)
                    Text(category.name, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
        Text(counts, style = IronTheme.numerals.sheetCount, color = scheme.onSurface)
    }
}

// Logging design: the header and rows' text 24 dp from the sheet's sides, 64 dp rows, actions at least 140 dp wide.
private val SHEET_TEXT_INSET = 24.dp
private val SHEET_ROW_HEIGHT = 64.dp
private val SHEET_ACTION_MIN = 140.dp
private val SHEET_ACTION_PADDING = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
