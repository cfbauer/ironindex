package app.ironindex.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme

/** A set the user can tick: its id and its row text ("100 kg × 5"). */
@Immutable
data class SelectableSet(val id: Long, val label: String)

/**
 * One exercise heading and its sets, in day order. An exercise with no sets (a routine's *Don't populate* exercise) is
 * ticked through its heading alone, by [headingId].
 */
@Immutable
data class SelectableExercise(val id: Long, val name: String, val sets: List<SelectableSet>) {
    /** The id that stands for this exercise in a selection when it has no sets: negative, so never a set's id. */
    val headingId: Long get() = -(id + 1)

    /** What ticking this exercise's heading ticks: its sets, or the heading itself when it has none. */
    val tickIds: Set<Long> get() = if (sets.isEmpty()) setOf(headingId) else sets.map { it.id }.toSet()
}

/**
 * Which sets are ticked in a set selection dialog (Detail §7). Opens with every set ticked; an exercise heading ticks
 * or unticks all its sets; the headings and the select-all box follow the sets.
 */
@Immutable
data class SetSelection(val exercises: List<SelectableExercise>, val selected: Set<Long>) {
    private val allIds: Set<Long> get() = exercises.flatMap { it.tickIds }.toSet()

    val allState: ToggleableState get() = stateOf(allIds)

    /** How many sets there are to tick, for the select-all row. */
    val setCount: Int get() = exercises.sumOf { it.sets.size }

    fun exerciseState(exercise: SelectableExercise): ToggleableState = stateOf(exercise.tickIds)

    /** Whether [exercise] has anything ticked: any of its sets, or its heading when it has none. */
    fun isTicked(exercise: SelectableExercise): Boolean = exercise.tickIds.any { it in selected }

    fun toggleSet(id: Long): SetSelection = copy(selected = if (id in selected) selected - id else selected + id)

    /** Unticks every set of [exercise] if all are ticked; otherwise ticks them all. */
    fun toggleExercise(exercise: SelectableExercise): SetSelection {
        val ids = exercise.tickIds
        return copy(selected = if (selected.containsAll(ids)) selected - ids else selected + ids)
    }

    fun toggleAll(): SetSelection = copy(selected = if (selected.containsAll(allIds)) emptySet() else allIds)

    private fun stateOf(ids: Set<Long>): ToggleableState = when {
        ids.isNotEmpty() && selected.containsAll(ids) -> ToggleableState.On
        ids.none { it in selected } -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }

    companion object {
        /** Every set ticked, as every set selection dialog opens. */
        fun allSelected(exercises: List<SelectableExercise>): SetSelection =
            SetSelection(exercises, exercises.flatMap { it.tickIds }.toSet())
    }
}

/**
 * The set selection dialog shared by copy, move, replace-exercise, routine-apply and share (Detail §7). Buttons:
 * Cancel, an optional middle button ([middleLabel]: Edit, or Options when sharing) and the action ([actionLabel]:
 * Copy, Move, Share, OK). The action is disabled while nothing is ticked. [subtitle] goes under the title. The
 * select-all row says how many sets there are ("Select all · 15 sets", design "Calendar — states"), or
 * [selectAllLabel] when given.
 */
@Suppress("LongParameterList") // Every argument is a separate part of the dialog.
@Composable
fun SetSelectionDialog(
    title: String,
    selection: SetSelection,
    onSelectionChange: (SetSelection) -> Unit,
    actionLabel: String,
    onAction: (selectedIds: Set<Long>) -> Unit,
    onDismiss: () -> Unit,
    middleLabel: String? = null,
    onMiddle: (() -> Unit)? = null,
    subtitle: String? = null,
    selectAllLabel: String? = null,
) {
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                item {
                    CheckRow(
                        label = selectAllLabel
                            ?: pluralStringResource(R.plurals.select_all_sets, selection.setCount, selection.setCount),
                        state = selection.allState,
                        heading = true,
                        onToggle = { onSelectionChange(selection.toggleAll()) },
                    )
                    HorizontalDivider()
                }
                selection.exercises.forEach { exercise ->
                    item(key = "exercise-${exercise.id}") {
                        CheckRow(
                            label = exercise.name,
                            state = selection.exerciseState(exercise),
                            heading = true,
                            onToggle = { onSelectionChange(selection.toggleExercise(exercise)) },
                        )
                    }
                    items(exercise.sets, key = { "set-${it.id}" }) { set ->
                        SetCheckRow(set, checked = set.id in selection.selected) {
                            onSelectionChange(selection.toggleSet(set.id))
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = actionLabel,
                onClick = { onAction(selection.selected) },
                enabled = selection.selected.isNotEmpty(),
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DialogDismissButton(onClick = onDismiss)
                if (middleLabel != null && onMiddle != null) DialogSecondaryButton(middleLabel, onMiddle)
            }
        },
    )
}

@Composable
private fun CheckRow(label: String, state: ToggleableState, heading: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .triStateToggleable(state = state, role = Role.Checkbox, onClick = onToggle),
    ) {
        TriStateCheckbox(state = state, onClick = null, colors = IronComponentColors.checkbox())
        Text(
            text = label,
            style = if (heading) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun SetCheckRow(set: SelectableSet, checked: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .padding(start = 24.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, colors = IronComponentColors.checkbox())
        Column(Modifier.padding(start = 8.dp)) {
            Text(set.label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
