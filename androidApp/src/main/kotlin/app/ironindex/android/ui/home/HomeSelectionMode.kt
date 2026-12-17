package app.ironindex.android.ui.home

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.components.IronDropdownMenu
import app.ironindex.android.ui.components.IronMenuItem
import app.ironindex.android.ui.components.MoreButton
import app.ironindex.android.ui.components.TopBarMenuOffset
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.components.ReorderableList
import app.ironindex.android.ui.components.SelectableExercise
import app.ironindex.android.ui.components.SelectableSet
import app.ironindex.android.ui.components.SetSelection
import app.ironindex.android.ui.components.SetSelectionDialog
import app.ironindex.android.ui.components.SetValue
import app.ironindex.android.ui.format.setValues
import app.ironindex.android.ui.format.valueWithUnit
import app.ironindex.android.ui.format.wholeNumber
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.SelectionTitleStyle
import app.ironindex.core.platform.NumberFormatter
import org.koin.compose.koinInject

/** Which exercises are selected on Home (Detail §14.1). Inactive while empty. */
@Stable
class HomeSelection(initial: Set<Long> = emptySet()) {
    var selected: Set<Long> by mutableStateOf(initial)
        private set

    val active: Boolean get() = selected.isNotEmpty()

    fun start(exerciseId: Long) {
        selected = setOf(exerciseId)
    }

    fun toggle(exerciseId: Long) {
        selected = if (exerciseId in selected) selected - exerciseId else selected + exerciseId
    }

    fun selectAll(ids: Collection<Long>) {
        selected = ids.toSet()
    }

    fun clear() {
        selected = emptySet()
    }
}

/** Survives rotation and process death. */
@Composable
fun rememberHomeSelection(): HomeSelection = rememberSaveable(
    saver = Saver(save = { it.selected.toLongArray() }, restore = { HomeSelection(it.toSet()) }),
) { HomeSelection() }

/** The exercise to replace and the one the picker returned (Detail §14.1: one exercise at a time). */
data class ReplacementRequest(val fromExerciseId: Long, val toExerciseId: Long)

/**
 * The selection-mode bar: exit, count, Replace exercise (one exercise only), Delete (confirmed), and More: Select all,
 * Move up, Move down (one exercise only). Back also exits.
 */
@Suppress("LongMethod")
@Composable
fun SelectionTopBar(
    selection: HomeSelection,
    day: HomeDay?,
    onDelete: (Set<Long>) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onReplace: (fromExerciseId: Long) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val order = day?.cards?.map { it.exerciseId }.orEmpty()
    val single = selection.selected.singleOrNull()
    BackHandler(onBack = selection::clear)

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(IronTheme.spacing.appBar)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 4.dp),
        ) {
            IconButton(onClick = selection::clear) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.selection_exit))
            }
            Text(
                text = selection.selected.size.let { pluralStringResource(R.plurals.selection_count, it, it) },
                style = SelectionTitleStyle,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { single?.let(onReplace) }, enabled = single != null) {
                Icon(painterResource(R.drawable.ic_swap_horiz), stringResource(R.string.selection_replace))
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(
                    painterResource(R.drawable.ic_delete),
                    stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
            Column {
                MoreButton(
                    description = stringResource(R.string.selection_more),
                    open = menuOpen,
                    onClick = { menuOpen = true },
                )
                // Text only, so the three labels line up (Home design; spec.md Session 2026-12-16).
                IronDropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    offset = TopBarMenuOffset,
                ) {
                    IronMenuItem(
                        text = stringResource(R.string.select_all),
                        onClick = {
                            selection.selectAll(order)
                            menuOpen = false
                        },
                    )
                    val index = single?.let(order::indexOf) ?: -1
                    IronMenuItem(
                        text = stringResource(R.string.a11y_move_up),
                        enabled = index > 0,
                        onClick = {
                            onReorder(order.toMutableList().apply { add(index - 1, removeAt(index)) })
                            menuOpen = false
                        },
                    )
                    IronMenuItem(
                        text = stringResource(R.string.a11y_move_down),
                        enabled = index in 0 until order.lastIndex,
                        onClick = {
                            onReorder(order.toMutableList().apply { add(index + 1, removeAt(index)) })
                            menuOpen = false
                        },
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.selection_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }

    if (confirmDelete) {
        val count = selection.selected.size
        ConfirmDialog(
            title = stringResource(R.string.delete_exercises_title),
            message = pluralStringResource(R.plurals.delete_exercises_message, count, count),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                onDelete(selection.selected)
                selection.clear()
                confirmDelete = false
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/**
 * The day's cards in selection mode: tap toggles a card, the handle drags it, and each card has Move up / Move down
 * accessibility actions (FR-096). Every move is saved at once, rewriting the day's rows (Detail §4.3).
 */
@Composable
fun SelectableCards(day: HomeDay, selection: HomeSelection, onReorder: (List<Long>) -> Unit) {
    var order by remember(day.cards) { mutableStateOf(day.cards) }
    ReorderableList(
        items = order,
        key = { it.exerciseId },
        onMove = { from, to ->
            order = order.toMutableList().apply { add(to, removeAt(from)) }
            onReorder(order.map { it.exerciseId })
        },
        contentPadding = PaddingValues(
            start = IronTheme.spacing.screenMargin,
            end = IronTheme.spacing.screenMargin,
            bottom = IronTheme.spacing.homeListBottomSpace,
        ),
    ) { card, _, handle, moveActions ->
        ExerciseCardView(
            card = card,
            selected = card.exerciseId in selection.selected,
            onClick = { selection.toggle(card.exerciseId) },
            onLongClick = { selection.toggle(card.exerciseId) },
            handle = handle,
            modifier = Modifier.padding(bottom = IronTheme.spacing.cardGap).then(moveActions),
        )
    }
}

/**
 * After the picker returns the replacement: choose which of the exercise's sets on the day move to it (all ticked),
 * then replace (Detail §14.1). Fields the new type lacks are zeroed and PR flags cleared by the shared core.
 */
@Composable
fun ReplaceSetsDialog(request: ReplacementRequest?, day: HomeDay?, viewModel: HomeViewModel, onDone: () -> Unit) {
    if (request == null || day == null) return
    val card = day.cards.firstOrNull { it.exerciseId == request.fromExerciseId }
    if (card == null) {
        onDone()
        return
    }
    val numbers = koinInject<NumberFormatter>()
    val exercise = SelectableExercise(
        id = card.exerciseId,
        name = card.name,
        sets = card.sets.mapIndexed { index, homeSet ->
            val values = setValues(homeSet.set.values, card.type, card.weightUnit, numbers)
            SelectableSet(homeSet.set.id, numberedSet(index, values))
        },
    )
    var selection by remember(request) { mutableStateOf(SetSelection.allSelected(listOf(exercise))) }
    SetSelectionDialog(
        title = stringResource(R.string.replace_sets_title, viewModel.exerciseName(request.toExerciseId).orEmpty()),
        selection = selection,
        onSelectionChange = { selection = it },
        actionLabel = stringResource(R.string.replace_action),
        onAction = { ids ->
            viewModel.replaceExercise(day.date, request.fromExerciseId, request.toExerciseId, ids.toList())
            onDone()
        },
        onDismiss = onDone,
    )
}

/** "100.0 kg × 5 reps": a set's values on one line, for selection dialogs. */
@Composable
fun setLabel(values: List<SetValue>): String =
    values.map { valueWithUnit(it.number, it.unit) }.joinToString(stringResource(R.string.separator_set_values))

/** A set in a selection list: "2.  100 kg × 5". */
@Composable
fun numberedSet(index: Int, values: List<SetValue>): String =
    stringResource(R.string.numbered_set, wholeNumber(index + 1), setLabel(values))
