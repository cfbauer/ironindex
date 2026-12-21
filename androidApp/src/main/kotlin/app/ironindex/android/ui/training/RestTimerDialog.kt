package app.ironindex.android.ui.training

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.platform.rememberNotificationPermissionRequest
import app.ironindex.android.platform.rememberNotificationsAllowed
import app.ironindex.android.ui.components.IronAlertDialog
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.format.clockText
import app.ironindex.android.ui.format.currentLocale
import app.ironindex.android.ui.format.formatWhole
import app.ironindex.android.ui.theme.ActionStyle
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.ironindex.android.ui.theme.TimerStepStyle
import app.ironindex.core.domain.timers.RestTimer
import app.ironindex.core.domain.timers.RestTimerState
import app.ironindex.core.platform.PermissionGate
import org.koin.compose.koinInject

/** At most "3600": four digits, nothing but digits. */
private const val MAX_DIGITS = 4
private val SecondsInput = InputTransformation {
    if (length > MAX_DIGITS || !asCharSequence().all(Char::isDigit)) revertAllChanges()
}

/**
 * The rest timer in the training screen's app bar (Detail §4.5, design "Logging — rest timer running"): a timer button
 * while idle, and while a rest runs a Volt-tone pill with the time left. Either opens [RestTimerDialog]. The timer is
 * the app's one rest timer, so the pill shows on every exercise's screen, whichever exercise started it.
 */
@Composable
fun RestTimerAction(viewModel: TrainingViewModel) {
    val state by viewModel.restTimerState.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val gate = koinInject<PermissionGate>()
    // Registered here, not in the dialog, which closes as the request opens.
    val askForNotifications = rememberNotificationPermissionRequest(gate)

    when (val current = state) {
        RestTimerState.Idle -> IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_timer), stringResource(R.string.rest_timer_open))
        }
        is RestTimerState.Running -> RunningPill(current, onClick = { open = true })
    }
    if (open) {
        RestTimerDialog(
            viewModel = viewModel,
            gate = gate,
            onStarted = askForNotifications,
            onDismiss = { open = false },
        )
    }
}

/**
 * The pill while a rest runs (Detail §4.5, design "Logging — rest timer"): the time left, over a `timer.elapsed` bar
 * that grows from the start edge as the rest runs, empty at the start and full at 0:00. The rest of the pill is
 * primaryContainer. The bar moves once a second with the time; TalkBack reads only the time left.
 */
@Composable
private fun RunningPill(running: RestTimerState.Running, onClick: () -> Unit) {
    val description = pluralStringResource(
        R.plurals.rest_timer_running_description,
        running.remainingSeconds,
        running.remainingSeconds,
    )
    val scheme = MaterialTheme.colorScheme
    val elapsed = IronTheme.colors.timerElapsed
    val gone = if (running.totalSeconds > 0) {
        (running.totalSeconds - running.remainingSeconds).toFloat().div(running.totalSeconds).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = IronTheme.spacing.touchTarget)
            .widthIn(min = IronTheme.spacing.touchTarget)
            .clip(IronTheme.shapes.full)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = 2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .heightIn(min = IronTheme.spacing.chipVisual)
                .clip(IronTheme.shapes.full)
                .background(scheme.primaryContainer)
                .drawBehind {
                    val width = size.width * gone
                    val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                    drawRect(elapsed, topLeft = Offset(start, 0f), size = Size(width, size.height))
                }
                .padding(start = 10.dp, end = 12.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_timer),
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                clockText(running.remainingSeconds.toLong(), currentLocale()),
                style = IronTheme.numerals.timer,
                color = scheme.onPrimaryContainer,
            )
        }
    }
}

/**
 * The rest timer dialog (Detail §4.5, design "Logging — set rest timer").
 *
 * - **Idle:** the duration in seconds, typed or stepped by 10 with −10 / +10 (kept within 1–3600), opening on the
 *   exercise's default rest time, else the global one. *Start* starts it; a duration outside 1–3600 can't be started.
 * - **Running:** the seconds left, counting down. *Stop* stops it silently and leaves those seconds in the dialog, so
 *   *Start* carries on from them (pause is stop plus start). The dialog closes when the countdown ends or is
 *   cancelled from the notification.
 *
 * When notifications are off, a banner says the countdown won't show outside the app and opens system settings.
 */
@Suppress("LongMethod")
@Composable
private fun RestTimerDialog(
    viewModel: TrainingViewModel,
    gate: PermissionGate,
    onStarted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by viewModel.restTimerState.collectAsStateWithLifecycle()
    val allowed by rememberNotificationsAllowed(gate)
    val seconds = rememberTextFieldState()
    var loaded by rememberSaveable { mutableStateOf(false) }
    var stoppedHere by remember { mutableStateOf(false) }
    var sawRunning by remember { mutableStateOf(false) }
    val running = state as? RestTimerState.Running

    LaunchedEffect(Unit) {
        if (!loaded) {
            if (viewModel.restTimerState.value is RestTimerState.Idle) {
                seconds.setTextAndPlaceCursorAtEnd(viewModel.restDefaultSeconds().toString())
            }
            loaded = true
        }
    }
    LaunchedEffect(running != null) {
        when {
            running != null -> sawRunning = true
            sawRunning && !stoppedHere -> onDismiss()
            else -> {
                sawRunning = false
                stoppedHere = false
            }
        }
    }
    if (!loaded) return

    val typed = seconds.text.toString().toIntOrNull()
    val valid = typed != null && typed in RestTimer.RANGE

    IronAlertDialog(
        onDismissRequest = onDismiss,
        // 24 sp, as its comp draws it; other dialog titles are 22 sp.
        title = { Text(stringResource(R.string.rest_timer_title), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (!allowed) NotificationsOffBanner(onOpenSettings = gate::openNotificationSettings)
                SecondsPicker(
                    seconds = seconds,
                    running = running,
                    valid = valid,
                    onStep = { direction ->
                        val next = RestTimer.step(typed ?: 0, direction)
                        seconds.setTextAndPlaceCursorAtEnd(next.toString())
                    },
                )
            }
        },
        confirmButton = {
            if (running != null) {
                DialogConfirmButton(
                    label = stringResource(R.string.rest_timer_stop),
                    onClick = {
                        stoppedHere = true
                        seconds.setTextAndPlaceCursorAtEnd(running.remainingSeconds.toString())
                        viewModel.stopRest()
                    },
                )
            } else {
                DialogConfirmButton(
                    label = stringResource(R.string.rest_timer_start),
                    enabled = valid,
                    onClick = {
                        viewModel.startRest(typed ?: return@DialogConfirmButton)
                        onStarted()
                        onDismiss()
                    },
                )
            }
        },
        dismissButton = {
            if (running != null) {
                DialogDismissButton(onDismiss, stringResource(R.string.action_close))
            } else {
                DialogDismissButton(onDismiss)
            }
        },
    )
}

/** −10, the seconds and +10; the buttons go below the number at large font sizes (FR-097, tokens.md). */
@Composable
private fun SecondsPicker(
    seconds: TextFieldState,
    running: RestTimerState.Running?,
    valid: Boolean,
    onStep: (direction: Int) -> Unit,
) {
    val restack = LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE
    val less: @Composable () -> Unit = {
        StepButton(
            label = stringResource(R.string.rest_timer_minus_ten),
            description = stringResource(R.string.rest_timer_less),
            enabled = running == null,
            onClick = { onStep(-1) },
        )
    }
    val more: @Composable () -> Unit = {
        StepButton(
            label = stringResource(R.string.rest_timer_plus_ten),
            description = stringResource(R.string.rest_timer_more),
            enabled = running == null,
            onClick = { onStep(1) },
        )
    }
    if (restack) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            SecondsValue(seconds, running, valid, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                less()
                more()
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            less()
            SecondsValue(seconds, running, valid, Modifier.weight(1f))
            more()
        }
    }
}

@Composable
private fun SecondsValue(
    seconds: TextFieldState,
    running: RestTimerState.Running?,
    valid: Boolean,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = currentLocale()
    val style = IronTheme.numerals.timerDialog.copy(color = scheme.onSurface, textAlign = TextAlign.Center)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (running != null) {
            Text(formatWhole(running.remainingSeconds.toLong(), locale), style = style)
        } else {
            val label = stringResource(R.string.rest_timer_seconds_label)
            BasicTextField(
                state = seconds,
                inputTransformation = SecondsInput,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = style,
                cursorBrush = SolidColor(scheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        val typed = seconds.text.toString().toIntOrNull()
        val summary = when {
            running != null -> stringResource(
                R.string.rest_timer_seconds_left_summary,
                clockText(running.remainingSeconds.toLong(), locale),
            )
            valid && typed != null ->
                stringResource(R.string.rest_timer_seconds_summary, clockText(typed.toLong(), locale))
            else -> stringResource(R.string.rest_timer_out_of_range)
        }
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall,
            color = if (running != null || valid) scheme.onSurfaceVariant else scheme.error,
            textAlign = TextAlign.Center,
        )
    }
}

/** −10 or +10: a 64 × 56 dp tonal block like the training screen's steppers (design "Set rest timer"). */
@Composable
private fun StepButton(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .widthIn(min = IronTheme.spacing.stepperButtonWidth)
            .heightIn(min = IronTheme.spacing.stepperButtonHeight)
            .semantics { contentDescription = description },
    ) {
        Text(
            label,
            style = TimerStepStyle,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/** Shown when notifications are off: the timer still runs, but nothing shows outside the app (Detail §4.5). */
@Composable
private fun NotificationsOffBanner(onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(scheme.surfaceVariant)
            .padding(start = 12.dp, top = 12.dp, end = 4.dp, bottom = 4.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.rest_timer_notifications_off),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                modifier = Modifier.padding(end = 8.dp),
            )
            TextButton(
                onClick = onOpenSettings,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.onSurface),
                modifier = Modifier.align(Alignment.End).heightIn(min = IronTheme.spacing.touchTarget),
            ) {
                Text(stringResource(R.string.rest_timer_notifications_settings), style = ActionStyle)
            }
        }
    }
}

