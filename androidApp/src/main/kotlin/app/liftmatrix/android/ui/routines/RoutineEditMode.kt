package app.liftmatrix.android.ui.routines

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.DiscardChangesDialog
import app.liftmatrix.android.ui.components.ReorderableList
import app.liftmatrix.android.ui.components.keyboardPadding
import app.liftmatrix.android.ui.exercises.nameProblemText
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.MainActionStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/** One row of the edit list: a day card is its header, its exercises and its Add exercise row. */
private sealed interface EditRow {
    val key: String
    val day: EditDay

    data class Header(override val day: EditDay, val index: Int, val dayCount: Int) : EditRow {
        override val key = "day-${day.key}"
    }

    data class Entry(override val day: EditDay, val entry: EditEntry, val indexInDay: Int) : EditRow {
        override val key = "entry-${entry.key}"
    }

    data class AddExercise(override val day: EditDay) : EditRow {
        override val key = "add-${day.key}"
    }
}

/** Which dialog edit mode shows. */
private sealed interface EditDialog {
    data object AddDay : EditDialog

    data class RenameDay(val dayKey: Long) : EditDialog

    data class DeleteDay(val dayKey: Long) : EditDialog

    data object Copy : EditDialog

    data object Delete : EditDialog

    data object Discard : EditDialog
}

/**
 * Edit mode (Detail §6, design "Routines — states"): the routine's name and notes, each day with its menu (Add from
 * workout, Edit day, Move up, Move down, Delete day), its exercises with a drag handle, a menu with Move up and Move
 * down and a remove button, and *Add exercise*; then *Add day*. Tapping an exercise opens Edit sets. Changes are kept
 * until Done; ✕ discards them, asking first when anything changed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod")
@Composable
fun RoutineEditMode(viewModel: RoutineEditViewModel, actions: RoutineEditActions, addDay: Boolean = false) {
    val labels by viewModel.labels.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<EditDialog?>(null) }
    // From a routine with no days' *Add day*: ask for the day once the routine has loaded, and only the first time,
    // not again after a rotation.
    var addDayPending by rememberSaveable { mutableStateOf(addDay) }
    LaunchedEffect(viewModel.loaded) {
        if (viewModel.loaded && addDayPending) {
            addDayPending = false
            dialog = EditDialog.AddDay
        }
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    val current by rememberUpdatedState(actions)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                EditEvent.Saved -> current.onSaved()
                EditEvent.Deleted -> current.onDeleted()
                is EditEvent.Message -> {
                    val text = resources.getString(event.text, event.argument.orEmpty())
                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    LaunchedEffect(viewModel) {
        snapshotFlow { viewModel.name.text.toString() }.distinctUntilChanged().drop(1).collect {
            viewModel.clearNameProblem()
        }
    }

    viewModel.editor?.let { editor ->
        EditSetsScreen(viewModel = viewModel, editor = editor, label = labels[editor.exerciseId])
        return
    }

    val close = { if (viewModel.hasChanges) dialog = EditDialog.Discard else actions.onClose() }
    BackHandler(onBack = close)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = if (viewModel.isNew) R.string.routine_new_title else R.string.routine_edit_title
                    Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            stringResource(R.string.routine_close_without_saving),
                        )
                    }
                },
                actions = {
                    DoneButton(enabled = viewModel.loaded, onClick = viewModel::done)
                    if (!viewModel.isNew) {
                        val delete = stringResource(R.string.action_delete)
                        OverflowMenu(
                            description = stringResource(R.string.routine_options),
                            choices = listOf(
                                MenuChoice(stringResource(R.string.routine_copy), R.drawable.ic_content_copy) {
                                    dialog = EditDialog.Copy
                                },
                                MenuChoice(delete, R.drawable.ic_delete, destructive = true) {
                                    dialog = EditDialog.Delete
                                },
                            ),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val rows = editRows(viewModel.days)
        ReorderableList(
            items = rows,
            key = { it.key },
            onMove = { from, to ->
                val a = rows[from] as? EditRow.Entry
                val b = rows[to] as? EditRow.Entry
                if (a != null && b != null && a.day.key == b.day.key) {
                    viewModel.moveEntry(a.day.key, a.indexInDay, b.indexInDay)
                }
            },
            canMove = { from, to ->
                val a = rows.getOrNull(from) as? EditRow.Entry
                val b = rows.getOrNull(to) as? EditRow.Entry
                a != null && b != null && a.day.key == b.day.key
            },
            contentPadding = PaddingValues(bottom = IronTheme.spacing.screenMargin),
            modifier = Modifier.keyboardPadding(padding).fillMaxSize(),
            header = { NameFields(viewModel) },
            footer = { AddDayButton(onClick = { dialog = EditDialog.AddDay }) },
        ) { row, _, handle, moveActions ->
            Box(Modifier.padding(horizontal = IronTheme.spacing.screenMargin)) {
                when (row) {
                    is EditRow.Header -> DayHeaderRow(
                        row = row,
                        onAddFromWorkout = {
                            viewModel.startAdding(row.day.key)
                            actions.onPickWorkout()
                        },
                        onRename = { dialog = EditDialog.RenameDay(row.day.key) },
                        onMove = { delta -> viewModel.moveDay(row.day.key, delta) },
                        onDelete = { dialog = EditDialog.DeleteDay(row.day.key) },
                    )
                    is EditRow.Entry -> EntryRow(
                        row = row,
                        label = labels[row.entry.exerciseId],
                        handle = handle,
                        moveActions = moveActions,
                        onOpen = { viewModel.openSets(row.entry.key) },
                        onMove = { delta -> viewModel.moveEntryBy(row.day.key, row.entry.key, delta) },
                        onRemove = { viewModel.removeEntry(row.day.key, row.entry.key) },
                    )
                    is EditRow.AddExercise -> AddExerciseRow(
                        onClick = {
                            viewModel.startAdding(row.day.key)
                            actions.onPickExercise()
                        },
                    )
                }
            }
        }
    }

    EditDialogs(dialog, viewModel, actions, onDismiss = { dialog = null })
}

private fun editRows(days: List<EditDay>): List<EditRow> = days.flatMapIndexed { index, day ->
    buildList {
        add(EditRow.Header(day, index, days.size))
        day.exercises.forEachIndexed { i, entry -> add(EditRow.Entry(day, entry, i)) }
        add(EditRow.AddExercise(day))
    }
}

@Composable
private fun EditDialogs(
    dialog: EditDialog?,
    viewModel: RoutineEditViewModel,
    actions: RoutineEditActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    when (dialog) {
        null -> Unit
        EditDialog.AddDay -> NameDialog(
            title = stringResource(R.string.routine_add_day),
            label = stringResource(R.string.routine_day_name),
            initial = stringResource(R.string.routine_day_default_name, viewModel.suggestedDayName()),
            emptyMessage = stringResource(R.string.routine_day_name_required),
            onSave = { name -> viewModel.addDay(name).also { if (it == null) onDismiss() } },
            onDismiss = onDismiss,
        )
        is EditDialog.RenameDay -> {
            val day = viewModel.days.firstOrNull { it.key == dialog.dayKey } ?: return
            NameDialog(
                title = stringResource(R.string.routine_edit_day),
                label = stringResource(R.string.routine_day_name),
                initial = day.name,
                emptyMessage = stringResource(R.string.routine_day_name_required),
                onSave = { name -> viewModel.renameDay(day.key, name).also { if (it == null) onDismiss() } },
                onDismiss = onDismiss,
            )
        }
        is EditDialog.DeleteDay -> {
            val day = viewModel.days.firstOrNull { it.key == dialog.dayKey } ?: return
            val count = day.exercises.size
            ConfirmDialog(
                title = stringResource(R.string.routine_delete_day_title, day.name),
                message = if (count == 0) {
                    stringResource(R.string.routine_delete_day_empty)
                } else {
                    pluralStringResource(R.plurals.routine_delete_day_message, count, count)
                },
                confirmLabel = stringResource(R.string.routine_delete_day),
                destructive = true,
                onConfirm = {
                    viewModel.deleteDay(day.key)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }
        EditDialog.Copy -> NameDialog(
            title = stringResource(R.string.routine_copy_title),
            label = stringResource(R.string.routine_name),
            initial = stringResource(R.string.routine_copy_default_name, viewModel.savedName()),
            message = if (viewModel.hasChanges) stringResource(R.string.routine_copy_saved_only) else null,
            onSave = { name ->
                viewModel.copy(name).also { problem ->
                    if (problem == null) {
                        onDismiss()
                        val text = resources.getString(R.string.routine_copied, name.trim())
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = onDismiss,
        )
        EditDialog.Delete -> ConfirmDialog(
            title = stringResource(R.string.routine_delete_title, viewModel.savedName()),
            message = stringResource(R.string.routine_delete_message),
            confirmLabel = stringResource(R.string.routine_delete_routine),
            destructive = true,
            onConfirm = {
                onDismiss()
                viewModel.delete()
            },
            onDismiss = onDismiss,
        )
        EditDialog.Discard -> DiscardChangesDialog(
            onKeepEditing = onDismiss,
            onDiscard = {
                onDismiss()
                actions.onClose()
            },
        )
    }
}

/** The Done pill in the app bar (design "Routines — states"): 40 dp, 18 dp at the sides, 15 sp at 800. */
@Composable
fun DoneButton(enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Text(stringResource(R.string.action_done), style = MainActionStyle)
    }
}

/** The routine's name and notes, each under its label (Routines design), 12 dp above the first day. */
@Composable
private fun NameFields(viewModel: RoutineEditViewModel) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(horizontal = IronTheme.spacing.screenMargin)
            .padding(top = 4.dp, bottom = 12.dp),
    ) {
        LabelledField(
            label = stringResource(R.string.routine_name),
            state = viewModel.name,
            lineLimits = TextFieldLineLimits.SingleLine,
            problem = viewModel.nameProblem?.let { nameProblemText(it) },
        )
        LabelledField(
            label = stringResource(R.string.routine_notes),
            state = viewModel.notes,
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = NOTES_LINES),
            textStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = NOTES_LINE_HEIGHT, letterSpacing = 0.sp),
        )
    }
}

private const val NOTES_LINES = 4
private val NOTES_LINE_HEIGHT = 22.sp
private val CardCorner = 24.dp

@Composable
private fun DayHeaderRow(
    row: EditRow.Header,
    onAddFromWorkout: () -> Unit,
    onRename: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    val addFromWorkout = stringResource(R.string.routine_add_from_workout)
    val editDay = stringResource(R.string.routine_edit_day)
    val moveUp = stringResource(R.string.a11y_move_up)
    val moveDown = stringResource(R.string.a11y_move_down)
    val deleteDay = stringResource(R.string.routine_delete_day)
    val choices = buildList {
        add(MenuChoice(addFromWorkout, R.drawable.ic_content_copy, onClick = onAddFromWorkout))
        add(MenuChoice(editDay, R.drawable.ic_edit, onClick = onRename))
        if (row.index > 0) add(MenuChoice(moveUp, R.drawable.ic_arrow_upward) { onMove(-1) })
        if (row.index < row.dayCount - 1) add(MenuChoice(moveDown, R.drawable.ic_arrow_downward) { onMove(1) })
        add(MenuChoice(deleteDay, R.drawable.ic_delete, destructive = true, onClick = onDelete))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(IronTheme.colors.ironCard, RoundedCornerShape(topStart = CardCorner, topEnd = CardCorner))
            .padding(start = 18.dp, end = 8.dp, top = 6.dp),
    ) {
        DayHeading(row.day.name, Modifier.weight(1f))
        OverflowMenu(description = stringResource(R.string.routine_day_options, row.day.name), choices = choices)
    }
}

@Composable
private fun EntryRow(
    row: EditRow.Entry,
    label: ExerciseLabel?,
    handle: @Composable () -> Unit,
    moveActions: Modifier,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val name = label?.name.orEmpty()
    val moveUp = stringResource(R.string.a11y_move_up)
    val moveDown = stringResource(R.string.a11y_move_down)
    val choices = buildList {
        if (row.indexInDay > 0) add(MenuChoice(moveUp, R.drawable.ic_arrow_upward) { onMove(-1) })
        if (row.indexInDay < row.day.exercises.lastIndex) {
            add(MenuChoice(moveDown, R.drawable.ic_arrow_downward) { onMove(1) })
        }
    }
    Column(Modifier.background(IronTheme.colors.ironCard)) {
        CardDivider()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            handle()
            RoutineExerciseText(
                label = label,
                type = row.entry.type,
                setCount = row.entry.sets.size,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 60.dp)
                    .clickable(onClick = onOpen)
                    .then(moveActions)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
            if (choices.isNotEmpty()) {
                OverflowMenu(description = stringResource(R.string.routine_exercise_options, name), choices = choices)
            }
            IconButton(onClick = onRemove) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.routine_remove_exercise, name),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun AddExerciseRow(onClick: () -> Unit) {
    Column {
        Column(
            Modifier.background(
                IronTheme.colors.ironCard,
                RoundedCornerShape(bottomStart = CardCorner, bottomEnd = CardCorner),
            ),
        ) {
            CardDivider()
            CardActionRow(
                text = stringResource(R.string.routine_add_exercise),
                icon = R.drawable.ic_add,
                onClick = onClick,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(IronTheme.spacing.cardGap))
    }
}

@Composable
private fun AddDayButton(onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .padding(horizontal = IronTheme.spacing.screenMargin)
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.primaryButton)
            .drawBehind {
                drawRoundRect(
                    color = outline,
                    cornerRadius = CornerRadius(CardCorner.toPx()),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    ),
                )
            }
            .clip(RoundedCornerShape(CardCorner))
            .clickable(onClick = onClick),
    ) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        Text(stringResource(R.string.routine_add_day), style = ActionStyle)
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 4.dp))
}
