package app.liftmatrix.android.home

import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.SoftKeyboard
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * User Story 1 acceptance scenarios 1–8 and SC-001 through the real app: Home, the picker, the training screen and
 * Settings on the app's own database, with the accessibility checks on for every interaction (SC-010). Each test
 * resets the debug app's data to a fresh install first.
 */
@RunWith(AndroidJUnit4::class)
class LogWorkoutTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val currentDay: CurrentDay = koin.get()
    private val today: LocalDate = currentDay.today()

    @Before
    fun reset() = FreshInstall.reset()

    /** Scenario 1: an empty day prefills from the first set of the most recent day with real values. */
    @Test
    fun opensWithLastRealSessionPrefilled() {
        seed(BENCH, today.minus(DatePeriod(days = 7)), 80.0 to 5, 85.0 to 3)
        seed(BENCH, today.minus(DatePeriod(days = 3)), 0.0 to 0)
        launch()
        openFromPicker(BENCH_NAME)

        waitFor(hasContentDescription(weightLabel("kg")) and hasText("80.0"))
        rule.onNode(hasContentDescription(str(R.string.field_reps)) and hasText("5")).assertExists()
    }

    /** SC-001: with history, opening the exercise and tapping Save logs a copy of last session's first set. */
    @Test
    fun logsLastSessionAgainWithSave() {
        seed(BENCH, today.minus(DatePeriod(days = 7)), 80.0 to 5, 85.0 to 3)
        launch()
        openFromPicker(BENCH_NAME) // Tap 1 is choosing the exercise.
        waitFor(hasContentDescription(weightLabel("kg")) and hasText("80.0"))

        rule.onNodeWithText(saveLabel()).performClick() // Tap 2.

        rule.waitUntil(TIMEOUT) { log.daySets(today).isNotEmpty() }
        val saved = log.daySets(today).single()
        assertEquals(BENCH, saved.exerciseId)
        assertEquals(80.0, saved.values.metricWeight, 0.0)
        assertEquals(5, saved.values.reps)
        waitFor(setRow(1))
    }

    /** Scenario 2: Save with every shown field at 0 records nothing. */
    @Test
    fun allZeroSetIsNotRecorded() {
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithContentDescription(weightLabel("kg")).performTextReplacement("0")
        rule.onNodeWithContentDescription(str(R.string.field_reps)).performTextReplacement("0")

        // With the keyboard open the screen ends at its top, so Save may need a scroll first, as by hand (T294).
        rule.onNodeWithText(saveLabel()).performScrollTo().performClick()
        rule.waitForIdle()

        assertTrue(log.daySets(today).isEmpty())
        rule.onNodeWithText(str(R.string.track_empty)).assertExists()
    }

    /** Scenario 3: a weight typed in pounds reads back in pounds with the same value. */
    @Test
    fun poundsReadBackAsTyped() {
        runBlocking { preferences.set(PrefKeys.UNIT_SYSTEM, UnitSystem.IMPERIAL.name) }
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithContentDescription(weightLabel("lbs")).performTextReplacement("102.5")
        rule.onNodeWithContentDescription(str(R.string.field_reps)).performTextReplacement("8")
        // With the keyboard open the screen ends at its top, so Save may need a scroll first, as by hand (T294).
        rule.onNodeWithText(saveLabel()).performScrollTo().performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(today).isNotEmpty() }
        assertEquals(Units.lbsToKg(102.5), log.daySets(today).single().values.metricWeight, 1e-9)

        rule.onNodeWithText(str(R.string.track_clear)).performScrollTo().performClick()
        rule.onNode(setRow(1)).performClick()
        waitFor(hasContentDescription(weightLabel("lbs")) and hasText("102.5"))
        rule.onNode(setRow(1)).assert(hasContentDescription("102.5 lbs", substring = true))
    }

    /**
     * The tap that puts the cursor in a number box selects its whole value, so typing replaces it (45 → 135). A
     * second tap only places the cursor, for a small edit.
     */
    @Test
    fun tappingANumberBoxSelectsItsValue() {
        seed(BENCH, today.minus(DatePeriod(days = 7)), 45.0 to 5)
        launch()
        openFromPicker(BENCH_NAME)
        val weight = hasContentDescription(weightLabel("kg")) and hasSetTextAction()
        waitFor(weight and hasText("45.0"))

        rule.onNode(weight).performClick()
        rule.waitForIdle()
        rule.onNode(weight).performTextInput("135")
        rule.onNode(weight and hasText("135")).assertExists()

        // Well past the double-tap timeout, or the second tap would select the word.
        rule.onNode(weight).assertIsFocused()
        rule.mainClock.advanceTimeBy(DOUBLE_TAP_GAP_MS)
        rule.onNode(weight).performClick()
        rule.waitForIdle()
        val selection = rule.onNode(weight).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertTrue("a second tap places the cursor, not $selection", selection.collapsed)
    }

    /** Scenario 4: reordering exercises on Home is stored, so it survives a restart. */
    @Test
    fun exerciseOrderIsKept() {
        seed(BENCH, today, 80.0 to 5)
        seed(SQUAT, today, 100.0 to 5)
        launch()

        rule.onNodeWithText(BENCH_NAME).performTouchInput { longClick() }
        rule.onNodeWithContentDescription(str(R.string.selection_more)).performClick()
        rule.onNodeWithText(str(R.string.a11y_move_down)).performClick()
        rule.onNodeWithContentDescription(str(R.string.selection_exit)).performClick()

        rule.waitUntil(TIMEOUT) { dayOrder(today) == listOf(SQUAT, BENCH) }
        rule.waitForIdle()
        val squatTop = rule.onNodeWithText(SQUAT_NAME).getBoundsInRoot().top
        val benchTop = rule.onNodeWithText(BENCH_NAME).getBoundsInRoot().top
        assertTrue("Squat is listed first", squatTop < benchTop)
    }

    /**
     * Detail §4.2: on the Track tab a set has no drag handle; pressing and holding the row drags it, and the new order
     * is stored.
     */
    @Test
    fun pressAndHoldDragsASet() {
        seed(BENCH, today, 80.0 to 5, 90.0 to 5, 100.0 to 5)
        launch()
        rule.onNodeWithText(BENCH_NAME).performClick()
        waitFor(setRow(1))
        rule.onNode(hasScrollToNodeAction() and verticalList()).performScrollToNode(setRow(3))

        rule.onNode(setRow(1)).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + LONG_PRESS_MARGIN_MS)
            // One row down, in small steps, so the row passes its neighbour's centre once.
            repeat(DRAG_STEPS) { moveBy(Offset(0f, height / DRAG_STEPS.toFloat())) }
            up()
        }

        rule.waitUntil(TIMEOUT) {
            log.daySets(today).sortedBy { it.id }.map { it.values.metricWeight } == listOf(90.0, 80.0, 100.0)
        }
    }

    /** Scenario 5: deleting a set deletes its comment. Also covers adding a set comment (Detail §4.4). */
    @Test
    fun deletingSetDeletesItsComment() {
        val setId = seed(BENCH, today, 80.0 to 5).single()
        launch()
        rule.onNodeWithText(BENCH_NAME).performClick()

        rule.onNodeWithContentDescription(str(R.string.set_comment_add)).performClick()
        rule.onNodeWithText(str(R.string.workout_comment_hint)).performTextInput("Felt heavy")
        // The dialog's Save, not the training screen's, which has the same label.
        rule.onNode(hasText(str(R.string.action_save)) and hasAnyAncestor(isDialog())).performClick()
        rule.waitUntil(TIMEOUT) { comments.setComment(setId) == "Felt heavy" }
        SoftKeyboard.awaitHidden(rule, rule.activity.window.decorView)

        rule.onNode(setRow(1)).performClick()
        rule.onNodeWithText(str(R.string.track_delete)).performClick()
        rule.onNode(hasText(str(R.string.track_delete)) and hasAnyAncestor(isDialog())).performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(today).isEmpty() }
        assertNull(comments.setComment(setId))
    }

    /** Scenario 6: paging moves one day, or with Skip Empty Dates (set in Settings) to the next date with data. */
    @Test
    fun pagingMovesOneDayOrSkipsToData() {
        seed(BENCH, today.minus(DatePeriod(days = 3)), 80.0 to 5)
        launch()

        rule.onRoot().performTouchInput { swipeRight() }
        waitFor(hasText(str(R.string.yesterday)))
        // The pager keeps its neighbour composed at zero width, so look for the visible copy.
        val emptyDay = rule.onAllNodesWithText(str(R.string.home_nothing_logged)).fetchSemanticsNodes()
        assertTrue("Yesterday is empty", emptyDay.any { it.boundsInRoot.width > 0f })
        rule.onRoot().performTouchInput { swipeLeft() }
        waitFor(hasText(str(R.string.today)) and !navigationItem())

        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.settings_home)).performClick()
        rule.onNodeWithText(str(R.string.settings_skip_empty)).performClick()
        rule.onNodeWithText(str(R.string.settings_restart)).performClick()
        rule.onNode(hasText(str(R.string.settings_skip_empty)) and isToggleable()).assertIsOn()
        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        rule.onNode(hasText(str(R.string.nav_today)) and navigationItem()).performClick()

        rule.onRoot().performTouchInput { swipeRight() }
        waitFor(hasText(BENCH_NAME))
    }

    /** Scenario 7: Home lists all eight sets under the exercise name, with no category, set count or "more" link. */
    @Test
    fun homeListsEverySet() {
        seed(BENCH, today, *Array(EIGHT) { 60.0 + it * 2.5 to 5 })
        launch()

        waitFor(setRow(EIGHT))
        (1..EIGHT).forEach { rule.onNode(setRow(it)).assertExists() }
        rule.onNode(setRow(EIGHT + 1)).assertDoesNotExist()
        rule.onAllNodesWithText(BENCH_CATEGORY).assertCountEquals(0)
        rule.onAllNodesWithText(plural(R.plurals.sets_count, EIGHT)).assertCountEquals(0)
        rule.onAllNodesWithText("more", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    /** Scenario 8: the workout bar's sheet shows the date and the day's exercises; it switches and returns Home. */
    @Test
    fun workoutSheetSwitchesExerciseAndReturnsToDay() {
        val yesterday = today.minus(DatePeriod(days = 1))
        listOf(PUSHDOWN, BENCH, DUMBBELL_BENCH, SQUAT, DEADLIFT).forEach { seed(it, yesterday, 20.0 to 10) }
        currentDay.set(yesterday)
        launch(darkTheme = true)

        rule.onNodeWithText(BENCH_NAME).performClick()
        rule.onNodeWithContentDescription(str(R.string.workout_bar_description, 2, 5)).performClick()
        // The sheet's header is the date itself: only the current date is called "Today" (spec 2026-12-15).
        val locale = context.resources.configuration.locales[0]
        val date = formatLongDate(yesterday, includeYear = yesterday.year != today.year, locale)
        rule.onNode(hasText(date) and isHeading()).assertExists()
        rule.onAllNodesWithText(str(R.string.yesterday)).assertCountEquals(0)
        listOf(PUSHDOWN_NAME, DUMBBELL_BENCH_NAME, SQUAT_NAME, DEADLIFT_NAME).forEach {
            rule.onNodeWithText(it).assertExists()
        }

        rule.onNodeWithText(SQUAT_NAME).performClick()
        waitFor(hasContentDescription(str(R.string.workout_bar_description, 4, 5)))
        rule.onNodeWithText(SQUAT_NAME).assertExists()

        rule.onNodeWithContentDescription(str(R.string.workout_bar_description, 4, 5)).performClick()
        rule.onNodeWithText(str(R.string.workout_sheet_day_view)).performClick()
        waitFor(hasText(str(R.string.yesterday)))
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).assertExists()
        assertEquals(yesterday, currentDay.date.value)
    }

    /** FR-015: with Mark Sets Complete on, finishing an exercise offers the next unfinished one. */
    @Test
    fun completingExerciseOffersNextOne() {
        runBlocking { preferences.set(PrefKeys.MARK_SETS_COMPLETE, true) }
        seed(BENCH, today, 80.0 to 5)
        seed(SQUAT, today, 100.0 to 5)
        launch()
        rule.onNodeWithText(BENCH_NAME).performClick()

        rule.onNodeWithContentDescription(str(R.string.set_complete)).performClick()

        waitFor(hasText(str(R.string.next_exercise_title)))
        rule.onNode(hasText(SQUAT_NAME) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .assertIsSelected()
        rule.onNodeWithText(str(R.string.next_exercise_go)).performClick()
        waitFor(hasContentDescription(str(R.string.workout_bar_description, 2, 2)))
        rule.onNodeWithText(SQUAT_NAME).assertExists()
    }

    /** Detail §5: History shows the day under a date header; Copy sets adds them as planned sets on today. */
    @Test
    fun historyCopiesSetsAsPlanned() {
        val lastWeek = today.minus(DatePeriod(days = 7))
        seed(BENCH, lastWeek, 80.0 to 5, 85.0 to 3)
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithText(str(R.string.training_tab_history)).performClick()

        val locale = context.resources.configuration.locales[0]
        val date = formatLongDate(lastWeek, includeYear = lastWeek.year != today.year, locale)
        rule.onNodeWithContentDescription(
            str(R.string.history_day_description, date, plural(R.plurals.sets_count, 2)),
        ).assertExists()
        rule.onNode(setRow(1)).performClick()
        rule.onNodeWithText(str(R.string.stat_volume)).assertExists()
        rule.onNodeWithText(str(R.string.action_close)).performClick()

        rule.onNodeWithContentDescription(str(R.string.history_day_options, date)).performClick()
        rule.onNodeWithText(str(R.string.history_copy_sets)).performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(today).size == 2 }
        assertTrue(log.daySets(today).all { it.isPending && it.exerciseId == BENCH })
    }

    /** Detail §5 (T317): the day's volume and a set's are grouped, like Home's total weight, and keep their decimal. */
    @Test
    fun historyGroupsTheThousandsInVolumes() {
        val lastWeek = today.minus(DatePeriod(days = 7))
        seed(BENCH, lastWeek, 120.5 to 9, 100.0 to 5)
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithText(str(R.string.training_tab_history)).performClick()

        val locale = context.resources.configuration.locales[0]
        val date = formatLongDate(lastWeek, includeYear = lastWeek.year != today.year, locale)
        rule.onNodeWithContentDescription(
            str(R.string.history_day_description, date, plural(R.plurals.sets_count, 2)),
        ).performClick()
        rule.onNode(hasText(str(R.string.stat_volume)) and hasText("1,584.5")).assertExists()
        rule.onNodeWithText(str(R.string.action_close)).performClick()

        rule.onNode(setRow(1)).performClick()
        rule.onNode(hasText(str(R.string.stat_volume)) and hasText("1,084.5")).assertExists()
    }

    private fun launch(darkTheme: Boolean = false) {
        rule.setAccessibleContent(darkTheme = darkTheme) { AppNavHost() }
        rule.waitForIdle()
    }

    private fun openFromPicker(name: String) {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        // Match the list by its shape: its header scrolls away (and is disposed) on short screens.
        rule.onNode(hasScrollToNodeAction() and verticalList()).performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasText(saveLabel()))
    }

    private fun seed(exerciseId: Long, date: LocalDate, vararg sets: Pair<Double, Int>): List<Long> =
        sets.map { (kg, reps) -> log.insert(exerciseId, date, SetValues(kg, reps)) }

    private fun dayOrder(date: LocalDate): List<Long> =
        log.daySets(date).sortedBy { it.id }.map { it.exerciseId }.distinct()

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** A set row, by its spoken label: "Set 3, 80 kg, 5 reps". */
    private fun setRow(number: Int): SemanticsMatcher {
        val prefix = str(R.string.set_row_number, number) + ","
        return SemanticsMatcher("set row $number") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true
        }
    }

    private fun verticalList(): SemanticsMatcher = SemanticsMatcher("vertical list") { node ->
        val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
        info != null && info.columnCount == 1 && info.rowCount > 1
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun weightLabel(unit: String) = "${str(R.string.field_weight)} ($unit)"

    private fun saveLabel() = str(R.string.track_save)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    private companion object {
        const val TIMEOUT = 5_000L
        const val DOUBLE_TAP_GAP_MS = 1_000L
        const val LONG_PRESS_MARGIN_MS = 200L
        const val DRAG_STEPS = 10
        const val EIGHT = 8

        // Seeded exercises (docs/seed-data.md).
        const val PUSHDOWN = 21L
        const val BENCH = 37L
        const val DUMBBELL_BENCH = 38L
        const val SQUAT = 65L
        const val DEADLIFT = 48L
        const val PUSHDOWN_NAME = "Cable Rope Pushdown"
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val DUMBBELL_BENCH_NAME = "Dumbbell Flat Bench Press"
        const val SQUAT_NAME = "Barbell Squat"
        const val DEADLIFT_NAME = "Barbell Deadlift"
        const val BENCH_CATEGORY = "Chest"
    }
}
