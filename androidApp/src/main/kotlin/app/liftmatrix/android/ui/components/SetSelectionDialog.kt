package app.liftmatrix.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.setLabel
import app.liftmatrix.android.ui.format.setValues
import app.liftmatrix.android.ui.format.spokenSet
import app.liftmatrix.android.ui.format.wholeNumber
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.ListHeadingStyle
import app.liftmatrix.android.ui.theme.ListItemStyle
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter

/**
 * A set the user can tick: its id, its number in the exercise, its values as shown ("100.0 kg × 5", without the reps
 * unit) and what TalkBack reads ("Set 2, 100.0 kg, 5 reps").
 */
@Immutable
data class SelectableSet(val id: Long, val number: Int, val label: String, val description: String = label)

/** Set [index] (from 0) of an exercise, as a row of the set selection dialog. */
@Composable
fun selectableSet(
    id: Long,
    index: Int,
    values: SetValues,
    type: ExerciseType,
    unit: WeightUnit,
    numbers: NumberFormatter,
): SelectableSet = SelectableSet(
    id = id,
    number = index + 1,
    label = setLabel(setValues(values, type, unit, numbers, repsUnit = false)),
    description = spokenSet(index + 1, setValues(values, type, unit, numbers)),
)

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
 * The set selection dialog shared by copy, move, replace-exercise, routine-apply and share (Detail §7; Calendar
 * design, "Set selection dialog"). Buttons: Cancel, an optional middle button ([middleLabel]: Edit, or Options when
 * sharing) and the action ([actionLabel]: Copy, Move, Share, OK). The action is disabled while nothing is ticked.
 * [subtitle] goes under the title. The select-all row says how many sets there are ("Select all · 15 sets"), or
 * [selectAllLabel] when given.
 *
 * Drawn as the comp: 20 dp from the screen's edges, 8 dp side padding so the rows' ripples reach nearly to the edge,
 * the heading and rows indented 12 dp, 22 dp ticks, and the buttons under a divider.
 */
@Suppress("LongParameterList", "LongMethod") // Every argument is a separate part of the dialog.
@OptIn(ExperimentalMaterial3Api::class)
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
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(DIALOG_INSET),
    ) {
        Surface(shape = AlertDialogDefaults.shape, color = dialogContainerColor()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 16.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 4.dp),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column {
                    CheckRow(
                        label = selectAllLabel
                            ?: pluralStringResource(R.plurals.select_all_sets, selection.setCount, selection.setCount),
                        style = ListHeadingStyle,
                        state = selection.allState,
                        onToggle = { onSelectionChange(selection.toggleAll()) },
                    )
                    HorizontalDivider()
                }
                LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = LIST_MAX_HEIGHT)) {
                    selection.exercises.forEach { exercise ->
                        item(key = "exercise-${exercise.id}") {
                            CheckRow(
                                label = exercise.name,
                                style = ListItemStyle,
                                state = selection.exerciseState(exercise),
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
                Column {
                    HorizontalDivider()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                    ) {
                        DialogDismissButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 14.dp))
                        if (middleLabel != null && onMiddle != null) DialogSecondaryButton(middleLabel, onMiddle)
                        DialogConfirmButton(
                            label = actionLabel,
                            onClick = { onAction(selection.selected) },
                            enabled = selection.selected.isNotEmpty(),
                        )
                    }
                }
            }
        }
    }
}

/** Select all, or an exercise heading: a 48 dp row whose tick follows the sets under it. */
@Composable
private fun CheckRow(label: String, style: TextStyle, state: ToggleableState, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ROW_GAP),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .triStateToggleable(state = state, role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = ROW_INSET),
    ) {
        TickMark(state)
        Text(label, style = style)
    }
}

/**
 * A set: its tick, its number in ultraviolet and its values, indented under the exercise. The comp draws it 44 dp
 * tall; it keeps the 48 dp touch target the constitution asks of every control.
 */
@Composable
private fun SetCheckRow(set: SelectableSet, checked: Boolean, onToggle: () -> Unit) {
    val state = if (checked) ToggleableState.On else ToggleableState.Off
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ROW_GAP),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .triStateToggleable(state = state, role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = set.description }
            .padding(start = SET_INSET, end = ROW_INSET),
    ) {
        TickMark(state)
        Text(
            wholeNumber(set.number),
            style = IronTheme.numerals.setNumber,
            color = IronTheme.colors.uvText,
            modifier = Modifier.widthIn(min = 14.dp),
        )
        Text(set.label, style = ListItemStyle)
    }
}

private val DIALOG_INSET = 20.dp
private val ROW_INSET = 12.dp
private val ROW_GAP = 12.dp
private val SET_INSET = 44.dp
private val LIST_MAX_HEIGHT = 470.dp
