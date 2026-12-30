package app.liftmatrix.android.ui.settings

import app.liftmatrix.android.ui.format.shortDate
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.ConfirmWithCheckboxDialog
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.domain.exercises.ExerciseSearch
import app.liftmatrix.core.domain.history.DeletePreview
import kotlinx.datetime.LocalDate

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Settings › Delete Workout History (Detail §7, §14.1, FR-052): all workouts or a date range, all exercises or chosen
 * ones, with a live count of what goes. Deleting needs a ticked "can't be undone" box. When a date-range delete took a
 * personal record, it offers to calculate every record ([onCalculateRecords]); the deleted exercises' records were
 * already rechecked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteHistoryScreen(viewModel: DeleteHistoryViewModel, onBack: () -> Unit, onCalculateRecords: () -> Unit) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirming by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) } // true: From, false: To

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.delete_history_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                }
            },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Header(stringResource(R.string.delete_history_workouts))
            Column(Modifier.selectableGroup()) {
                Choice(stringResource(R.string.delete_history_all_workouts), form.allDates) {
                    viewModel.update { it.copy(allDates = true) }
                }
                Choice(stringResource(R.string.delete_history_date_range), !form.allDates) {
                    viewModel.update { it.copy(allDates = false) }
                }
            }
            if (!form.allDates) {
                DateRow(stringResource(R.string.delete_history_from), form.start, viewModel.today) { picking = true }
                DateRow(stringResource(R.string.delete_history_to), form.end, viewModel.today) { picking = false }
                if (!form.isValid) Note(stringResource(R.string.delete_history_range_invalid), error = true)
            }
            Header(stringResource(R.string.delete_history_exercises))
            Column(Modifier.selectableGroup()) {
                Choice(stringResource(R.string.delete_history_all_exercises), form.allExercises) {
                    viewModel.update { it.copy(allExercises = true) }
                }
                Choice(stringResource(R.string.delete_history_chosen_exercises), !form.allExercises) {
                    viewModel.update { it.copy(allExercises = false) }
                }
            }
            if (!form.allExercises) {
                val count = form.exerciseIds.size
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = IronTheme.spacing.listRowOneLine)
                        .clickable(role = Role.Button) { choosing = true }
                        .padding(start = 72.dp, end = IronTheme.spacing.screenMargin),
                ) {
                    Text(stringResource(R.string.delete_history_choose), Modifier.weight(1f))
                    Text(
                        pluralStringResource(R.plurals.delete_history_chosen, count, count),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Summary(preview, form.allExercises)
            Button(
                onClick = { confirming = true },
                enabled = (preview?.dates ?: 0) > 0 && state == DeleteHistoryState.Editing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = IronTheme.spacing.screenMargin)
                    .heightIn(min = IronTheme.spacing.primaryButton),
            ) { Text(stringResource(R.string.delete_history_delete)) }
        }
    }

    picking?.let { from ->
        DatePickerFor(
            initial = if (from) form.start else form.end,
            onPick = { date ->
                viewModel.update { if (from) it.copy(start = date) else it.copy(end = date) }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
    if (choosing) {
        val exercises by viewModel.loggedExercises.collectAsStateWithLifecycle()
        ExerciseChooser(
            exercises = exercises,
            chosen = form.exerciseIds,
            onDone = { ids ->
                viewModel.update { it.copy(exerciseIds = ids) }
                choosing = false
            },
        )
    }
    if (confirming) {
        val shown = preview ?: DeletePreview(0, 0)
        ConfirmWithCheckboxDialog(
            title = stringResource(R.string.delete_history_confirm_title),
            message = summaryText(shown),
            checkboxLabel = stringResource(R.string.delete_cannot_be_undone),
            confirmLabel = stringResource(R.string.delete_history_delete),
            onConfirm = {
                confirming = false
                viewModel.delete()
            },
            onDismiss = { confirming = false },
        )
    }
    (state as? DeleteHistoryState.Deleted)?.let { done ->
        val message = pluralStringResource(
            R.plurals.delete_history_deleted,
            done.result.deletedSets,
            done.result.deletedSets,
        )
        if (done.offerRecalculation) {
            ConfirmDialog(
                title = stringResource(R.string.delete_history_recalculate_title),
                message = stringResource(R.string.delete_history_recalculate_message, message),
                confirmLabel = stringResource(R.string.records_offer_confirm),
                onConfirm = onCalculateRecords,
                onDismiss = onBack,
            )
        } else {
            LaunchedEffect(done) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                onBack()
            }
        }
    }
}

@Composable
private fun Header(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = IronTheme.colors.uvText,
        modifier = Modifier
            .padding(horizontal = IronTheme.spacing.screenMargin)
            .padding(top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowOneLine)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = IronTheme.spacing.screenMargin),
    ) {
        RadioButton(selected = selected, onClick = null, colors = IronComponentColors.radioButton())
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
    }
}

/** "From · Mon, Nov 2": opens the date picker. The year shows only when it isn't [today]'s. */
@Composable
private fun DateRow(label: String, date: LocalDate, today: LocalDate, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowOneLine)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 72.dp, end = IronTheme.spacing.screenMargin),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(shortDate(date, includeYear = date.year != today.year), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Note(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin, vertical = 8.dp),
    )
}

/** What the delete would remove, and which comments and times go with it (Detail §7). */
@Composable
private fun Summary(preview: DeletePreview?, allExercises: Boolean) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .padding(top = 16.dp, bottom = 16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (preview != null) Note(summaryText(preview))
        Note(
            stringResource(
                if (allExercises) R.string.delete_history_rule_all else R.string.delete_history_rule_chosen,
            ),
        )
    }
}

@Composable
private fun summaryText(preview: DeletePreview): String = if (preview.dates == 0) {
    stringResource(R.string.delete_history_nothing)
} else {
    stringResource(
        R.string.delete_history_summary,
        pluralStringResource(R.plurals.sets_count, preview.sets, preview.sets),
        pluralStringResource(R.plurals.delete_history_dates, preview.dates, preview.dates),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerFor(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDays() * MILLIS_PER_DAY)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_ok),
                onClick = { state.selectedDateMillis?.let { onPick(LocalDate.fromEpochDays(it / MILLIS_PER_DAY)) } },
            )
        },
        dismissButton = {
            DialogDismissButton(onClick = onDismiss)
        },
    ) {
        DatePicker(state = state, colors = IronComponentColors.datePicker())
    }
}

/** Tick the exercises whose history goes: only exercises with logged sets, searchable by any words of the name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseChooser(exercises: List<ExerciseInfo>, chosen: Set<Long>, onDone: (Set<Long>) -> Unit) {
    var ticked by remember { mutableStateOf(chosen) }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, exercises) { ExerciseSearch.search(query, exercises) { it.displayName } }
    Dialog(
        onDismissRequest = { onDone(ticked) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.delete_history_choose)) },
                    navigationIcon = {
                        IconButton(onClick = { onDone(ticked) }) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_done))
                        }
                    },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                    colors = IronComponentColors.outlinedTextField(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (exercises.isEmpty()) Note(stringResource(R.string.delete_history_no_exercises))
                LazyColumn(Modifier.fillMaxSize().imePadding()) {
                    items(matches, key = { it.item.id }) { match ->
                        val id = match.item.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = IronTheme.spacing.listRowOneLine)
                                .toggleable(value = id in ticked, role = Role.Checkbox) { on ->
                                    ticked = if (on) ticked + id else ticked - id
                                }
                                .padding(horizontal = IronTheme.spacing.screenMargin),
                        ) {
                            Checkbox(id in ticked, onCheckedChange = null, colors = IronComponentColors.checkbox())
                            Text(
                                match.item.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
