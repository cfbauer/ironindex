package app.ironindex.android.timers

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.ironindex.android.R
import app.ironindex.android.a11y.setAccessibleContent
import app.ironindex.android.service.AndroidTimerHost
import app.ironindex.android.service.TimerNotifications
import app.ironindex.android.testing.FreshInstall
import app.ironindex.android.ui.AppNavHost
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.format.clockText
import app.ironindex.core.data.TrainingLogRepository
import app.ironindex.core.data.WorkoutTimeRepository
import app.ironindex.core.domain.timers.RestTimer
import app.ironindex.core.domain.timers.RestTimerStart
import app.ironindex.core.domain.timers.RestTimerState
import app.ironindex.core.domain.timers.StartedBy
import app.ironindex.core.domain.timers.WorkoutTimer
import app.ironindex.core.model.SetValues
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * User Story 7 acceptance scenarios 1–3 through the real app (Detail §4.5, §4.6), with the rest timer's foreground
 * service and notifications as they run on the device, plus the rest counting down and alerting with the app in the
 * background. Notifications are allowed first, so starting a timer never raises the permission prompt. Each test
 * resets the debug app's data to a fresh install and leaves no timer running.
 */
@RunWith(AndroidJUnit4::class)
class TimersTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val log: TrainingLogRepository = koin.get()
    private val times: WorkoutTimeRepository = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val restTimer: RestTimer = koin.get()
    private val workoutTimer: WorkoutTimer = koin.get()
    private val host: AndroidTimerHost = koin.get()
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val today: LocalDate = koin.get<CurrentDay>().today()

    @Before
    fun reset() {
        stopTimers()
        FreshInstall.reset()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
    }

    @After
    fun stopTimers() {
        restTimer.cancel()
        runBlocking { workoutTimer.cancel() }
        instrumentation.waitForIdleSync()
    }

    /** Scenario 1: while a rest runs, another start (here, the automatic one after a save) is ignored. */
    @Test
    fun aSecondStartWhileARestRunsIsIgnored() {
        launch()
        openFromPicker(BENCH_NAME)
        startRestFromDialog(seconds = 120)
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        runBlocking {
            preferences.set(PrefKeys.REST_TIMER_AUTO_START, true)
            // The workout timer's rule runs after the rest timer's, so once it has started the rest start was tried.
            preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true)
        }

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { runBlocking { workoutTimer.running.first() } != null }
        val running = restTimer.state.value as RestTimerState.Running
        assertEquals(BENCH, running.exerciseId)
        assertEquals(120, running.totalSeconds)
        assertEquals(RestTimerStart.ALREADY_RUNNING, runBlocking { restTimer.start(SQUAT, 30, StartedBy.USER) })
        assertEquals(120, (restTimer.state.value as RestTimerState.Running).totalSeconds)
        rule.onNode(hasContentDescription(runningPillPrefix(), substring = true)).assertExists()
    }

    /** Scenario 2: a duration started from the dialog on an exercise with no default becomes the global default. */
    @Test
    fun aDurationStartedFromTheDialogBecomesTheGlobalDefault() {
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
        waitFor(hasContentDescription(str(R.string.rest_timer_seconds_label)) and hasText("180"))

        rule.onNodeWithContentDescription(str(R.string.rest_timer_seconds_label)).performTextReplacement("75")
        clickInDialog(str(R.string.rest_timer_start))

        // The start saves the duration before it sets Running: wait for both, or the cancel can come between them, do
        // nothing, and leave a 75 s rest running into the next test.
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        assertEquals(75L, runBlocking { preferences.get(PrefKeys.REST_TIMER_SECONDS) })
        restTimer.cancel()
        rule.waitUntil(TIMEOUT) { rule.onAllNodesWithContentDescription(str(R.string.rest_timer_open)).isPresent() }
        rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
        waitFor(hasContentDescription(str(R.string.rest_timer_seconds_label)) and hasText("75"))
    }

    /** Scenario 3: with workout-timer auto-start on and no time for today, saving the day's first set starts it. */
    @Test
    fun savingTheDaysFirstSetStartsTheWorkoutTimer() {
        runBlocking { preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true) }
        launch()
        openFromPicker(BENCH_NAME)

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { runBlocking { workoutTimer.running.first() } != null }
        val started = runBlocking { workoutTimer.running.first() }!!
        assertEquals(today.toString(), started.workoutDate)
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.WORKOUT_NOTIFICATION_ID) != null }

        // The second set isn't the day's first, so the running timer keeps its start.
        saveSet(weight = "100", reps = "4")
        rule.waitUntil(TIMEOUT) { log.daySets(today).size == 2 }
        rule.waitForIdle()
        assertEquals(started, runBlocking { workoutTimer.running.first() })
        assertNull(times.forDate(today))
    }

    /** Independent test, second half: with auto-stop on, ticking the day's last set complete saves the duration. */
    @Test
    fun tickingTheLastSetCompleteStopsTheWorkoutTimerAndSavesTheTime() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(BENCH, today, SetValues(100.0, 4))
        runBlocking {
            preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
            preferences.set(PrefKeys.WORKOUT_TIME_AUTO_STOP_ENABLED, true)
            workoutTimer.start(today)
        }
        launch()
        rule.onNodeWithText(BENCH_NAME).performClick() // Today's workout, on Home.
        waitFor(hasContentDescription(str(R.string.set_complete)))

        rule.onAllNodesWithContentDescription(str(R.string.set_complete))[0].performClick()
        rule.waitUntil(TIMEOUT) { log.daySets(today).count { it.isComplete } == 1 }
        rule.waitForIdle()
        assertNotNull(runBlocking { workoutTimer.running.first() })

        rule.onAllNodesWithContentDescription(str(R.string.set_complete))[1].performClick()
        rule.waitUntil(TIMEOUT) { times.forDate(today) != null }
        assertNull(runBlocking { workoutTimer.running.first() })
        val saved = times.forDate(today)!!
        assertEquals(today, saved.start?.date)
        assertNotNull(saved.end)
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.WORKOUT_NOTIFICATION_ID) == null }
    }

    /** Settings › Rest Timer › Auto Start: once on, a save starts a rest with the default duration. */
    @Test
    fun autoStartFromSettingsStartsARestAfterASave() {
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.settings_rest_auto_start)).performScrollTo().performClick()
        rule.waitUntil(TIMEOUT) { runBlocking { preferences.get(PrefKeys.REST_TIMER_AUTO_START) } }
        rule.onNode(hasText(str(R.string.nav_today)) and navigationItem()).performClick()
        openFromPicker(BENCH_NAME)

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        val running = restTimer.state.value as RestTimerState.Running
        assertEquals(BENCH, running.exerciseId)
        assertEquals(PrefKeys.REST_TIMER_SECONDS.default.toInt(), running.totalSeconds)
    }

    /**
     * The independent test's first half: a rest started from the dialog keeps counting in its foreground notification
     * with the app in the background, shows "Rest over" at zero while the alert runs, then the notification and the
     * service go.
     */
    @Test
    fun aRestCountsDownInTheBackgroundAndAlertsAtZero() {
        runBlocking { preferences.set(PrefKeys.REST_TIMER_VIBRATE, true) }
        launch()
        openFromPicker(BENCH_NAME)
        startRestFromDialog(seconds = 3)
        rule.waitUntil(TIMEOUT) { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) != null }
        val first = activeNotification(TimerNotifications.REST_NOTIFICATION_ID)!!
        assertTrue(first.flags and Notification.FLAG_FOREGROUND_SERVICE != 0)

        instrumentation.runOnMainSync { rule.activity.moveTaskToBack(true) }
        val seen = linkedSetOf<String>()
        val deadline = System.currentTimeMillis() + BACKGROUND_TIMEOUT
        while (System.currentTimeMillis() < deadline && (host.active.value || seen.isEmpty())) {
            activeNotification(TimerNotifications.REST_NOTIFICATION_ID)
                ?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?.let(seen::add)
            Thread.sleep(POLL_MILLIS)
        }

        var state = Lifecycle.State.RESUMED
        instrumentation.runOnMainSync { state = rule.activity.lifecycle.currentState }
        assertTrue("the activity stayed in the background, $state", !state.isAtLeast(Lifecycle.State.STARTED))
        assertTrue("counted down in the background: $seen", seen.any { it == leftText(1) || it == leftText(2) })
        assertTrue("alerted at zero: $seen", str(R.string.rest_timer_notification_over) in seen)
        assertEquals(RestTimerState.Idle, restTimer.state.value)
        assertTrue(!host.active.value)
        waitUntil { activeNotification(TimerNotifications.REST_NOTIFICATION_ID) == null }
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    private fun openFromPicker(name: String) {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        rule.onNode(hasScrollToNodeAction() and verticalList()).performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasText(saveLabel()))
    }

    private fun startRestFromDialog(seconds: Int) {
        assertEquals("no rest left running", RestTimerState.Idle, restTimer.state.value)
        rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
        waitFor(hasContentDescription(str(R.string.rest_timer_seconds_label)))
        rule.onNodeWithContentDescription(str(R.string.rest_timer_seconds_label))
            .performTextReplacement(seconds.toString())
        clickInDialog(str(R.string.rest_timer_start))
    }

    private fun saveSet(weight: String, reps: String) {
        rule.onNodeWithContentDescription("${str(R.string.field_weight)} (kg)").performTextReplacement(weight)
        rule.onNodeWithContentDescription(str(R.string.field_reps)).performTextReplacement(reps)
        rule.onNodeWithText(saveLabel()).performClick()
    }

    private fun clickInDialog(label: String) {
        rule.onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()
    }

    private fun activeNotification(id: Int): Notification? =
        notifications.activeNotifications.firstOrNull { it.id == id }?.notification

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Polls without the compose rule, which waits for an idle UI that a backgrounded activity never reports. */
    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.isPresent() =
        fetchSemanticsNodes().isNotEmpty()

    private fun verticalList(): SemanticsMatcher = SemanticsMatcher("vertical list") { node ->
        val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
        info != null && info.columnCount == 1 && info.rowCount > 1
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** "Rest timer, " — the running pill's spoken label, whatever the seconds left. */
    private fun runningPillPrefix(): String =
        context.resources.getQuantityString(R.plurals.rest_timer_running_description, 2, 2).substringBefore("2")

    private fun leftText(seconds: Long): String = str(R.string.rest_timer_notification_left, clockText(seconds))

    private fun saveLabel() = str(R.string.track_save).uppercase()

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private companion object {
        const val BENCH = 37L
        const val SQUAT = 65L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val TIMEOUT = 5_000L
        const val BACKGROUND_TIMEOUT = 15_000L
        const val POLL_MILLIS = 100L
    }
}
