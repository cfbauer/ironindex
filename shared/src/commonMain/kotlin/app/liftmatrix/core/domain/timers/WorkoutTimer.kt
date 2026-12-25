package app.liftmatrix.core.domain.timers

import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.data.WorkoutTimes
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.core.platform.WorkoutTimerNotifier
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.RunningWorkoutTimer
import app.liftmatrix.core.prefs.WorkoutTimerStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * The workout timer (Detail §4.6, data-model.md Workout timer): `IDLE → RUNNING → STOPPED`. Its running state (the
 * date and the start) lives in [WorkoutTimerStore], outside every backup, and shows as the chronometer notification
 * ([WorkoutTimerNotifier]). Stop saves the date's single `WorkoutTime` row, start to now, replacing any it had; Cancel
 * Timer saves nothing. One timer at a time: a start while one runs is ignored.
 *
 * The automatic rules:
 * - **Auto-start** (`workout_time_auto_start_enabled`) after a save, when the date is today, no timer runs, the date
 *   has no workout time, and the saved sets are exactly the day's counted sets (the first sets of the workout).
 *   Applying a routine never starts it: planned sets aren't a workout until one is saved.
 * - **Auto-stop** (`workout_time_auto_stop_enabled`, which needs `mark_sets_complete`) when every counted set of the
 *   running timer's date is complete.
 *
 * Database reads and writes are blocking; call off the main thread.
 */
class WorkoutTimer(
    private val store: WorkoutTimerStore,
    private val times: WorkoutTimeRepository,
    private val trainingLog: TrainingLogRepository,
    private val notifier: WorkoutTimerNotifier,
    private val preferences: PreferenceStore,
    private val clock: Clock,
) {
    private val changing = Mutex()

    /** The running timer, or null. */
    val running: Flow<RunningWorkoutTimer?> = store.running

    /** Start Timer for [date]; false (and nothing changes) when a timer already runs. */
    suspend fun start(date: LocalDate): Boolean = changing.withLock { startLocked(date) }

    /** Stop Timer: saves the running date's workout time, from the start to now, and clears the timer. */
    suspend fun stop() = changing.withLock { stopLocked() }

    /** Cancel Timer: clears the timer and saves nothing. */
    suspend fun cancel() = changing.withLock {
        store.clear()
        notifier.clear()
    }

    /** Shows the chronometer again for a timer that was running when the app's process ended. */
    suspend fun resume() {
        store.current()?.let { notifier.show(it.startEpochMillis) }
    }

    /** After a save on [date] of [savedSetIds]: auto-start when the rule holds. */
    suspend fun afterSave(date: LocalDate, savedSetIds: Set<Long>) = changing.withLock {
        val counted = trainingLog.countedSets(date).map { it.id }.toSet()
        if (counted.isNotEmpty() && counted == savedSetIds && mayAutoStart(date)) startLocked(date)
    }

    /** After a set on [date] is ticked or unticked complete: auto-stop when every counted set is complete. */
    suspend fun afterCompletionChanged(date: LocalDate) = changing.withLock {
        val timer = store.current() ?: return@withLock
        val autoStop = preferences.get(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED) &&
            preferences.get(PrefKeys.MARK_SETS_COMPLETE)
        val counted = trainingLog.countedSets(date)
        val allDone = counted.isNotEmpty() && counted.all { it.isComplete }
        if (autoStop && timer.workoutDate == date.toString() && allDone) stopLocked()
    }

    private suspend fun mayAutoStart(date: LocalDate): Boolean =
        preferences.get(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED) &&
            date == clock.today() &&
            store.current() == null &&
            times.forDate(date) == null

    private suspend fun startLocked(date: LocalDate): Boolean {
        if (store.current() != null) return false
        val startMillis = clock.now().toEpochMilliseconds()
        store.start(RunningWorkoutTimer(date.toString(), startMillis))
        notifier.show(startMillis)
        return true
    }

    private suspend fun stopLocked() {
        val timer = store.current() ?: return
        val zone = clock.timeZone()
        val start = Instant.fromEpochMilliseconds(timer.startEpochMillis).toLocalDateTime(zone)
        times.save(LocalDate.parse(timer.workoutDate), WorkoutTimes(start, clock.now().toLocalDateTime(zone)))
        store.clear()
        notifier.clear()
    }
}
