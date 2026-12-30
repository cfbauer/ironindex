package app.liftmatrix.android.design

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.android.ui.theme.LiftMatrixTheme
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.RoutineSetDraft
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.data.WorkoutTimes
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.domain.timers.RestTimerState
import app.liftmatrix.core.domain.timers.StartedBy
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import java.io.File

/**
 * Captures the phone screenshots for the Google Play listing (T311, T317), with six weeks of made-up training in
 * pounds. Each is the plain app screen, saved as `store/phone-<number>-<name>.png` in the listing's order. It fails if
 * a picture isn't the size the listing needs, and runs only with the runner argument `storeScreenshots=true`, so CI's
 * full run skips it. How to run it: docs/guides/running-tests.md.
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val restTimer: RestTimer = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private var darkTheme by mutableStateOf(true)

    @Before
    fun setUp() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("storeScreenshots") == "true")
        restTimer.cancel()
        FreshInstall.reset()
        runBlocking { koin.get<PreferenceStore>().set(PrefKeys.UNIT_SYSTEM, UnitSystem.IMPERIAL.name) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Without it, the rest timer dialog shows its "Notifications are off" banner.
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
    }

    @After
    fun tearDown() = restTimer.cancel()

    @Test
    fun capture() {
        seedTraining()
        seedRoutines()
        rule.setContent {
            key(darkTheme) { LiftMatrixTheme(darkTheme = darkTheme) { AppNavHost() } }
        }
        waitFor(hasText(str(R.string.home_summary_total_weight)))
        capture("phone-3-day")

        rule.onNodeWithText(BENCH_NAME, useUnmergedTree = true).performClick()
        waitFor(hasText(str(R.string.track_save)) or hasText(str(R.string.track_update)))
        capture("phone-1-log")

        runBlocking { restTimer.start(BENCH, REST_SECONDS, StartedBy.USER) }
        waitForRest(REST_SHOWN + 1)
        rule.onNode(hasContentDescription(runningPillPrefix(), substring = true)).performClick()
        // Between two ticks: the dialog and the pill behind it are separate windows, so on a tick one can show the new
        // time a frame before the other.
        waitForRest(REST_SHOWN)
        capture("phone-2-rest", settle = HALF_SECOND_MS)
        Espresso.pressBack()
        restTimer.cancel()

        rule.onNodeWithText(str(R.string.training_tab_history)).performClick()
        val todayLong = formatLongDate(today, includeYear = false, locale())
        rule.onNode(hasContentDescription("$todayLong, ", substring = true) and hasClickAction()).performClick()
        capture("phone-4-stats")
        rule.onNodeWithText(str(R.string.action_close)).performClick()
        Espresso.pressBack()

        darkTheme = false
        waitFor(hasText(str(R.string.home_summary_total_weight)))
        openRoutine()
        capture("phone-5-routine")
        Espresso.pressBack()
        Espresso.pressBack()

        openTab(R.string.nav_calendar)
        waitFor(hasContentDescription(str(R.string.calendar_filter)))
        val day = dayCell(daysAgo(LEGS_DAY))
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(day)
        rule.onNode(day).performClick()
        waitFor(hasText(str(R.string.calendar_workout_details)))
        capture("phone-6-calendar")
    }

    /**
     * Push, pull and legs once a week for six weeks, and a run every other week. Today is a push day, with one personal
     * record on the bench press; the last legs day has a time and a comment.
     */
    private fun seedTraining() {
        BENCH_TOP_SETS.forEachIndexed { week, top ->
            val ids = lift(BENCH, week * WEEK, 135 to 8, 185 to 5, minOf(205, top - 10) to 5, top to 3)
            if (week == 0) comments.saveSetComment(ids.last(), "Moved fast")
            lift(INCLINE_DUMBBELL, week * WEEK, 70 to 10, 70 to 10, 70 to 9)
            lift(LATERAL_RAISE, week * WEEK, 20 to 15, 20 to 15, 20 to 12)
            lift(PUSHDOWN, week * WEEK, 50 to 12, 50 to 12, 50 to 12)

            val pull = PULL_DAY + week * WEEK
            lift(DEADLIFT, pull, 225 to 5, 315 to 5, 375 - week * 10 to 3)
            lift(ROW, pull, 155 to 8, 155 to 8, 155 to 8)
            lift(PULLDOWN, pull, 140 to 10, 140 to 10)
            lift(CURL, pull, 75 to 10, 75 to 10)

            val legs = LEGS_DAY + week * WEEK
            lift(SQUAT, legs, 135 to 8, 225 to 5, 275 to 5, 305 - week * 5 to 3)
            lift(ROMANIAN_DEADLIFT, legs, 205 to 8, 205 to 8)
            lift(LEG_EXTENSION, legs, 120 to 12, 120 to 12)
            lift(CALF_RAISE, legs, 180 to 12, 180 to 12)

            if (week % 2 == 0) {
                val run = SetValues(distance = 3.1, distanceUnit = DistanceUnit.MILES, durationSeconds = 1590)
                log.insert(OUTDOOR_RUNNING, daysAgo(RUN_DAY + week * WEEK), run)
            }
        }
        val legs = daysAgo(LEGS_DAY)
        comments.saveWorkoutComment(legs, "Good depth. Add 5 lbs next week.")
        koin.get<WorkoutTimeRepository>().save(
            legs,
            WorkoutTimes(
                LocalDateTime(legs.year, legs.month, legs.day, 17, 32),
                LocalDateTime(legs.year, legs.month, legs.day, 18, 41),
            ),
        )
        koin.get<Recompute>().all()
    }

    private fun seedRoutines() {
        val routines = koin.get<RoutineRepository>()
        fun saved(result: NameSaveResult) = (result as NameSaveResult.Saved).id
        fun planned(entry: Long, vararg sets: Pair<Int, Int>) = routines.saveSets(
            entry,
            PopulateSetsType.PREDEFINED_SETS,
            sets.map { (weight, reps) -> RoutineSetDraft(values = pounds(weight, reps)) },
        )
        val routine = saved(routines.create(ROUTINE, null))
        val push = routines.addExercises(
            saved(routines.addDay(routine, "Push")),
            listOf(BENCH, INCLINE_DUMBBELL, LATERAL_RAISE, PUSHDOWN),
        )
        planned(push[0], 135 to 8, 185 to 5, 205 to 5, 225 to 3)
        planned(push[1], 70 to 10, 70 to 10, 70 to 10)
        planned(push[2], 20 to 15, 20 to 15, 20 to 15)
        routines.saveSets(push[3], PopulateSetsType.COPY_PREVIOUS_WORKOUT, emptyList())
        val pull = routines.addExercises(
            saved(routines.addDay(routine, "Pull")),
            listOf(DEADLIFT, ROW, PULLDOWN, CURL),
        )
        planned(pull[0], 225 to 5, 315 to 5, 375 to 3)
        planned(pull[1], 155 to 8, 155 to 8, 155 to 8)
        routines.saveSets(pull[2], PopulateSetsType.COPY_PREVIOUS_WORKOUT, emptyList())
        val legs = routines.addExercises(
            saved(routines.addDay(routine, "Legs")),
            listOf(SQUAT, ROMANIAN_DEADLIFT, LEG_EXTENSION, CALF_RAISE),
        )
        planned(legs[0], 135 to 8, 225 to 5, 275 to 5, 305 to 3)
    }

    private fun lift(exercise: Long, daysAgo: Int, vararg sets: Pair<Int, Int>): List<Long> =
        sets.map { (weight, reps) -> log.insert(exercise, daysAgo(daysAgo), pounds(weight, reps)) }

    private fun pounds(weight: Int, reps: Int) = SetValues(Units.lbsToKg(weight.toDouble()), reps)

    private fun daysAgo(days: Int): LocalDate = today.minus(DatePeriod(days = days))

    private fun openRoutine() {
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_routines)).performClick()
        waitFor(hasText(ROUTINE))
        rule.onNodeWithText(ROUTINE).performClick()
        waitFor(hasContentDescription(str(R.string.routine_edit_action)))
    }

    private fun openTab(@StringRes name: Int) {
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        waitFor(hasText(str(name)) and tab)
        rule.onNode(hasText(str(name)) and tab).performClick()
    }

    /** A month grid day, by the start of its spoken label. */
    private fun dayCell(date: LocalDate): SemanticsMatcher {
        val prefix = formatLongDate(date, includeYear = true, locale())
        return SemanticsMatcher("day $date") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true &&
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button
        }
    }

    private fun runningPillPrefix(): String =
        context.resources.getQuantityText(R.plurals.rest_timer_running_description, 2).toString().substringBefore("%")

    /**
     * Saves the screen below the status bar, once animations are over: Google Play asks for no stray status bar icons,
     * and an emulator always has some. It also refuses transparency, so the picture is saved without its alpha channel.
     */
    private fun capture(name: String, settle: Long = SETTLE_MS) {
        rule.waitForIdle()
        Thread.sleep(settle)
        rule.waitForIdle()
        val folder = File(
            InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?: context.getExternalFilesDir(null)!!.path,
            "store",
        ).apply { mkdirs() }
        val screen = instrumentation.uiAutomation.takeScreenshot()
        val top = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!
            .getInsets(WindowInsetsCompat.Type.statusBars()).top
        val app = Bitmap.createBitmap(screen, 0, top, screen.width, screen.height - top)
        check(app.width == WIDTH && app.height == HEIGHT) {
            "$name is ${app.width}x${app.height}: start the emulator with `-skin ${WIDTH}x${HEIGHT + top}`"
        }
        app.setHasAlpha(false)
        File(folder, "$name.png").outputStream().use { app.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitForRest(seconds: Int) = rule.waitUntil(REST_TIMEOUT) {
        (restTimer.state.value as? RestTimerState.Running)?.let { it.remainingSeconds <= seconds } == true
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun locale() = context.resources.configuration.locales[0]

    private fun str(@StringRes id: Int): String = context.getString(id)

    private companion object {
        /** The size Google Play asks for before it promotes an app. */
        const val WIDTH = 1080
        const val HEIGHT = 1920

        const val TIMEOUT = 5_000L
        const val REST_TIMEOUT = 15_000L
        const val SETTLE_MS = 800L
        const val HALF_SECOND_MS = 500L
        const val REST_SECONDS = 90
        const val REST_SHOWN = 83
        const val WEEK = 7
        const val PULL_DAY = 5
        const val LEGS_DAY = 3
        const val RUN_DAY = 2
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val ROUTINE = "Push Pull Legs"

        /** The bench press's heaviest set each week, newest first. */
        val BENCH_TOP_SETS = listOf(225, 220, 215, 210, 205, 200)

        // Seeded exercise ids (docs/seed-data.md).
        const val LATERAL_RAISE = 3L
        const val PUSHDOWN = 21L
        const val CURL = 27L
        const val BENCH = 37L
        const val INCLINE_DUMBBELL = 41L
        const val DEADLIFT = 48L
        const val ROW = 55L
        const val PULLDOWN = 57L
        const val SQUAT = 65L
        const val LEG_EXTENSION = 69L
        const val ROMANIAN_DEADLIFT = 73L
        const val CALF_RAISE = 81L
        const val OUTDOOR_RUNNING = 100L
    }
}
