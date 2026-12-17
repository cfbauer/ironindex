package app.ironindex.android.ui.home

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.ironindex.android.ui.components.MoreButton
import app.ironindex.android.ui.components.IronMenuItem
import app.ironindex.android.ui.components.IronDropdownMenu
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.platform.rememberNotificationPermissionRequest
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.components.DialogSecondaryButton
import app.ironindex.android.ui.format.clockText
import app.ironindex.android.ui.format.clockTime
import app.ironindex.android.ui.format.currentLocale
import app.ironindex.android.ui.format.longDate
import app.ironindex.android.ui.format.skeletonDate
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.ironindex.core.data.WorkoutTimes
import app.ironindex.core.platform.PermissionGate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import org.koin.compose.koinInject
import app.ironindex.android.ui.components.dialogContainerColor

/** The date's saved workout time once read: [times] is null when the date has none. */
private data class Saved(val times: WorkoutTimes?)

/** Which time picker is open. */
private enum class Picking { START, END }

/**
 * The workout time for one date (Detail §4.6, FR-033), opened from Home's ⋮ menu and from the workout timer
 * notification.
 *
 * - Start and end are picked as clock times on the date. An end earlier than the start is on the next day, so a
 *   workout that crosses midnight keeps its end there. The duration shows once both are set.
 * - *Start Timer* starts the workout timer for this date; while it runs, the start is the timer's and the duration
 *   counts up, and *Stop Timer* saves the date's time. A timer running for another date is named, and can be stopped.
 * - *Save* inserts or replaces the date's single workout time. *Delete*, shown only when the date has one, removes it
 *   after a confirmation. *Close* keeps nothing.
 * - ⋮ has *Settings* (Auto Start and Auto Stop, saved when tapped) and, while a timer runs, *Cancel Timer*, which
 *   stops it without saving.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun WorkoutTimeDialog(date: LocalDate, onDismiss: () -> Unit) {
    val actions = koinInject<WorkoutTimeActions>()
    val gate = koinInject<PermissionGate>()
    val askForNotifications = rememberNotificationPermissionRequest(gate, onGranted = actions::showNotification)
    val saved by remember(date) { actions.times(date).map(::Saved) }.collectAsStateWithLifecycle(initialValue = null)
    val running by actions.running.collectAsStateWithLifecycle(initialValue = null)

    // The times being edited, kept as text so they survive rotation; replaced by the saved ones until edited.
    var startText by rememberSaveable(date) { mutableStateOf<String?>(null) }
    var endText by rememberSaveable(date) { mutableStateOf<String?>(null) }
    var edited by rememberSaveable(date) { mutableStateOf(false) }
    var picking by rememberSaveable(date) { mutableStateOf<Picking?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable(date) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(date) { mutableStateOf(false) }

    LaunchedEffect(saved, edited) {
        val current = saved ?: return@LaunchedEffect
        if (!edited) {
            startText = current.times?.start?.toString()
            endText = current.times?.end?.toString()
        }
    }
    val loaded = saved ?: return

    val timer = running
    val runningHere = timer?.date == date
    val draftStart = startText?.let(LocalDateTime::parse)
    val draftEnd = endText?.let(LocalDateTime::parse)
    val start = if (runningHere) timer?.start else draftStart
    val end = if (runningHere) null else draftEnd

    var now by remember { mutableStateOf(actions.now()) }
    LaunchedEffect(runningHere) {
        while (runningHere) {
            now = actions.now()
            delay(TICK_MILLIS)
        }
    }

    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = {
            DialogTitle(
                date = date,
                today = actions.today(),
                timerRunning = timer != null,
                menuOpen = menuOpen,
                onMenu = { menuOpen = it },
                onSettings = { settingsOpen = true },
                onCancelTimer = {
                    actions.cancelTimer()
                    edited = false
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (timer != null && !runningHere) {
                    Text(
                        stringResource(
                            R.string.workout_time_running_elsewhere,
                            longDate(timer.date, includeYear = timer.date.year != actions.today().year),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                TimeRow(
                    label = stringResource(R.string.workout_time_start),
                    value = start?.let { clockTime(it) } ?: stringResource(R.string.workout_time_not_set),
                    enabled = !runningHere,
                    onClick = { picking = Picking.START },
                )
                TimeRow(
                    label = stringResource(R.string.workout_time_end),
                    value = when {
                        runningHere -> stringResource(R.string.workout_time_running)
                        end != null -> endLabel(start, end)
                        else -> stringResource(R.string.workout_time_not_set)
                    },
                    enabled = !runningHere && start != null,
                    onClick = { picking = Picking.END },
                )
                val duration = when {
                    runningHere && timer != null ->
                        clockText((now - timer.startInstant).inWholeSeconds, currentLocale())
                    start != null && end != null -> durationText(start, end)
                    else -> null
                }
                if (duration != null) {
                    TimeRow(label = stringResource(R.string.workout_time_duration), value = duration)
                }
                Box(Modifier.padding(top = 12.dp)) {
                    if (timer != null) {
                        DialogSecondaryButton(
                            label = stringResource(R.string.workout_time_stop_timer),
                            onClick = {
                                actions.stopTimer()
                                edited = false
                            },
                        )
                    } else {
                        DialogSecondaryButton(
                            label = stringResource(R.string.workout_time_start_timer),
                            onClick = {
                                actions.startTimer(date)
                                edited = false
                                askForNotifications()
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!runningHere) {
                DialogConfirmButton(
                    label = stringResource(R.string.action_save),
                    enabled = draftStart != null,
                    onClick = {
                        actions.save(date, draftStart ?: return@DialogConfirmButton, draftEnd)
                        onDismiss()
                    },
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (loaded.times != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
                    ) { Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold) }
                }
                DialogDismissButton(onDismiss, stringResource(R.string.action_close))
            }
        },
    )

    when (picking) {
        Picking.START -> TimeDialog(
            title = stringResource(R.string.workout_time_pick_start),
            initial = draftStart?.time ?: actions.nowTime(),
            onPick = { time ->
                val newStart = LocalDateTime(draftStart?.date ?: date, time)
                startText = newStart.toString()
                endText = draftEnd?.let { endAfter(newStart, it.time) }?.toString()
                edited = true
                picking = null
            },
            onDismiss = { picking = null },
        )
        Picking.END -> TimeDialog(
            title = stringResource(R.string.workout_time_pick_end),
            initial = draftEnd?.time ?: actions.nowTime(),
            onPick = { time ->
                draftStart?.let { endText = endAfter(it, time).toString() }
                edited = true
                picking = null
            },
            onDismiss = { picking = null },
        )
        null -> Unit
    }
    if (settingsOpen) WorkoutTimerSettingsDialog(actions, onDismiss = { settingsOpen = false })
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.workout_time_delete_title),
            message = null,
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                actions.delete(date)
                confirmDelete = false
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun DialogTitle(
    date: LocalDate,
    today: LocalDate,
    timerRunning: Boolean,
    menuOpen: Boolean,
    onMenu: (Boolean) -> Unit,
    onSettings: () -> Unit,
    onCancelTimer: () -> Unit,
) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.workout_time_title))
            Text(
                longDate(date, includeYear = date.year != today.year),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            MoreButton(
                description = stringResource(R.string.workout_time_options),
                open = menuOpen,
                onClick = { onMenu(true) },
            )
            IronDropdownMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                IronMenuItem(
                    text = stringResource(R.string.workout_time_settings),
                    onClick = {
                        onMenu(false)
                        onSettings()
                    },
                )
                if (timerRunning) {
                    IronMenuItem(
                        text = stringResource(R.string.workout_time_cancel_timer),
                        onClick = {
                            onMenu(false)
                            onCancelTimer()
                        },
                    )
                }
            }
        }
    }
}

/** A label and its value; tapping changes the value when [onClick] is given and [enabled]. */
@Composable
private fun TimeRow(label: String, value: String, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    val change = stringResource(R.string.workout_time_change)
    val tappable = if (onClick != null) {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClickLabel = change, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .clip(MaterialTheme.shapes.small)
            .then(tappable)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = if (onClick == null || enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** The end's clock time, with its date when it falls on another day than the start (a midnight crossing). */
@Composable
private fun endLabel(start: LocalDateTime?, end: LocalDateTime): String {
    val time = clockTime(end)
    return if (start == null || start.date == end.date) {
        time
    } else {
        stringResource(R.string.time_on_date, time, skeletonDate(end.date, "MMMd"))
    }
}

@Composable
private fun durationText(start: LocalDateTime, end: LocalDateTime): String? {
    val minutes = (end.toInstant(TimeZone.UTC) - start.toInstant(TimeZone.UTC)).inWholeMinutes
    return when {
        minutes < 0 -> null
        minutes >= MINUTES_PER_HOUR ->
            stringResource(R.string.duration_hours_minutes, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
        else -> stringResource(R.string.duration_minutes, minutes)
    }
}

/** [time] as the end of a workout that began at [start]: on the start's day, or the next day when earlier. */
private fun endAfter(start: LocalDateTime, time: LocalTime): LocalDateTime {
    val day = if (time < start.time) start.date.plus(DatePeriod(days = 1)) else start.date
    return LocalDateTime(day, time)
}

/** A clock-time picker in the device's 12 or 24 hour format; typed entry at large font sizes, so nothing clips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    val typed = LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (typed) {
                    TimeInput(state = state, colors = IronComponentColors.timeInput())
                } else {
                    TimePicker(state = state, colors = IronComponentColors.timePicker())
                }
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_ok),
                onClick = { onPick(LocalTime(state.hour, state.minute)) },
            )
        },
        dismissButton = { DialogDismissButton(onDismiss) },
    )
}

/**
 * ⋮ › *Settings* (Detail §4.6): Auto Start and Auto Stop, each saved when tapped. Auto Stop works only with Mark Sets
 * Complete, so a banner says so while that is off.
 */
@Composable
private fun WorkoutTimerSettingsDialog(actions: WorkoutTimeActions, onDismiss: () -> Unit) {
    val settings by actions.settings.collectAsStateWithLifecycle(initialValue = null)
    val current = settings ?: return
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_timer_settings_title)) },
        text = {
            Column {
                SwitchRow(
                    title = stringResource(R.string.workout_timer_auto_start),
                    summary = stringResource(R.string.workout_timer_auto_start_summary),
                    checked = current.autoStart,
                    onChange = actions::setAutoStart,
                )
                SwitchRow(
                    title = stringResource(R.string.workout_timer_auto_stop),
                    summary = stringResource(R.string.workout_timer_auto_stop_summary),
                    checked = current.autoStop,
                    onChange = actions::setAutoStop,
                )
                if (current.autoStop && !current.markSetsComplete) {
                    AutoStopBanner(stringResource(R.string.workout_timer_auto_stop_needs_mark_complete))
                }
            }
        },
        confirmButton = { DialogConfirmButton(stringResource(R.string.action_done), onDismiss) },
    )
}

@Composable
private fun SwitchRow(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowTwoLines)
            .clip(MaterialTheme.shapes.small)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, colors = IronComponentColors.switch())
    }
}

@Composable
private fun AutoStopBanner(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(scheme.surfaceVariant)
            .padding(12.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
    }
}

private const val TICK_MILLIS = 1000L
private const val MINUTES_PER_HOUR = 60L
