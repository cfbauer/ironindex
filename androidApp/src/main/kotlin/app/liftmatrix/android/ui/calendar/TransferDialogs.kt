package app.liftmatrix.android.ui.calendar

import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.shortDate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.components.SelectableExercise
import app.liftmatrix.android.ui.components.selectableSet
import app.liftmatrix.android.ui.components.SetSelection
import app.liftmatrix.android.ui.components.SetSelectionDialog
import app.liftmatrix.android.ui.format.longDate
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.core.domain.history.CopyOptions
import app.liftmatrix.core.domain.history.MoveOffer
import app.liftmatrix.core.domain.history.MoveOptions
import app.liftmatrix.core.platform.NumberFormatter
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Copy or move (Detail §7): the set selection dialog for the source date (every set ticked, planned ones included),
 * then the confirmation. Copy's confirmation offers set comments, the workout comment and the workout time, each only
 * when the source has one, and remembers the boxes. Move's offers the comment and time only when the source day has
 * one and every set is moving; both start ticked and aren't remembered. [onDone] runs once the write has finished.
 */
@Composable
fun TransferDialogs(request: TransferRequest, onDone: (TransferRequest) -> Unit, onDismiss: () -> Unit) {
    val transfer = koinInject<WorkoutTransfer>()
    val numbers = koinInject<NumberFormatter>()
    val today = koinInject<CurrentDay>().today()
    val scope = rememberCoroutineScope()
    // Wait for the exercise names: the first emission can come before they have loaded.
    val day by remember(request) { transfer.days.observe(request.from).filter { it.exercises.isNotEmpty() } }
        .collectAsStateWithLifecycle(initialValue = null)
    var ticked by remember(request) { mutableStateOf<Set<Long>?>(null) }
    var confirming by remember(request) { mutableStateOf<Set<Long>?>(null) }
    val source = day ?: return

    val chosen = confirming
    if (chosen == null) {
        val exercises = source.exercises.map { exercise ->
            SelectableExercise(
                id = exercise.exerciseId,
                name = exercise.name,
                sets = exercise.sets.mapIndexed { index, set ->
                    selectableSet(set.id, index, set.values, exercise.type, exercise.weightUnit, numbers)
                },
            )
        }
        val all = SetSelection.allSelected(exercises)
        val selection = ticked?.let { SetSelection(exercises, it) } ?: all
        val copying = request.kind == TransferKind.COPY
        SetSelectionDialog(
            title = stringResource(
                if (copying) R.string.transfer_copy_to else R.string.transfer_move_to,
                shortDate(request.to, includeYear = request.to.year != today.year),
            ),
            subtitle = stringResource(
                R.string.transfer_from,
                shortDate(request.from, includeYear = request.from.year != today.year),
            ),
            selection = selection,
            onSelectionChange = { ticked = it.selected },
            actionLabel = stringResource(if (copying) R.string.transfer_copy else R.string.transfer_move),
            onAction = { confirming = it },
            onDismiss = onDismiss,
        )
        return
    }

    when (request.kind) {
        TransferKind.COPY -> CopyConfirmation(
            request = request,
            offers = CopyOptions(
                setComments = chosen.any { it in source.setComments },
                workoutComment = source.comment != null,
                workoutTime = source.time != null,
            ),
            load = transfer::copyOptions,
            onConfirm = { options ->
                scope.launch {
                    transfer.copy(request, chosen, options)
                    onDone(request)
                }
            },
            onDismiss = onDismiss,
        )
        TransferKind.MOVE -> MoveConfirmation(
            request = request,
            load = { transfer.moveOffer(request.from, chosen) },
            onConfirm = { options ->
                scope.launch {
                    transfer.move(request, chosen, options)
                    onDone(request)
                }
            },
            onDismiss = onDismiss,
        )
    }
}

/** "Are you sure you want to copy the selected sets to …?" with the remembered boxes that apply ([offers]). */
@Composable
private fun CopyConfirmation(
    request: TransferRequest,
    offers: CopyOptions,
    load: suspend () -> CopyOptions,
    onConfirm: (CopyOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    var options by remember(request) { mutableStateOf<CopyOptions?>(null) }
    LaunchedEffect(request) { options = load() }
    val shown = options ?: return
    Confirmation(
        title = stringResource(R.string.transfer_copy_title),
        message = stringResource(R.string.transfer_copy_message, targetDate(request)),
        confirmLabel = stringResource(R.string.transfer_copy),
        onConfirm = { onConfirm(shown) },
        onDismiss = onDismiss,
    ) {
        if (offers.setComments) {
            OptionRow(stringResource(R.string.transfer_option_set_comments), shown.setComments) {
                options = shown.copy(setComments = it)
            }
        }
        if (offers.workoutComment) {
            OptionRow(stringResource(R.string.transfer_option_workout_comment), shown.workoutComment) {
                options = shown.copy(workoutComment = it)
            }
        }
        if (offers.workoutTime) {
            OptionRow(stringResource(R.string.transfer_option_workout_time), shown.workoutTime) {
                options = shown.copy(workoutTime = it)
            }
        }
    }
}

/** "Are you sure you want to move the selected sets to …?" with the comment and time boxes the move allows. */
@Composable
private fun MoveConfirmation(
    request: TransferRequest,
    load: suspend () -> MoveOffer,
    onConfirm: (MoveOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    var offer by remember(request) { mutableStateOf<MoveOffer?>(null) }
    var options by remember(request) { mutableStateOf(MoveOptions()) }
    LaunchedEffect(request) { offer = load() }
    val shown = offer ?: return
    Confirmation(
        title = stringResource(R.string.transfer_move_title),
        message = stringResource(R.string.transfer_move_message, targetDate(request)),
        confirmLabel = stringResource(R.string.transfer_move),
        onConfirm = { onConfirm(options) },
        onDismiss = onDismiss,
    ) {
        if (shown.workoutComment) {
            OptionRow(stringResource(R.string.transfer_option_workout_comment), options.workoutComment) {
                options = options.copy(workoutComment = it)
            }
        }
        if (shown.workoutTime) {
            OptionRow(stringResource(R.string.transfer_option_workout_time), options.workoutTime) {
                options = options.copy(workoutTime = it)
            }
        }
    }
}

@Suppress("LongParameterList") // A dialog's title, message, button and the rows between them.
@Composable
private fun Confirmation(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    options: @Composable () -> Unit,
) {
    var working by remember { mutableStateOf(false) }
    IronAlertDialog(
        // Once confirmed, the dialog stays until the write has finished.
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(title) },
        text = {
            Column {
                Text(message)
                Column(Modifier.padding(top = 8.dp)) { options() }
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = confirmLabel,
                onClick = {
                    working = true
                    onConfirm()
                },
                enabled = !working,
            )
        },
        dismissButton = { DialogDismissButton(onClick = onDismiss, enabled = !working) },
    )
}

@Composable
private fun OptionRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, colors = IronComponentColors.checkbox())
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

/** The target as "Thursday, November 26", with the year when it isn't this year's. */
@Composable
private fun targetDate(request: TransferRequest): String {
    val today = koinInject<CurrentDay>().today()
    return longDate(request.to, includeYear = request.to.year != today.year)
}
