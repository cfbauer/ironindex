package app.liftmatrix.android.ui.training

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.platform.rememberNotificationPermissionRequest
import app.liftmatrix.android.platform.rememberNotificationsAllowed
import app.liftmatrix.android.ui.components.dialogContainerColor
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.minutesSecondsSpoken
import app.liftmatrix.android.ui.format.minutesSecondsText
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.domain.timers.RestTimerState
import app.liftmatrix.core.platform.PermissionGate
import app.liftmatrix.core.prefs.PrefKeys
import org.koin.compose.koinInject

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
 * primaryContainer. The time is M:SS, `60:00` at the top, as in the dialog (T306). The bar moves once a second with the
 * time; TalkBack reads only the time left.
 */
@Composable
internal fun RunningPill(running: RestTimerState.Running, onClick: () -> Unit) {
    val description = pluralStringResource(
        R.plurals.rest_timer_running_description,
        running.remainingSeconds,
        running.remainingSeconds,
    )
    val scheme = MaterialTheme.colorScheme
    val elapsed = IronTheme.colors.timerElapsed
    val layout = remember { PillLayout() }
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
            .clearAndSetSemantics {
                contentDescription = description
                // The time's own layout action, which clearAndSetSemantics drops: for accessibility services, and so
                // the timers test can read the time shown (T306).
                getTextLayoutResult { results -> layout.result?.let(results::add) != null }
            }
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
                minutesSecondsText(running.remainingSeconds.toLong(), currentLocale()),
                style = IronTheme.numerals.timer,
                color = scheme.onPrimaryContainer,
                onTextLayout = { layout.result = it },
            )
        }
    }
}

/** The pill's last text layout, for its semantics' layout action. */
private class PillLayout {
    var result: TextLayoutResult? = null
}

/**
 * The rest timer dialog (Detail §4.5, design "Logging — set rest timer"): the title, − / time / +, and one play or
 * pause circle. The time shows as M:SS. It has no text buttons: tapping outside it or Back closes it, like any Android
 * dialog.
 *
 * - **No rest running:** the time, opening on the exercise's default rest time, else the global one. Only − and +
 *   change it, 10 seconds at a time within 1–3600; it can't be typed. Play starts the rest from it and closes the
 *   dialog.
 * - **A rest running** (opened from the pill): the time left, counting down, with − and + off. Pause stops the rest
 *   silently and keeps that time in the dialog, so play carries on from it (the pause is a stop plus a start).
 *   The dialog closes by itself when the rest ends or is cancelled from the notification.
 *
 * When notifications are off, a banner says the countdown won't show outside the app and opens system settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestTimerDialog(
    viewModel: TrainingViewModel,
    gate: PermissionGate,
    onStarted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by viewModel.restTimerState.collectAsStateWithLifecycle()
    val allowed by rememberNotificationsAllowed(gate)
    var seconds by rememberSaveable { mutableIntStateOf(PrefKeys.REST_TIMER_SECONDS.default.toInt()) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var pausedHere by remember { mutableStateOf(false) }
    var sawRunning by remember { mutableStateOf(false) }
    val running = state as? RestTimerState.Running

    LaunchedEffect(Unit) {
        if (!loaded) {
            if (viewModel.restTimerState.value is RestTimerState.Idle) {
                seconds = viewModel.restDefaultSeconds().coerceIn(RestTimer.RANGE)
            }
            loaded = true
        }
    }
    LaunchedEffect(running != null) {
        when {
            running != null -> sawRunning = true
            sawRunning && !pausedHere -> onDismiss()
            else -> {
                sawRunning = false
                pausedHere = false
            }
        }
    }
    if (!loaded) return

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = dialogContainerColor(),
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            ) {
                // 24 sp, as its comp draws it; other dialog titles are 22 sp.
                Text(
                    stringResource(R.string.rest_timer_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                if (!allowed) NotificationsOffBanner(onOpenSettings = gate::openNotificationSettings)
                RestTimeStepper(
                    seconds = running?.remainingSeconds ?: seconds,
                    running = running != null,
                    onStep = { direction -> seconds = RestTimer.step(seconds, direction) },
                )
                PlayPauseButton(
                    running = running,
                    seconds = seconds,
                    onPlay = {
                        viewModel.startRest(seconds)
                        onStarted()
                        onDismiss()
                    },
                    onPause = { left ->
                        pausedHere = true
                        seconds = left.coerceIn(RestTimer.RANGE)
                        viewModel.stopRest()
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/** −, the time and +; − and + go below the time at large font sizes (FR-097, tokens.md). */
@Composable
private fun RestTimeStepper(seconds: Int, running: Boolean, onStep: (direction: Int) -> Unit) {
    val restack = LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE
    val less: @Composable () -> Unit = {
        StepButton(
            icon = R.drawable.ic_remove,
            description = stringResource(R.string.rest_timer_less),
            enabled = !running && seconds > RestTimer.RANGE.first,
            onClick = { onStep(-1) },
        )
    }
    val more: @Composable () -> Unit = {
        StepButton(
            icon = R.drawable.ic_add,
            description = stringResource(R.string.rest_timer_more),
            enabled = !running && seconds < RestTimer.RANGE.last,
            onClick = { onStep(1) },
        )
    }
    if (restack) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            RestTimeValue(seconds, running, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                less()
                more()
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            less()
            RestTimeValue(seconds, running, Modifier.weight(1f))
            more()
        }
    }
}

/**
 * The time as M:SS (`3:00`), read as "3 minutes" or "1 minute 15 seconds". While no rest runs it's a polite live
 * region, so each step is announced; during a rest it isn't one, or TalkBack would speak every second.
 */
@Composable
private fun RestTimeValue(seconds: Int, running: Boolean, modifier: Modifier) {
    val shown = minutesSecondsText(seconds.toLong(), currentLocale())
    val spoken = minutesSecondsSpoken(seconds)
    Text(
        shown,
        style = IronTheme.numerals.timerDialog,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = modifier.clearAndSetSemantics {
            // TalkBack reads the description, not the text; the text keeps the M:SS shown findable.
            text = AnnotatedString(shown)
            contentDescription = spoken
            if (!running) liveRegion = LiveRegionMode.Polite
        },
    )
}

/** − or +: a 64 × 56 dp tonal block like the training screen's steppers (design "Set rest timer"). */
@Composable
private fun StepButton(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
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
            .heightIn(min = IronTheme.spacing.stepperButtonHeight),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(StepIconSize))
    }
}

/**
 * The 64 dp Volt circle (design "Set rest timer"): play while no rest runs, read as "Start rest timer, 3 minutes";
 * pause while one does, read as "Pause rest timer, 2 minutes 53 seconds left".
 */
@Composable
private fun PlayPauseButton(
    running: RestTimerState.Running?,
    seconds: Int,
    onPlay: () -> Unit,
    onPause: (secondsLeft: Int) -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (icon, label) = if (running != null) {
        val left = minutesSecondsSpoken(running.remainingSeconds)
        R.drawable.ic_pause_filled to stringResource(R.string.rest_timer_pause, left)
    } else {
        R.drawable.ic_play_arrow_filled to stringResource(R.string.rest_timer_play, minutesSecondsSpoken(seconds))
    }
    FilledIconButton(
        onClick = { if (running != null) onPause(running.remainingSeconds) else onPlay() },
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
        ),
        modifier = modifier.size(PlayButtonSize),
    ) {
        Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(PlayIconSize))
    }
}

private val StepIconSize = 26.dp
private val PlayButtonSize = 64.dp
private val PlayIconSize = 30.dp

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

