package app.liftmatrix.core.domain.timers

import app.liftmatrix.core.domain.timers.TimerFixture.Companion.BENCH
import app.liftmatrix.core.domain.timers.TimerFixture.Companion.SQUAT
import app.liftmatrix.core.prefs.PrefKeys
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The rest timer (Detail §4.5, data-model.md Rest timer, US7 scenarios 1–2). */
class RestTimerTest {
    private fun timerTest(body: suspend TestScope.(TimerFixture) -> Unit) = runTest { body(TimerFixture(this)) }

    @Test
    fun theDefaultIsTheExercisesOwnRestTimeElseTheGlobalOne() = timerTest { f ->
        f.exercises.updateDefaultRestTime(SQUAT, 240)

        assertEquals(240, f.rest.defaultSeconds(SQUAT))
        assertEquals(180, f.rest.defaultSeconds(BENCH), "rest_timer_seconds starts at 180")

        f.preferences.set(PrefKeys.REST_TIMER_SECONDS, 90L)
        assertEquals(90, f.rest.defaultSeconds(BENCH))
    }

    @Test
    fun itCountsDownOnceASecondAndAlertsAtZero() = timerTest { f ->
        f.preferences.set(PrefKeys.REST_TIMER_SOUND, true)
        f.preferences.set(PrefKeys.REST_TIMER_VOLUME, 0.7f)

        assertEquals(RestTimerStart.STARTED, f.rest.start(BENCH, 3, StartedBy.AUTOMATIC))
        runCurrent()
        assertEquals(RestTimerState.Running(BENCH, 3, 3), f.rest.state.value)
        assertEquals(BENCH, f.host.runningExerciseId)

        advanceTimeBy(1.seconds + 1.milliseconds)
        assertEquals(RestTimerState.Running(BENCH, 3, 2), f.rest.state.value)

        advanceTimeBy(2.seconds)
        runCurrent()
        assertEquals(RestTimerState.Idle, f.rest.state.value)
        assertEquals(listOf(3, 2, 1, 0), f.host.updates, "the notification shows every second")
        assertEquals(listOf(Triple(true, 0.7f, false)), f.host.alerts)
        assertNull(f.host.runningExerciseId, "the foreground notification goes away")
    }

    @Test
    fun nothingSoundsOrVibratesWhenBothAreOff() = timerTest { f ->
        f.rest.start(BENCH, 2, StartedBy.AUTOMATIC)
        advanceTimeBy(3.seconds)

        assertEquals(RestTimerState.Idle, f.rest.state.value)
        assertTrue(f.host.alerts.isEmpty())
        assertEquals(1, f.host.stops)
    }

    @Test
    fun vibrationAloneStillAlerts() = timerTest { f ->
        f.preferences.set(PrefKeys.REST_TIMER_VIBRATE, true)
        f.rest.start(BENCH, 1, StartedBy.AUTOMATIC)
        advanceTimeBy(2.seconds)

        assertEquals(listOf(Triple(false, 0.5f, true)), f.host.alerts)
    }

    @Test
    fun aSecondStartWhileOneRunsIsIgnored() = timerTest { f ->
        f.rest.start(BENCH, 60, StartedBy.AUTOMATIC)

        assertEquals(RestTimerStart.ALREADY_RUNNING, f.rest.start(SQUAT, 30, StartedBy.USER))

        runCurrent()
        assertEquals(RestTimerState.Running(BENCH, 60, 60), f.rest.state.value)
        assertEquals(180L, f.preferences.get(PrefKeys.REST_TIMER_SECONDS), "an ignored start saves nothing")
        f.rest.cancel()
    }

    @Test
    fun durationsOutsideOneToThreeThousandSixHundredSecondsAreRefused() = timerTest { f ->
        assertEquals(RestTimerStart.OUT_OF_RANGE, f.rest.start(BENCH, 0, StartedBy.USER))
        assertEquals(RestTimerStart.OUT_OF_RANGE, f.rest.start(BENCH, 3601, StartedBy.USER))
        assertEquals(RestTimerState.Idle, f.rest.state.value)

        assertEquals(RestTimerStart.STARTED, f.rest.start(BENCH, 3600, StartedBy.USER))
        f.rest.cancel()
    }

    @Test
    fun minusAndPlusStepByTenWithinTheRange() {
        assertEquals(190, RestTimer.step(180, +1))
        assertEquals(170, RestTimer.step(180, -1))
        assertEquals(1, RestTimer.step(5, -1))
        assertEquals(3600, RestTimer.step(3595, +1))
    }

    @Test
    fun aDurationTheUserEntersBecomesTheGlobalDefaultWhenTheExerciseHasNone() = timerTest { f ->
        f.rest.start(BENCH, 95, StartedBy.USER)
        f.rest.cancel()

        assertEquals(95L, f.preferences.get(PrefKeys.REST_TIMER_SECONDS), "US7 scenario 2")
        assertEquals(95, f.rest.defaultSeconds(SQUAT), "every exercise without its own default follows it")
    }

    @Test
    fun anExercisesOwnDefaultAndAutomaticStartsLeaveTheGlobalDefaultAlone() = timerTest { f ->
        f.exercises.updateDefaultRestTime(SQUAT, 240)

        f.rest.start(SQUAT, 120, StartedBy.USER)
        f.rest.cancel()
        f.rest.start(BENCH, 75, StartedBy.AUTOMATIC)
        f.rest.cancel()

        assertEquals(180L, f.preferences.get(PrefKeys.REST_TIMER_SECONDS))
    }

    @Test
    fun cancelStopsAtOnceWithoutASound() = timerTest { f ->
        f.preferences.set(PrefKeys.REST_TIMER_SOUND, true)
        f.preferences.set(PrefKeys.REST_TIMER_VIBRATE, true)
        f.rest.start(BENCH, 30, StartedBy.AUTOMATIC)
        advanceTimeBy(5.seconds)

        f.rest.cancel()
        advanceTimeBy(60.seconds)

        assertEquals(RestTimerState.Idle, f.rest.state.value)
        assertTrue(f.host.alerts.isEmpty(), "cancel makes no sound")
        assertEquals(1, f.host.stops)
    }

    @Test
    fun pauseIsAStopAndAFreshStartFromTheSecondsShown() = timerTest { f ->
        f.rest.start(BENCH, 60, StartedBy.AUTOMATIC)
        advanceTimeBy(20.seconds + 1.milliseconds)
        val shown = (f.rest.state.value as RestTimerState.Running).remainingSeconds

        f.rest.cancel()
        assertEquals(RestTimerStart.STARTED, f.rest.start(BENCH, shown, StartedBy.AUTOMATIC))
        runCurrent()

        assertEquals(RestTimerState.Running(BENCH, 40, 40), f.rest.state.value)
        f.rest.cancel()
    }
}
