package app.ironindex.android.design

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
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
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.ironindex.android.R
import app.ironindex.android.testing.FreshInstall
import app.ironindex.android.ui.AppNavHost
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.theme.IronIndexTheme
import app.ironindex.core.data.CommentRepository
import app.ironindex.core.data.TrainingLogRepository
import app.ironindex.core.domain.records.Recompute
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.SetValues
import app.ironindex.core.domain.timers.RestTimer
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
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
 * Captures the app in the states the design comps show (docs/design/IronIndex-png/, the "IronIndex screens" canvas
 * page), with the comps' own data, for a side-by-side design review (Phase 15c). It asserts nothing: each state is
 * saved as `design-review/<board>-<state>.png` in `connected_android_test_additional_output/`. It runs only with the
 * runner argument `designReview=true`, so CI's full run skips it.
 */
@RunWith(AndroidJUnit4::class)
class DesignReviewCapture {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val restTimer: RestTimer = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()

    @Before
    fun setUp() {
        // A review tool, not a test: CI's full run skips it unless the runner argument asks for it.
        assumeTrue(InstrumentationRegistry.getArguments().getString("designReview") == "true")
        restTimer.cancel()
        FreshInstall.reset()
    }

    @After
    fun tearDown() {
        restTimer.cancel()
    }

    /** The comps' day: Barbell Squat (8 sets), Barbell Flat Bench Press (4 sets, set 3 a PR), Cable Rope Pushdown. */
    private fun seedLoggingDay(withTreadmill: Boolean = false) {
        log.insert(BENCH, today.minus(DatePeriod(days = 7)), SetValues(95.0, 3))
        repeat(8) { log.insert(SQUAT, today, SetValues(120.0, 5)) }
        log.insert(BENCH, today, SetValues(80.0, 3))
        val second = log.insert(BENCH, today, SetValues(90.0, 3))
        log.insert(BENCH, today, SetValues(100.0, 2))
        log.insert(BENCH, today, SetValues(100.0, 2))
        repeat(3) { log.insert(PUSHDOWN, today, SetValues(30.0, 12)) }
        comments.saveSetComment(second, "Slow on the way down")
        if (withTreadmill) {
            val km = DistanceUnit.KILOMETRES
            log.insert(TREADMILL, today, SetValues(distance = 1.0, distanceUnit = km, durationSeconds = 390))
            log.insert(TREADMILL, today, SetValues(distance = 5.0, distanceUnit = km, durationSeconds = 1650))
        }
        koin.get<Recompute>().all()
    }

    @Test
    fun logging() {
        seedLoggingDay()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            capture("home-$theme-day")
            openFromHome(BENCH_NAME)
            capture("log-$theme-track")

            rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
            settle()
            capture("log-$theme-rest-timer-dialog")
            rule.onNode(hasText(str(R.string.rest_timer_start)) and hasAnyAncestor(isDialog())).performClick()
            settle()
            capture("log-$theme-rest-timer-running")
            restTimer.cancel()

            rule.onNodeWithContentDescription(str(R.string.workout_bar_description, 2, 3)).performClick()
            settle()
            capture("log-$theme-workout-sheet")
            Espresso.pressBack()
            settle()

            rule.onAllNodes(setRow(2))[0].performClick()
            waitFor(hasText(str(R.string.track_update).uppercase()))
            capture("log-$theme-editing-set-2")
        }
    }

    @Test
    fun loggingDistanceAndTime() {
        seedLoggingDay(withTreadmill = true)
        for (dark in listOf(false, true)) {
            launch(dark)
            openFromHome(TREADMILL_NAME)
            settle()
            capture("log-${if (dark) "dark" else "light"}-distance-time")
        }
    }

    /** The "Logging at 200% text" board: the top of the screen, then a page further down. */
    @Test
    fun loggingAtDoubleText() {
        seedLoggingDay()
        fontScale = 2f
        launch(dark = true)
        openFromHome(BENCH_NAME)
        capture("log-dark-200-top")
        rule.onAllNodes(verticalList())[0].performScrollToNode(setRow(2))
        settle()
        capture("log-dark-200-sets")
    }

    private var fontScale = 1f
    private var launched = false
    private var darkTheme by mutableStateOf(false)

    /** Sets the content once; later calls switch the theme and go back to Home by recreating the content. */
    private fun launch(dark: Boolean) {
        darkTheme = dark
        if (!launched) {
            rule.setContent {
                val key = darkTheme
                key(key) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
                        IronIndexTheme(darkTheme = key) { AppNavHost() }
                    }
                }
            }
            launched = true
        }
        rule.waitForIdle()
    }

    private fun openFromHome(name: String) {
        rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasText(str(R.string.track_save).uppercase()) or hasText(str(R.string.track_update).uppercase()))
    }

    /** Saves the whole device screen (status bar, dialogs, sheets and scrims included) as a PNG. */
    private fun capture(name: String) {
        rule.waitForIdle()
        runCatching {
            val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?.let { File(it, "design-review") }
                ?: File(context.getExternalFilesDir(null), "design-review")
            folder.mkdirs()
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { Log.w(TAG, "Couldn't save $name", it) }
    }

    /** Lets animations (sheets, dialogs, the timer pill) finish before a capture. */
    private fun settle() {
        rule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        rule.waitForIdle()
    }

    /** A vertical lazy list; Home's day pager is a horizontal one. */
    private fun verticalList() = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(VerticalScrollAxisRange)

    /** A set row, by the start of its spoken description ("Set 2, …"). */
    private fun setRow(number: Int) =
        hasContentDescription(str(R.string.set_row_number, number) + ",", substring = true)

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private companion object {
        const val TAG = "DesignReviewCapture"
        const val TIMEOUT = 5_000L
        const val SETTLE_MS = 600L
        const val BENCH = 37L
        const val SQUAT = 65L
        const val PUSHDOWN = 21L
        const val TREADMILL = 99L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val TREADMILL_NAME = "Treadmill Running"
    }
}
