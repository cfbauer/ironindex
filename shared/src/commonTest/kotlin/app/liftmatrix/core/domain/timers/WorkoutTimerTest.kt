package app.liftmatrix.core.domain.timers

import app.liftmatrix.core.data.WorkoutTimes
import app.liftmatrix.core.domain.timers.TimerFixture.Companion.BENCH
import app.liftmatrix.core.domain.timers.TimerFixture.Companion.SQUAT
import app.liftmatrix.core.domain.timers.TimerFixture.Companion.TODAY
import app.liftmatrix.core.domain.timers.TimerFixture.Companion.YESTERDAY
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.RunningWorkoutTimer
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

/** The workout timer and workout time (Detail §4.6, data-model.md Workout timer and WorkoutTime, US7 scenario 3). */
class WorkoutTimerTest {
    private fun timerTest(body: suspend TestScope.(TimerFixture) -> Unit) = runTest { body(TimerFixture(this)) }

    private val nine = LocalDateTime(2026, 11, 28, 9, 0)
    private val nineMillis = 1_795_856_400_000L // 2026-11-28 09:00 UTC

    // Start, stop, cancel

    @Test
    fun startKeepsTheRunningStateAndShowsTheChronometer() = timerTest { f ->
        assertEquals(true, f.workout.start(TODAY))

        assertEquals(RunningWorkoutTimer("2026-11-28", nineMillis), f.store.current())
        assertEquals(nineMillis, f.notifier.shownSince)
    }

    @Test
    fun aSecondStartWhileOneRunsIsIgnored() = timerTest { f ->
        f.workout.start(TODAY)
        f.clock.advance(5.minutes)

        assertEquals(false, f.workout.start(YESTERDAY))
        assertEquals(RunningWorkoutTimer("2026-11-28", nineMillis), f.store.current())
    }

    @Test
    fun stopSavesTheDatesWorkoutTimeAndClearsTheTimer() = timerTest { f ->
        f.workout.start(TODAY)
        f.clock.advance(75.minutes)

        f.workout.stop()

        assertEquals(WorkoutTimes(nine, LocalDateTime(2026, 11, 28, 10, 15)), f.times.forDate(TODAY))
        assertNull(f.store.current())
        assertNull(f.notifier.shownSince)
    }

    @Test
    fun stopReplacesAnExistingTimeSoEachDateKeepsOne() = timerTest { f ->
        f.times.save(TODAY, WorkoutTimes(LocalDateTime(2026, 11, 28, 6, 0), LocalDateTime(2026, 11, 28, 7, 0)))
        f.workout.start(TODAY)
        f.clock.advance(30.minutes)

        f.workout.stop()

        assertEquals(WorkoutTimes(nine, LocalDateTime(2026, 11, 28, 9, 30)), f.times.forDate(TODAY))
        assertEquals(1, f.database.workoutTimeQueries.datesWithTime().executeAsList().size)
    }

    @Test
    fun aTimerStartedBeforeMidnightIsSavedOnItsOwnDate() = timerTest { f ->
        f.clock.instant = LocalDateTime(2026, 11, 27, 23, 30).toUtc()
        f.workout.start(YESTERDAY)
        f.clock.advance(60.minutes)

        f.workout.stop()

        val times = f.times.forDate(YESTERDAY)!!
        assertEquals(LocalDateTime(2026, 11, 27, 23, 30), times.start)
        assertEquals(LocalDateTime(2026, 11, 28, 0, 30), times.end)
        assertNull(f.times.forDate(TODAY))
    }

    @Test
    fun cancelTimerSavesNothing() = timerTest { f ->
        f.workout.start(TODAY)
        f.clock.advance(40.minutes)

        f.workout.cancel()

        assertNull(f.times.forDate(TODAY))
        assertNull(f.store.current())
        assertNull(f.notifier.shownSince)
    }

    @Test
    fun stopWithNoTimerRunningDoesNothing() = timerTest { f ->
        f.workout.stop()
        assertNull(f.times.forDate(TODAY))
    }

    @Test
    fun resumeShowsTheChronometerAgainForARunningTimer() = timerTest { f ->
        f.workout.start(TODAY)
        f.notifier.clear() // As after the app's process was stopped.

        f.workout.resume()

        assertEquals(nineMillis, f.notifier.shownSince)
    }

    // The dialog's Save and Delete

    @Test
    fun theDialogSavesAndDeletesTheDatesOneWorkoutTime() = timerTest { f ->
        val times = WorkoutTimes(LocalDateTime(2026, 11, 28, 6, 0), LocalDateTime(2026, 11, 28, 7, 10))

        f.times.save(TODAY, times)
        assertEquals(times, f.times.forDate(TODAY))

        f.times.save(TODAY, times.copy(end = null))
        assertEquals(times.copy(end = null), f.times.forDate(TODAY), "saving again updates the date's row")

        f.times.delete(TODAY)
        assertNull(f.times.forDate(TODAY))
    }

    // Auto-start

    @Test
    fun autoStartStartsOnTheFirstSetSavedTodayWhenOn() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        val first = f.log(BENCH, TODAY, 100.0, 5)

        f.workout.afterSave(TODAY, setOf(first))

        assertEquals(RunningWorkoutTimer("2026-11-28", nineMillis), f.store.current(), "US7 scenario 3")
    }

    @Test
    fun autoStartNeedsTheSettingTodayNoTimerAndNoWorkoutTime() = timerTest { f ->
        val first = f.log(BENCH, TODAY, 100.0, 5)
        f.workout.afterSave(TODAY, setOf(first))
        assertNull(f.store.current(), "the setting is off")

        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        val past = f.log(BENCH, YESTERDAY, 100.0, 5)
        f.workout.afterSave(YESTERDAY, setOf(past))
        assertNull(f.store.current(), "not today")

        f.times.save(TODAY, WorkoutTimes(nine, null))
        f.workout.afterSave(TODAY, setOf(first))
        assertNull(f.store.current(), "the date already has a workout time")
    }

    @Test
    fun autoStartDoesNotFireOnceTheDayHasOtherSets() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        f.log(BENCH, TODAY, 100.0, 5)
        val second = f.log(BENCH, TODAY, 100.0, 5)

        f.workout.afterSave(TODAY, setOf(second))

        assertNull(f.store.current(), "the saved sets aren't all of the day's counted sets")
    }

    @Test
    fun plannedAndPlaceholderSetsDontStopTheFirstRealSetFromStartingIt() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        f.log(SQUAT, TODAY, 140.0, 5, pending = true)
        f.log(SQUAT, TODAY, 0.0, 0)
        val first = f.log(BENCH, TODAY, 100.0, 5)

        f.workout.afterSave(TODAY, setOf(first))

        assertEquals("2026-11-28", f.store.current()?.workoutDate)
    }

    @Test
    fun autoStartIgnoresAStartWhileATimerRuns() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        f.workout.start(TODAY)
        f.clock.advance(10.minutes)
        val first = f.log(BENCH, TODAY, 100.0, 5)

        f.workout.afterSave(TODAY, setOf(first))

        assertEquals(nineMillis, f.store.current()?.startEpochMillis, "the running timer keeps its start")
    }

    @Test
    fun plannedSetsAloneNeverStartItButLoggingTheFirstOneDoes() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        val planned = f.log(SQUAT, TODAY, 140.0, 5, pending = true) // As after applying a routine.

        f.workout.afterSave(TODAY, emptySet())
        assertNull(f.store.current(), "planned sets aren't a workout")

        f.trainingLog.updateValues(planned, SetValues(140.0, 5), clearTimerAutoStart = true)
        f.workout.afterSave(TODAY, setOf(planned))

        assertEquals("2026-11-28", f.store.current()?.workoutDate, "the first real save starts it")
    }

    // Auto-stop

    @Test
    fun autoStopStopsWhenEveryCountedSetIsComplete() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED, true)
        f.preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
        val a = f.log(BENCH, TODAY, 100.0, 5)
        val b = f.log(BENCH, TODAY, 100.0, 5)
        f.log(SQUAT, TODAY, 140.0, 5, pending = true) // Planned sets aren't counted, so they don't hold it open.
        f.workout.start(TODAY)
        f.clock.advance(50.minutes)

        f.trainingLog.setComplete(a, true)
        f.workout.afterCompletionChanged(TODAY)
        assertEquals("2026-11-28", f.store.current()?.workoutDate, "one set is still to do")

        f.trainingLog.setComplete(b, true)
        f.workout.afterCompletionChanged(TODAY)

        assertNull(f.store.current())
        assertEquals(WorkoutTimes(nine, LocalDateTime(2026, 11, 28, 9, 50)), f.times.forDate(TODAY))
    }

    @Test
    fun autoStopNeedsMarkSetsComplete() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED, true)
        val a = f.log(BENCH, TODAY, 100.0, 5)
        f.workout.start(TODAY)
        f.trainingLog.setComplete(a, true)

        f.workout.afterCompletionChanged(TODAY)

        assertEquals("2026-11-28", f.store.current()?.workoutDate)
        assertNull(f.times.forDate(TODAY))
    }

    @Test
    fun autoStopOnlyStopsTheTimerOfThatDate() = timerTest { f ->
        f.preferences.set(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED, true)
        f.preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
        val past = f.log(BENCH, YESTERDAY, 100.0, 5)
        f.workout.start(TODAY)
        f.trainingLog.setComplete(past, true)

        f.workout.afterCompletionChanged(YESTERDAY)

        assertEquals("2026-11-28", f.store.current()?.workoutDate)
    }

    private fun LocalDateTime.toUtc() = toInstant(TimeZone.UTC)
}
