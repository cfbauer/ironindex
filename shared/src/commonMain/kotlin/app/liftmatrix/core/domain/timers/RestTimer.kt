package app.liftmatrix.core.domain.timers

import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.platform.TimerHost
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.math.ceil
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Where the rest timer is: idle, or counting down [remainingSeconds] of [totalSeconds] for [exerciseId]. */
sealed interface RestTimerState {
    data object Idle : RestTimerState

    data class Running(val exerciseId: Long, val totalSeconds: Int, val remainingSeconds: Int) : RestTimerState
}

/** What a start did. */
enum class RestTimerStart { STARTED, ALREADY_RUNNING, OUT_OF_RANGE }

/** Who started the timer: the user from the rest timer dialog, or a save with `rest_timer_auto_start` on. */
enum class StartedBy { USER, AUTOMATIC }

/**
 * The rest timer (Detail §4.5, data-model.md Rest timer): one at a time, 1–3600 s, counting down once a second
 * through [TimerHost] (the foreground notification) and [state] (the app-bar countdown). At zero it alerts with the
 * sound and vibration the preferences ask for; Cancel stops it silently. Pause is a cancel and a new start from the
 * seconds shown.
 *
 * The countdown follows [timeSource], not the number of ticks, so a late tick never makes it run long. Reads of the
 * exercise are blocking database work; call [start] and [defaultSeconds] off the main thread.
 */
class RestTimer(
    private val host: TimerHost,
    private val preferences: PreferenceStore,
    private val exercises: ExerciseRepository,
    private val scope: CoroutineScope,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    private val current = MutableStateFlow<RestTimerState>(RestTimerState.Idle)
    val state: StateFlow<RestTimerState> = current.asStateFlow()

    // Read by cancel() on the main thread, written by start() off it.
    @Volatile
    private var countdown: Job? = null
    private val starting = Mutex()

    /** The duration the dialog opens on: the exercise's own `default_rest_time`, else `rest_timer_seconds`. */
    suspend fun defaultSeconds(exerciseId: Long): Int =
        exercises.byId(exerciseId)?.defaultRestTime?.takeIf { it > 0 }
            ?: preferences.get(PrefKeys.REST_TIMER_SECONDS).toInt()

    /**
     * Starts a [seconds] countdown for [exerciseId]. Ignored while one runs; refused outside 1–3600 s. A duration the
     * user starts from the dialog becomes the global default (`rest_timer_seconds`) when the exercise has no default of
     * its own (US7 scenario 2).
     */
    suspend fun start(exerciseId: Long, seconds: Int, by: StartedBy): RestTimerStart = starting.withLock {
        when {
            current.value is RestTimerState.Running -> RestTimerStart.ALREADY_RUNNING
            seconds !in RANGE -> RestTimerStart.OUT_OF_RANGE
            else -> {
                if (by == StartedBy.USER && exercises.byId(exerciseId)?.defaultRestTime == null) {
                    preferences.set(PrefKeys.REST_TIMER_SECONDS, seconds.toLong())
                }
                // The countdown and the notification exist before Running shows, so a cancel() as soon as it shows
                // (from the main thread, while this runs off it) finds the job to stop and stops the notification
                // after it started.
                val job = scope.launch(start = CoroutineStart.LAZY) { countDown(exerciseId, seconds) }
                countdown = job
                host.start(exerciseId, seconds)
                current.value = RestTimerState.Running(exerciseId, seconds, seconds)
                job.start()
                RestTimerStart.STARTED
            }
        }
    }

    /** Stops the countdown at once, without a sound. */
    fun cancel() {
        if (current.value !is RestTimerState.Running) return
        countdown?.cancel()
        countdown = null
        current.value = RestTimerState.Idle
        host.stop()
    }

    private suspend fun countDown(exerciseId: Long, total: Int) {
        val end = timeSource.markNow() + total.seconds
        var shown = RestTimerState.Running(exerciseId, total, total)
        while (shown.remainingSeconds > 0) {
            val left = -end.elapsedNow()
            val remaining = ceil(left.inWholeMilliseconds / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)
            if (remaining != shown.remainingSeconds) {
                val next = RestTimerState.Running(exerciseId, total, remaining)
                // Only from the state this countdown last set: a cancel() in between has set Idle, which stays.
                if (!current.compareAndSet(shown, next)) return
                shown = next
                host.update(remaining)
            }
            if (remaining > 0) delay(left - (remaining - 1).seconds)
        }
        finish(shown)
    }

    private suspend fun finish(atZero: RestTimerState.Running) {
        val sound = preferences.get(PrefKeys.REST_TIMER_SOUND)
        val vibrate = preferences.get(PrefKeys.REST_TIMER_VIBRATE)
        if (current.value != atZero) return // Cancelled at zero: no alert.
        if (sound || vibrate) host.alert(sound, preferences.get(PrefKeys.REST_TIMER_VOLUME), vibrate)
        countdown = null
        if (current.compareAndSet(atZero, RestTimerState.Idle)) host.stop()
    }

    companion object {
        val RANGE: IntRange = 1..3600

        /** The dialog's − and +: 10 s at a time, never outside [RANGE]. */
        fun step(seconds: Int, direction: Int): Int = (seconds + direction * STEP_SECONDS).coerceIn(RANGE)

        private const val STEP_SECONDS = 10
        private const val MILLIS_PER_SECOND = 1000.0
    }
}
