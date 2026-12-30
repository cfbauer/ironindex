package app.liftmatrix.android.home

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * Home's day arrows with the system's animations off and on (T302). Compose tests don't follow the system's animator
 * duration scale, so the rule's [MotionDurationScale] stands in for it: 0 is *Accessibility › Remove animations*.
 *
 * With animations off, an animated page scroll moved the whole page in one step, and the pager kept reusing that step
 * to prefetch one more page on later layout passes: one tap went on composing day after day to the end of the pager,
 * each listening to the database, until Android 10's 48 MB heap ran out. Pages that are composed but not placed are
 * still in the semantics tree, so counting a text every empty day shows counts the composed days.
 *
 * Workout detail's arrows had the same fault on a phone, but this harness doesn't reproduce it there, so they are
 * checked by hand (T302's notes).
 */
@RunWith(AndroidJUnit4::class)
class DayArrowsTest {
    private val durationScale = TestDurationScale()

    @get:Rule
    val rule = createAndroidComposeRule(ComponentActivity::class.java, effectContext = durationScale)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val currentDay: CurrentDay = GlobalContext.get().get()
    private val today: LocalDate = currentDay.today()

    @Before
    fun reset() = FreshInstall.reset()

    @Test
    fun arrowsComposeOnlyNearbyDaysWithAnimationsOff() {
        durationScale.factor = 0f
        launch()

        repeat(TAPS) { step(R.string.home_next_day, today.plus(DatePeriod(days = it + 1))) }
        repeat(TAPS) { step(R.string.home_previous_day, today.plus(DatePeriod(days = TAPS - it - 1))) }
        letFramesRun()

        val composed = rule.onAllNodesWithText(str(R.string.home_nothing_logged), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        assertTrue("empty days composed after ${TAPS * 2} taps: $composed", composed in 1..MOST_COMPOSED)
    }

    @Test
    fun arrowsStillSlideWithAnimationsOn() {
        durationScale.factor = 1f
        launch()
        val restingLeft = placedLefts().single()
        rule.mainClock.autoAdvance = false

        rule.onNodeWithContentDescription(str(R.string.home_next_day)).performClick()
        rule.mainClock.advanceTimeBy(MID_SLIDE_MS)
        // Partway through the slide a day's text is on screen away from where it rests. A jump leaves none moved.
        val lefts = placedLefts()
        assertTrue("a day partway through the slide (resting at $restingLeft): $lefts", lefts.any { it != restingLeft })

        rule.mainClock.autoAdvance = true
        rule.waitUntil(TIMEOUT) { currentDay.date.value == today.plus(DatePeriod(days = 1)) }
        rule.waitUntil(TIMEOUT) { placedLefts() == listOf(restingLeft) }
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    /** Taps the arrow and waits until Home shows [to] and the app is idle. */
    private fun step(@StringRes arrow: Int, to: LocalDate) {
        rule.onNodeWithContentDescription(str(arrow)).performClick()
        rule.waitUntil(TIMEOUT) { currentDay.date.value == to }
        rule.waitForIdle()
    }

    /**
     * Runs about a second of frames in real time. The test clock moves only while the test waits, and each day's data
     * arrives in real time, so without this a runaway prefetch gets only a few frames to show itself.
     */
    private fun letFramesRun() {
        repeat(FRAMES_TO_RUN) {
            Thread.sleep(FRAME_MS)
            rule.mainClock.advanceTimeByFrame()
        }
        rule.waitForIdle()
    }

    /** The left edges of the placed "Nothing logged" texts that are at least partly on screen. */
    private fun placedLefts(): List<Float> {
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        return rule.onAllNodesWithText(str(R.string.home_nothing_logged), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.overlaps(screen) }
            .map { it.boundsInRoot.left }
    }

    private fun str(@StringRes id: Int): String = context.getString(id)

    /** The duration scale the app's animations read, set per test. */
    private class TestDurationScale : MotionDurationScale {
        var factor = 1f
        override val scaleFactor: Float get() = factor
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val TAPS = 3
        /** The day on screen and at most one prefetched on each side. */
        const val MOST_COMPOSED = 3
        /** Into the slide, well before it settles. */
        const val MID_SLIDE_MS = 50L
        const val FRAMES_TO_RUN = 60
        const val FRAME_MS = 16L
    }
}
