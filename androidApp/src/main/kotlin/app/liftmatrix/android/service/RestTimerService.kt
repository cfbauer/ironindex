package app.liftmatrix.android.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.LaunchRequests
import app.liftmatrix.android.ui.format.minutesSecondsText
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.platform.TimerHost
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * The rest timer's foreground service (Detail §4.5, research R8). It holds the countdown notification on screen while
 * [AndroidTimerHost] is active and stops itself when the host goes idle. The countdown itself is the shared
 * [RestTimer]; the notification's *Cancel* action cancels it, silently.
 *
 * Type `specialUse`, because no other type covers a countdown (AndroidManifest.xml, research R8, T310). Android 13 and
 * earlier don't know the type, and ServiceCompat leaves it out there.
 */
class RestTimerService : Service() {
    private val host: AndroidTimerHost by inject()
    private val restTimer: RestTimer by inject()
    private val scope = MainScope()
    private var watcher: Job? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == ACTION_CANCEL) {
            restTimer.cancel()
        } else {
            // A start through startForegroundService must reach startForeground, even when the timer already ended.
            ServiceCompat.startForeground(
                this,
                TimerNotifications.REST_NOTIFICATION_ID,
                host.notification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        }
        // stopSelfResult(id) keeps the service when a newer start is already on its way (cancel, then start again).
        if (watcher == null) {
            watcher = scope.launch { host.active.collect { active -> if (!active) stopSelfResult(lastStartId) } }
        }
        if (!host.active.value) stopSelfResult(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "app.liftmatrix.action.REST_TIMER_START"
        private const val ACTION_CANCEL = "app.liftmatrix.action.REST_TIMER_CANCEL"

        internal fun startIntent(context: Context): Intent =
            Intent(context, RestTimerService::class.java).setAction(ACTION_START)

        internal fun cancelIntent(context: Context): PendingIntent =
            PendingIntent.getService(
                context,
                0,
                Intent(context, RestTimerService::class.java).setAction(ACTION_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

/**
 * [TimerHost] on Android (contracts/platform-interfaces.md): the foreground service and its notification, a wake lock
 * while the countdown runs, and the finish alert.
 *
 * - The notification is on the rest timer's channel, which shows in the status bar but has no sound or vibration
 *   (T304). It shows the time left as M:SS, `60:00` at the top like the dialog (T306), updated once a second by
 *   [RestTimer], over a bar of the time gone that fills like the running pill's (T307). It has a *Cancel* action and
 *   opens the exercise when tapped.
 * - A partial wake lock keeps the CPU awake from start to stop: with the screen off the CPU would otherwise sleep, and
 *   the monotonic clock the countdown follows stops while it sleeps, so the alert would come late. It is capped at the
 *   timer's length plus a minute.
 * - The finish alert plays here; the service stays up until the alert has finished, so a locked phone still vibrates
 *   the whole pattern.
 *
 * Called from any thread; the state below is guarded by [lock].
 */
class AndroidTimerHost(
    private val context: Context,
    private val alert: RestTimerAlert,
    private val accent: NotificationAccent,
) : TimerHost {
    private class Session(
        val exerciseId: Long,
        val total: Int,
        val remaining: Int,
        val open: PendingIntent,
        val over: Boolean = false,
    )

    private val lock = Any()
    private var session: Session? = null
    private var alertMillis = 0L
    private val running = MutableStateFlow(false)
    private val main = Handler(Looper.getMainLooper())
    private val finishAfterAlert = Runnable { finish() }
    private val cancel: PendingIntent by lazy { RestTimerService.cancelIntent(context) }
    private val wakeLock: PowerManager.WakeLock? by lazy {
        context.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            ?.apply { setReferenceCounted(false) }
    }

    /** True from [start] until the countdown and its alert are over; the service stops when it turns false. */
    val active: StateFlow<Boolean> = running.asStateFlow()

    override fun start(exerciseId: Long, totalSeconds: Int) {
        val open = TimerNotifications.activityIntent(
            context,
            OPEN_EXERCISE_REQUEST,
            LaunchRequests.openExercise(context, exerciseId),
        )
        synchronized(lock) {
            main.removeCallbacks(finishAfterAlert)
            session = Session(exerciseId, totalSeconds, totalSeconds, open)
            running.value = true
        }
        wakeLock?.acquire((totalSeconds + WAKE_LOCK_SLACK_SECONDS) * MILLIS_PER_SECOND)
        try {
            ContextCompat.startForegroundService(context, RestTimerService.startIntent(context))
        } catch (_: IllegalStateException) {
            // Android 12 and later refuse a foreground service started from the background. Starts come from the
            // training screen, so this shouldn't happen; if it does, the countdown still runs on time under the wake
            // lock and shows as a plain notification.
            synchronized(lock) { post() }
        }
    }

    override fun update(remainingSeconds: Int) {
        synchronized(lock) {
            val current = session ?: return
            session = Session(current.exerciseId, current.total, remainingSeconds, current.open)
            post()
        }
    }

    override fun stop() {
        synchronized(lock) {
            val current = session ?: return
            if (current.over) {
                // RestTimer stops right after the alert; hold the service and the wake lock until the alert is done.
                main.removeCallbacks(finishAfterAlert)
                main.postDelayed(finishAfterAlert, alertMillis)
                return
            }
        }
        finish()
    }

    override fun alert(sound: Boolean, volume: Float, vibrate: Boolean) {
        synchronized(lock) {
            val current = session ?: return
            session = Session(current.exerciseId, current.total, 0, current.open, over = true)
            alertMillis = alert.lengthMillis(sound, vibrate)
            post()
        }
        main.post { alert.play(sound, volume, vibrate) }
    }

    /** The notification for the service to show; a plain one when the timer ended before the service started. */
    fun notification(): Notification = synchronized(lock) { session?.let(::build) } ?: idle()

    private fun finish() {
        synchronized(lock) {
            main.removeCallbacks(finishAfterAlert)
            session = null
            running.value = false
            NotificationManagerCompat.from(context).cancel(TimerNotifications.REST_NOTIFICATION_ID)
        }
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    // Caller holds [lock], so a notification for a finished timer is never posted after [finish] removed it.
    @SuppressLint("MissingPermission") // canPost checks POST_NOTIFICATIONS.
    private fun post() {
        val current = session ?: return
        if (!TimerNotifications.canPost(context)) return
        NotificationManagerCompat.from(context).notify(TimerNotifications.REST_NOTIFICATION_ID, build(current))
    }

    private fun build(current: Session): Notification {
        val text = if (current.over) {
            context.getString(R.string.rest_timer_notification_over)
        } else {
            context.getString(R.string.rest_timer_notification_left, minutesSecondsText(current.remaining.toLong()))
        }
        // The time gone, as the running pill shows it: empty at the start, full at 0:00 (T307).
        val gone = if (current.over) current.total else current.total - current.remaining
        return builder()
            .setContentText(text)
            .setProgress(current.total, gone, false)
            .setContentIntent(current.open)
            .addAction(R.drawable.ic_close, context.getString(R.string.action_cancel), cancel)
            .build()
    }

    private fun idle(): Notification = builder().build()

    private fun builder(): NotificationCompat.Builder =
        NotificationCompat.Builder(context, TimerNotifications.REST_CHANNEL)
            .setSmallIcon(TimerNotifications.SMALL_ICON)
            .setColor(accent.color())
            .setContentTitle(context.getString(R.string.rest_timer_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Android 12 and later otherwise hold a new foreground-service notification back for up to 10 s.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

    private companion object {
        const val WAKE_LOCK_TAG = "LiftMatrix:RestTimer"
        const val WAKE_LOCK_SLACK_SECONDS = 60
        const val MILLIS_PER_SECOND = 1000L
        const val OPEN_EXERCISE_REQUEST = 1
    }
}

/**
 * The rest timer's finish alert (Detail §4.5): the vibration pattern 0 / 1500 / 1000 / 1500 ms and a beep at
 * `rest_timer_volume`.
 *
 * - The vibration uses the alarm usage, so it still runs with the screen off.
 * - The beep plays as media and briefly ducks other audio, so with headphones in it is heard over music rather than
 *   from the phone's speaker.
 */
class RestTimerAlert(private val context: Context) {
    fun lengthMillis(sound: Boolean, vibrate: Boolean): Long = when {
        vibrate -> PATTERN.sum()
        sound -> SOUND_MILLIS
        else -> 0L
    }

    /** Plays the alert; on the main thread. Settings › Rest Timer › Volume plays the beep alone, to judge the level. */
    fun play(sound: Boolean, volume: Float, vibrate: Boolean) {
        if (vibrate) vibrate()
        if (sound) beep(volume.coerceIn(0f, 1f))
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator?.hasVibrator() != true) return
        val effect = VibrationEffect.createWaveform(PATTERN, NO_REPEAT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION") // The replacement, VibrationAttributes, is Android 13 and later.
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun beep(volume: Float) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val player = MediaPlayer.create(context, R.raw.rest_timer_beep, attributes, audio.generateAudioSessionId())
            ?: return
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .build()
        val done = {
            player.release()
            audio.abandonAudioFocusRequest(focus)
        }
        player.setOnCompletionListener { done() }
        player.setOnErrorListener { _, _, _ ->
            done()
            true
        }
        player.setVolume(volume, volume)
        audio.requestAudioFocus(focus)
        player.start()
    }

    private companion object {
        val PATTERN = longArrayOf(0, 1500, 1000, 1500)
        const val NO_REPEAT = -1
        const val SOUND_MILLIS = 1500L
    }
}
