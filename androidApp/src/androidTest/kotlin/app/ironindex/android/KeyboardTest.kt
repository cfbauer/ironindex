package app.ironindex.android

import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.ironindex.android.testing.FreshInstall
import app.ironindex.android.ui.components.TIME_FIELD_TAG
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T294: on a full screen, the focused text field and the screen's own actions can be scrolled above the soft keyboard
 * (Detail §4.1). The app runs in [MainActivity], not a bare test activity, so its window is set up as
 * people get it: edge to edge, with the manifest's `adjustResize`.
 *
 * Each test waits for the keyboard to finish opening, then measures against its top edge. The emulator needs a soft
 * keyboard (the ci AVDs set `hw.keyboard=no`). If none shows, the test fails rather than passing unchecked.
 */
@RunWith(AndroidJUnit4::class)
class KeyboardTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var decorView: View

    @Before
    fun launch() {
        FreshInstall.reset()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { decorView = it.window.decorView }
        waitFor(hasText(str(R.string.home_start_new_workout)))
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    /** The bug report: *Notes* on New exercise opened the keyboard over itself, and over Save and Save and new. */
    @Test
    fun newExerciseNotesAndSaveStayAboveTheKeyboard() {
        openPicker()
        // An extended button's label is in the unmerged tree only.
        rule.onNodeWithText(str(R.string.picker_new_exercise), useUnmergedTree = true).performClick()
        waitFor(hasText(str(R.string.exercise_new)))

        val notes = hasSetTextAction() and hasText(str(R.string.exercise_notes))
        rule.onNode(notes).performScrollTo().performClick()
        val top = keyboardTop()
        assertAbove(top, rule.onNode(notes).fetchSemanticsNode(), "Notes")

        val save = hasText(str(R.string.action_save)) and hasClickAction()
        rule.onNode(save).performScrollTo()
        rule.waitForIdle()
        assertAbove(top, rule.onNode(save).fetchSemanticsNode(), "Save")
    }

    /** Detail §7.1: the keyboard never hides the results. "run" matches more exercises than fit above it. */
    @Test
    fun theLastSearchMatchCanBeScrolledAboveTheKeyboard() {
        openPicker()
        val search = hasSetTextAction()
        rule.onNode(search).performClick()
        rule.onNode(search).performTextReplacement("run")
        val top = keyboardTop()

        val list = rule.onNode(resultsList())
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, TO_THE_END) }
        rule.waitForIdle()
        // Rows scrolled off the top stay composed for reuse, unplaced, at stale positions: only placed rows count.
        val rows = list.onChildren().fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        assertTrue("more matches than one screen holds: ${rows.size}", rows.size > 1)
        val last = rows.maxBy { it.positionInWindow.y + it.size.height }
        val seen = rows.joinToString { "${it.config.getOrNull(SemanticsProperties.Text)} ${bottomOf(it)}px" }
        assertAbove(top, last, "The last match (of $seen)")
    }

    /** The Track tab: a cardio set's time boxes were half hidden, and Save was under the keyboard for every type. */
    @Test
    fun trackTabTimeAndSaveStayAboveTheKeyboard() {
        openPicker()
        rule.onNode(resultsList()).performScrollToNode(hasText(CARDIO_NAME))
        rule.onNodeWithText(CARDIO_NAME).performClick()
        waitFor(hasText(str(R.string.track_save)))

        val seconds = hasSetTextAction() and hasContentDescription(str(R.string.field_seconds))
        rule.onNode(seconds).performClick()
        val top = keyboardTop()
        assertAbove(top, rule.onNode(seconds).fetchSemanticsNode(), "Seconds")
        // The box's text can clear the keyboard while the box and its unit under it don't: check the whole card.
        assertAbove(top, rule.onNodeWithTag(TIME_FIELD_TAG).fetchSemanticsNode(), "The time card")

        val save = hasText(str(R.string.track_save)) and hasClickAction()
        rule.onNode(save).performScrollTo()
        rule.waitForIdle()
        assertAbove(top, rule.onNode(save).fetchSemanticsNode(), "Save")
    }

    private fun openPicker() {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        waitFor(resultsList())
    }

    /**
     * Waits until the soft keyboard is open and has stopped moving, lets the screen settle around it, and returns its
     * top edge in window pixels.
     */
    private fun keyboardTop(): Float {
        var last = -1
        var since = 0L
        try {
            rule.waitUntil(KEYBOARD_TIMEOUT_MILLIS) {
                val ime = onMain { imeBottom() }
                val now = SystemClock.uptimeMillis()
                if (ime != last) {
                    last = ime
                    since = now
                }
                ime > 0 && now - since >= KEYBOARD_SETTLE_MILLIS
            }
        } catch (_: ComposeTimeoutException) {
            fail("The soft keyboard never showed. This test needs an on-screen keyboard (an AVD with hw.keyboard=no).")
        }
        rule.waitForIdle()
        return onMain { rootHeight() - imeBottom() }.toFloat()
    }

    /** The keyboard's height above the window's bottom edge, or 0 while it's hidden. */
    private fun imeBottom(): Int {
        val insets = ViewCompat.getRootWindowInsets(decorView) ?: return 0
        val ime = WindowInsetsCompat.Type.ime()
        return if (insets.isVisible(ime)) insets.getInsets(ime).bottom else 0
    }

    private fun rootHeight(): Int = decorView.height

    /** All of [node], unclipped, ends at or above the keyboard's [top]: a clipped part would still be hidden. */
    private fun assertAbove(top: Float, node: SemanticsNode, name: String) {
        val bottom = bottomOf(node)
        assertTrue(
            "$name ends at ${bottom}px, under the keyboard's top at ${top}px",
            bottom <= top + TOLERANCE_PX,
        )
    }

    private fun bottomOf(node: SemanticsNode): Float = node.positionInWindow.y + node.size.height

    /** The picker's results: the vertical lazy list, not the horizontal category chips. */
    private fun resultsList(): SemanticsMatcher = hasScrollToIndexAction() and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT_MILLIS) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Runs [block] on the main thread, from whichever thread `waitUntil` checks its condition on. */
    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return checkNotNull(result).getOrThrow()
    }

    private fun str(@StringRes id: Int): String = context.getString(id)

    private companion object {
        const val CARDIO_NAME = "Outdoor Running"
        const val TIMEOUT_MILLIS = 10_000L
        const val KEYBOARD_TIMEOUT_MILLIS = 15_000L
        const val KEYBOARD_SETTLE_MILLIS = 500L
        const val TO_THE_END = 100_000f
        const val TOLERANCE_PX = 1f
    }
}
