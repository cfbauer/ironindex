package app.liftmatrix.android.ui.routines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.components.DiscardChangesDialog
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.ReorderableList
import app.liftmatrix.android.ui.components.SetFields
import app.liftmatrix.android.ui.components.SetRow
import app.liftmatrix.android.ui.components.WrappingTopAppBar
import app.liftmatrix.android.ui.components.keyboardPadding
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import app.liftmatrix.android.ui.format.setValues
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.CardTitleStyle
import app.liftmatrix.android.ui.theme.EmptyMessageStyle
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.ListItemStyle
import app.liftmatrix.android.ui.theme.SummaryLabelStyle
import app.liftmatrix.android.ui.theme.withWeight
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.platform.NumberFormatter
import org.koin.compose.koinInject

/**
 * Edit sets for one routine exercise (Detail §6, design "Routines — states"): what applying does (*Use predefined
 * sets*, *Copy previous workout* or *Don't populate any sets*); for predefined sets the planned sets, each with a drag
 * handle and a menu of Move up, Move down and Delete, and the exercise's fields with *Add set* (*Update set* while a
 * planned set is selected); and *Move to another day*. Done keeps the changes in edit mode's copy; back discards them,
 * asking first when anything changed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod")
@Composable
fun EditSetsScreen(viewModel: RoutineEditViewModel, editor: SetsEditor, label: ExerciseLabel?) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var choosingDay by rememberSaveable { mutableStateOf(false) }
    val numbers = koinInject<NumberFormatter>()
    val back = { if (editor.changed) confirmDiscard = true else viewModel.closeSets() }
    val predefined = editor.type == PopulateSetsType.PREDEFINED_SETS
    BackHandler(onBack = back)

    Scaffold(
        topBar = {
            WrappingTopAppBar(
                title = stringResource(R.string.routine_edit_sets_title, label?.name.orEmpty()),
                // ✕, like edit mode: closing drops the changes, after asking if there are any (Detail §6).
                navigationIcon = {
                    IconButton(onClick = back) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            stringResource(R.string.routine_close_without_saving),
                        )
                    }
                },
                actions = { DoneButton(enabled = true, onClick = { viewModel.applySets() }) },
            )
        },
    ) { padding ->
        ReorderableList(
            items = if (predefined) editor.sets.toList() else emptyList(),
            key = { it.key },
            onMove = editor::move,
            contentPadding = PaddingValues(bottom = IronTheme.spacing.screenMargin),
            modifier = Modifier.keyboardPadding(padding).fillMaxSize(),
            header = {
                Column(Modifier.padding(horizontal = IronTheme.spacing.screenMargin)) {
                    SectionLabel(stringResource(R.string.routine_when_applied))
                    PopulateChoice(selected = editor.type, onChoose = editor::choose)
                    if (predefined) {
                        SectionLabel(stringResource(R.string.routine_planned_sets))
                        if (editor.sets.isEmpty()) NoPlannedSets(showRequired = editor.showSetsRequired)
                    }
                }
            },
            footer = {
                // Routines design: 10 dp between the blocks, the field cards compact and 8 dp apart.
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin).padding(top = 10.dp),
                ) {
                    if (predefined) {
                        SetFields(
                            form = editor.form,
                            type = editor.format.type,
                            weightUnit = editor.format.weightUnit,
                            weightIncrement = editor.format.weightIncrement,
                            numbers = numbers,
                            compact = true,
                        )
                        Button(
                            onClick = editor::addOrUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = IronTheme.spacing.primaryButton),
                        ) {
                            val text = if (editor.selectedKey != null) {
                                R.string.routine_update_set
                            } else {
                                R.string.routine_add_set
                            }
                            Text(stringResource(text), style = IronTheme.numerals.saveLabel)
                        }
                    }
                    if (viewModel.moveTargets().isNotEmpty()) {
                        OutlinedButton(
                            onClick = { choosingDay = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            border = outlinedButtonBorder(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = IronTheme.spacing.secondaryButton),
                        ) {
                            Text(stringResource(R.string.routine_move_to_day), style = ActionStyle)
                        }
                    }
                }
            },
        ) { set, index, handle, moveActions ->
            val shape = plannedRowShape(index, editor.sets.lastIndex)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = IronTheme.spacing.screenMargin)
                    .background(IronTheme.colors.ironCard, shape)
                    .padding(horizontal = 4.dp),
            ) {
                handle()
                SetRow(
                    number = index + 1,
                    values = setValues(set.values, editor.format.type, editor.format.weightUnit, numbers),
                    isSelected = set.key == editor.selectedKey,
                    onClick = { editor.select(set.key) },
                    modifier = Modifier.weight(1f).then(moveActions),
                )
                val moveUp = stringResource(R.string.a11y_move_up)
                val moveDown = stringResource(R.string.a11y_move_down)
                val delete = stringResource(R.string.action_delete)
                OverflowMenu(
                    description = stringResource(R.string.routine_planned_set_options, index + 1),
                    choices = buildList {
                        if (index > 0) {
                            add(MenuChoice(moveUp, R.drawable.ic_arrow_upward) { editor.moveBy(set.key, -1) })
                        }
                        if (index < editor.sets.lastIndex) {
                            add(MenuChoice(moveDown, R.drawable.ic_arrow_downward) { editor.moveBy(set.key, 1) })
                        }
                        add(MenuChoice(delete, R.drawable.ic_delete, destructive = true) { editor.delete(set.key) })
                    },
                )
            }
        }
    }

    if (confirmDiscard) {
        DiscardChangesDialog(
            onKeepEditing = { confirmDiscard = false },
            onDiscard = {
                confirmDiscard = false
                viewModel.closeSets()
            },
        )
    }
    if (choosingDay) {
        MoveToDayDialog(
            exerciseName = label?.name.orEmpty(),
            targets = viewModel.moveTargets(),
            onPick = { dayKey -> if (viewModel.moveToDay(dayKey) || !editor.isValid) choosingDay = false },
            onDismiss = { choosingDay = false },
        )
    }
}

private fun plannedRowShape(index: Int, last: Int): RoundedCornerShape {
    val top = if (index == 0) ROW_CORNER else 0.dp
    val bottom = if (index == last) ROW_CORNER else 0.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

private val ROW_CORNER = 20.dp

/** WHEN APPLIED, PLANNED SETS: section headings, labelMedium in uv.text (tokens.md Conventions). */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = IronTheme.colors.uvText,
        modifier = Modifier
            .padding(top = 12.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

/**
 * Planned sets' empty state (Routines design): the message in a card, then, after Done was tapped with none, the
 * error with its icon, announced as it appears.
 */
@Composable
private fun NoPlannedSets(showRequired: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 2.dp)) {
        Text(
            stringResource(R.string.routine_no_planned_sets_yet),
            style = EmptyMessageStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .background(IronTheme.colors.ironCard, RoundedCornerShape(ROW_CORNER))
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
        if (showRequired) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            ) {
                Icon(
                    painterResource(R.drawable.ic_error),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 1.dp).size(ERROR_ICON),
                )
                Text(
                    stringResource(R.string.routine_sets_required),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private val ERROR_ICON = 18.dp

/** The three populate types, each with what it does (design "Routines — states"). */
@Composable
private fun PopulateChoice(selected: PopulateSetsType, onChoose: (PopulateSetsType) -> Unit) {
    val options = listOf(
        Triple(
            PopulateSetsType.PREDEFINED_SETS,
            R.string.routine_populate_predefined,
            R.string.routine_populate_predefined_sub,
        ),
        Triple(
            PopulateSetsType.COPY_PREVIOUS_WORKOUT,
            R.string.routine_populate_copy,
            R.string.routine_populate_copy_sub,
        ),
        Triple(PopulateSetsType.NONE, R.string.routine_populate_none, R.string.routine_populate_none_sub),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(IronTheme.colors.ironCard, RoundedCornerShape(ROW_CORNER))
            .padding(vertical = 4.dp)
            .selectableGroup(),
    ) {
        options.forEach { (type, label, sub) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(selected = type == selected, role = Role.RadioButton, onClick = { onChoose(type) })
                    .padding(horizontal = 16.dp),
            ) {
                RadioButton(selected = type == selected, onClick = null, colors = IronComponentColors.radioButton())
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(label), style = ListItemStyle.withWeight(FontWeight.SemiBold))
                    Text(
                        stringResource(sub),
                        style = SummaryLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Move to another day: the routine's other days; one that already has the exercise can't be chosen (Detail §6). */
@Composable
private fun MoveToDayDialog(
    exerciseName: String,
    targets: List<Pair<EditDay, Boolean>>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    IronAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.routine_move_to_day_title, exerciseName)) },
        text = {
            Column {
                targets.forEach { (day, hasExercise) ->
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IronTheme.spacing.touchTarget)
                            .selectable(selected = false, enabled = !hasExercise, role = Role.Button) {
                                onPick(day.key)
                            }
                            .padding(vertical = 6.dp),
                    ) {
                        val colour = MaterialTheme.colorScheme.onSurface.copy(alpha = if (hasExercise) DISABLED else 1f)
                        Text(day.name, style = CardTitleStyle.withWeight(FontWeight(DAY_WEIGHT)), color = colour)
                        if (hasExercise) {
                            Text(
                                stringResource(R.string.routine_day_has_exercise),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { DialogDismissButton(onClick = onDismiss) },
    )
}

private const val DISABLED = 0.38f
private const val DAY_WEIGHT = 650
