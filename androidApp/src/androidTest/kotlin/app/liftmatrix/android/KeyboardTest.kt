package app.liftmatrix.android

import android.view.View
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.SoftKeyboard
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.components.TIME_FIELD_TAG
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.model.SetValues
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * T294: on a full screen, the focused text field and the screen's own actions can be scrolled above the soft keyboard
 * (Detail §4.1). The app runs in [MainActivity], not a bare test activity, so its window is set up as
 * people get it: edge to edge, with the manifest's `adjustResize`.
 *
 * T296: a comment dialog that shows its text box puts the cursor in it and opens the keyboard (Detail §4.4).
 *
 * Each test waits for the keyboard to finish opening, then measures against its top edge. The emulator needs a soft
 * keyboard (the ci AVDs set `hw.keyboard=no`). If none shows, the test fails rather than passing unchecked.
 */
@RunWith(AndroidJUnit4::class)
class KeyboardTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val koin = GlobalContext.get()
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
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

    /** T296: a new set comment opens with the cursor in its text box and the keyboard open. */
    @Test
    fun aNewSetCommentOpensWithTheKeyboard() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        openTraining()
        rule.onNodeWithContentDescription(str(R.string.set_comment_add)).performClick()
        waitFor(commentBox())
        rule.onNode(commentBox()).assertIsFocused()
        SoftKeyboard.awaitShown(rule, SoftKeyboard.dialogWindow())
    }

    /** T296: an existing set comment opens read-only with no keyboard. *Edit* puts the cursor after its last letter. */
    @Test
    fun editingASetCommentPutsTheCursorAtTheEnd() {
        comments.saveSetComment(log.insert(BENCH, today, SetValues(100.0, 5)), COMMENT)
        openTraining()
        rule.onNodeWithContentDescription(str(R.string.set_comment_edit)).performClick()
        waitFor(hasText(COMMENT) and hasAnyAncestor(isDialog()))
        rule.onNode(commentBox()).assertDoesNotExist()
        val dialog = SoftKeyboard.dialogWindow()
        SoftKeyboard.assertStaysClosed(rule, dialog)

        rule.onNode(hasText(str(R.string.action_edit)) and hasAnyAncestor(isDialog())).performClick()
        waitFor(commentBox())
        rule.onNode(commentBox())
            .assertIsFocused()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(COMMENT.length)))
        SoftKeyboard.awaitShown(rule, dialog)
    }

    /** T296: the day menu's *Workout comment*, on a day with none, opens with the cursor in its text box. */
    @Test
    fun aNewWorkoutCommentOpensWithTheKeyboard() {
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_workout_comment)).performClick()
        waitFor(commentBox())
        rule.onNode(commentBox()).assertIsFocused()
        SoftKeyboard.awaitShown(rule, SoftKeyboard.dialogWindow())
    }

    private fun openTraining() {
        waitFor(hasText(BENCH_NAME))
        rule.onNodeWithText(BENCH_NAME).performClick()
        waitFor(hasText(str(R.string.track_save)))
    }

    /** A comment dialog's text box: the training screen behind it has text fields too. */
    private fun commentBox(): SemanticsMatcher = hasSetTextAction() and hasAnyAncestor(isDialog())

    private fun openPicker() {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        waitFor(resultsList())
    }

    /** The keyboard's top edge in the activity's window, once it's open (it fails if no keyboard shows). */
    private fun keyboardTop(): Float = SoftKeyboard.awaitTop(rule, decorView)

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

    private fun str(@StringRes id: Int): String = context.getString(id)

    private companion object {
        const val CARDIO_NAME = "Outdoor Running"
        const val BENCH = 37L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val COMMENT = "Paused at the chest"
        const val TIMEOUT_MILLIS = 10_000L
        const val TO_THE_END = 100_000f
        const val TOLERANCE_PX = 1f
    }
}
