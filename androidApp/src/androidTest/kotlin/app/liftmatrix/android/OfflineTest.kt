package app.liftmatrix.android

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.RoutineSetDraft
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.domain.timers.RestTimerState
import app.liftmatrix.core.domain.timers.WorkoutTimer
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * SC-006 for release 1: logging, history, routines and timers all work with the device in airplane mode. Analysis,
 * the body tracker and the calculators arrive in later updates (US8–US10) and add their own checks then.
 *
 * Release 1 asks for no network permission at all; this checks the features themselves with the network really off,
 * so a later change that reaches for the network on these paths fails here.
 */
@RunWith(AndroidJUnit4::class)
class OfflineTest {
    @get:Rule(order = 0)
    val airplaneMode = AirplaneModeRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val restTimer: RestTimer = koin.get()
    private val workoutTimer: WorkoutTimer = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private val lastWeek: LocalDate = today.minus(DatePeriod(days = 7))

    @Before
    fun setUp() = FreshInstall.reset()

    @After
    fun stopTimers() {
        restTimer.cancel()
        runBlocking { workoutTimer.cancel() }
    }

    @Test
    fun loggingASetWorksOffline() {
        launch()
        openFromPicker(BENCH_NAME)

        saveSet(weight = "100", reps = "5")

        rule.waitUntil(TIMEOUT) { log.daySets(today).isNotEmpty() }
        assertEquals(SetValues(100.0, 5), log.daySets(today).single().values)
        waitFor(hasContentDescription(str(R.string.set_row_number, 1), substring = true))
    }

    @Test
    fun historyShowsOffline() {
        log.insert(BENCH, lastWeek, SetValues(80.0, 5))
        log.insert(BENCH, lastWeek, SetValues(85.0, 3))
        launch()

        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        val date = formatLongDate(lastWeek, includeYear = true, context.resources.configuration.locales[0])
        waitFor(hasContentDescription(date, substring = true) and hasContentDescription(CHEST_NAME, substring = true))

        rule.onNode(hasText(str(R.string.nav_today)) and navigationItem()).performClick()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithText(str(R.string.training_tab_history)).performClick()
        val shown = formatLongDate(lastWeek, lastWeek.year != today.year, context.resources.configuration.locales[0])
        waitFor(hasContentDescription(str(R.string.history_day_description, shown, plural(R.plurals.sets_count, 2))))
    }

    @Test
    fun routinesApplyOffline() {
        val routines = koin.get<RoutineRepository>()
        val routine = (routines.create("Strength", null) as NameSaveResult.Saved).id
        val day = (routines.addDay(routine, "Day 1") as NameSaveResult.Saved).id
        val entry = routines.addExercises(day, listOf(BENCH)).single()
        routines.saveSets(
            entry,
            PopulateSetsType.PREDEFINED_SETS,
            listOf(RoutineSetDraft(values = SetValues(100.0, 5)), RoutineSetDraft(values = SetValues(110.0, 3))),
        )
        launch()
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_routines)).performClick()
        waitFor(hasText("Strength"))
        rule.onNodeWithText("Strength").performClick()

        rule.onNodeWithContentDescription(str(R.string.routine_log_all_of, "Day 1")).performClick()
        waitFor(hasText(str(R.string.routine_log_title, "Day 1")))
        rule.onNode(hasText(str(R.string.routine_log)) and hasAnyAncestor(isDialog())).performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(today).size == 2 }
        assertEquals(listOf(SetValues(100.0, 5), SetValues(110.0, 3)), log.daySets(today).map { it.values })
        assertTrue(log.daySets(today).all { it.isPending })
    }

    @Test
    fun timersRunOffline() {
        runBlocking { preferences.set(PrefKeys.WORKOUT_TIME_AUTO_START_ENABLED, true) }
        launch()
        openFromPicker(BENCH_NAME)

        saveSet(weight = "100", reps = "5") // The day's first set starts the workout timer.
        rule.waitUntil(TIMEOUT) { runBlocking { workoutTimer.running.first() } != null }

        // The dialog's time is stepped, not typed: it opens on the global default, set to 60 s (1:00) here.
        runBlocking { preferences.set(PrefKeys.REST_TIMER_SECONDS, 60L) }
        rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
        val oneMinute = context.resources.getQuantityString(R.plurals.duration_minutes_spoken, 1, 1)
        val play = str(R.string.rest_timer_play, oneMinute)
        waitFor(hasContentDescription(play) and hasAnyAncestor(isDialog()))
        rule.onNode(hasContentDescription(play) and hasAnyAncestor(isDialog())).performClick()
        rule.waitUntil(TIMEOUT) { restTimer.state.value is RestTimerState.Running }
        assertEquals(60, (restTimer.state.value as RestTimerState.Running).totalSeconds)
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    private fun openFromPicker(name: String) {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        rule.onNode(hasScrollToNodeAction() and verticalList()).performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasText(str(R.string.track_save)))
    }

    private fun saveSet(weight: String, reps: String) {
        rule.onNodeWithContentDescription("${str(R.string.field_weight)} (kg)").performTextReplacement(weight)
        rule.onNodeWithContentDescription(str(R.string.field_reps)).performTextReplacement(reps)
        // With the keyboard open the screen ends at its top, so Save may need a scroll first, as by hand (T294).
        rule.onNodeWithText(str(R.string.track_save)).performScrollTo().performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun verticalList(): SemanticsMatcher = SemanticsMatcher("vertical list") { node ->
        val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
        info != null && info.columnCount == 1 && info.rowCount > 1
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    /**
     * Turns airplane mode on for the test and off afterwards, through the shell (`cmd connectivity`, Android 10 and
     * later), and waits until the device has no default network. The app has no network permission to ask with, so
     * the network is read from `dumpsys connectivity`.
     */
    class AirplaneModeRule : ExternalResource() {
        private val instrumentation = InstrumentationRegistry.getInstrumentation()

        override fun before() {
            shell("cmd connectivity airplane-mode enable")
            try {
                val deadline = SystemClock.uptimeMillis() + NETWORK_TIMEOUT
                while (!offline() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(POLL_MS)
                assertTrue("the device still has a network in airplane mode", offline())
            } catch (failure: Throwable) {
                after() // JUnit skips after() when before() fails: never leave the emulator offline.
                throw failure
            }
        }

        override fun after() {
            shell("cmd connectivity airplane-mode disable")
        }

        private fun offline(): Boolean = shell("dumpsys connectivity").lineSequence()
            .any { it.trim() == "Active default network: none" }

        private fun shell(command: String): String {
            val output = instrumentation.uiAutomation.executeShellCommand(command)
            return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().decodeToString() }
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val NETWORK_TIMEOUT = 10_000L
        const val POLL_MS = 100L
        const val BENCH = 37L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val CHEST_NAME = "Chest"
    }
}
