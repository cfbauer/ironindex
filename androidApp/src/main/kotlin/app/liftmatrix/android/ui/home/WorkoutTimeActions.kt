package app.liftmatrix.android.ui.home

import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.data.WorkoutTimes
import app.liftmatrix.core.domain.timers.WorkoutTimer
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** A running workout timer as the dialog shows it: the date it belongs to and when it started. */
data class RunningWorkout(val date: LocalDate, val start: LocalDateTime, val startInstant: Instant)

/** The workout timer's automatic rules (Detail §4.6), and Mark Sets Complete, which Auto Stop needs. */
data class WorkoutTimerSettings(
    val autoStart: Boolean = false,
    val autoStop: Boolean = false,
    val markSetsComplete: Boolean = false,
)

/**
 * What the workout time dialog reads and does (Detail §4.6). It is opened from Home's ⋮ menu and from the workout
 * timer notification, so it doesn't belong to one screen's view model. Writes run in [scope], off the main thread, so
 * closing the dialog right after Save never cancels the write.
 */
@Suppress("TooManyFunctions") // One small function per thing the dialog can do; each is a single call.
class WorkoutTimeActions(
    private val timer: WorkoutTimer,
    private val times: WorkoutTimeRepository,
    private val preferences: PreferenceStore,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    val running: Flow<RunningWorkout?> = timer.running.map { stored ->
        stored?.let {
            val start = Instant.fromEpochMilliseconds(it.startEpochMillis)
            RunningWorkout(LocalDate.parse(it.workoutDate), start.toLocalDateTime(clock.timeZone()), start)
        }
    }

    val settings: Flow<WorkoutTimerSettings> = combine(
        preferences.observe(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED),
        preferences.observe(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED),
        preferences.observe(PrefKeys.MARK_SETS_COMPLETE),
        ::WorkoutTimerSettings,
    )

    /** The date's saved workout time, kept current. */
    fun times(date: LocalDate): Flow<WorkoutTimes?> = times.observe(date)

    fun now(): Instant = clock.now()

    fun today(): LocalDate = clock.today()

    /** The clock time now, to the minute: where a time picker opens when nothing is set yet. */
    fun nowTime(): LocalTime = clock.now().toLocalDateTime(clock.timeZone()).time.let { LocalTime(it.hour, it.minute) }

    /** The date the running timer belongs to, or null when none runs. */
    suspend fun runningDate(): LocalDate? = withContext(Dispatchers.IO) { running.first()?.date }

    fun startTimer(date: LocalDate) = write { timer.start(date) }

    /** Stop Timer: saves the running timer's date's workout time. */
    fun stopTimer() = write { timer.stop() }

    /** Cancel Timer: the timer stops and nothing is saved. */
    fun cancelTimer() = write { timer.cancel() }

    /** Shows the timer's notification again, after notifications were just allowed. */
    fun showNotification() = write { timer.resume() }

    /** Inserts or replaces the date's single workout time. */
    fun save(date: LocalDate, start: LocalDateTime, end: LocalDateTime?) = write {
        times.save(date, WorkoutTimes(start, end))
    }

    fun delete(date: LocalDate) = write { times.delete(date) }

    fun setAutoStart(on: Boolean) = write { preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, on) }

    fun setAutoStop(on: Boolean) = write { preferences.set(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED, on) }

    private fun write(block: suspend () -> Unit) {
        scope.launch(Dispatchers.IO) { block() }
    }
}
