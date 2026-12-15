package app.ironindex.android.ui.training

import androidx.compose.foundation.background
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
    val title = dayTitle(date, viewModel.today())
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = IronShapes.sheet,
        containerColor = with(MaterialTheme.colorScheme) {
            if (IronTheme.colors.isDark) surfaceContainer else surfaceContainerLow
        },
    ) {
        Column(Modifier.padding(horizontal = IronTheme.spacing.screenMargin).padding(bottom = 16.dp)) {
            // The header shows the date being logged, using the Home title rule (Detail §4.1).
            Text(title.title, style = MaterialTheme.typography.headlineSmall)
            if (title.isRelative) {
                Text(
                    title.fullDate,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.padding(vertical = 12.dp).heightIn(max = 420.dp)) {
                items(order, key = { it.id }) { item ->
                    SheetRow(viewModel.exerciseName(item.id), item, selected = item.id == current) { onSwitch(item.id) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onAddExercise,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.secondaryButton),
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Text(stringResource(R.string.workout_sheet_add), modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedButton(
                    onClick = onGoToDayView,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.secondaryButton),
                ) { Text(stringResource(R.string.workout_sheet_day_view)) }
            }
        }
    }
}

@Composable
private fun SheetRow(name: String, item: SheetExercise, selected: Boolean, onClick: () -> Unit) {
    val counts = buildList {
        add(pluralStringResource(R.plurals.sets_count, item.counted, item.counted))
        if (item.complete > 0) {
            val total = item.counted + item.planned
            add(pluralStringResource(R.plurals.track_counts_complete, total, item.complete, total))
        }
        if (item.planned > 0) add(pluralStringResource(R.plurals.track_counts_planned, item.planned, item.planned))
    }.let { dotText(it) }
    val currentLabel = stringResource(R.string.workout_sheet_current)
    val spoken = listText(listOf(name, counts, currentLabel))
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowOneLine)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) scheme.secondaryContainer else scheme.surface.copy(alpha = 0f))
            .clickable(onClick = onClick)
            .semantics {
                this.selected = selected
                if (selected) contentDescription = spoken
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            counts,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        )
    }
}
