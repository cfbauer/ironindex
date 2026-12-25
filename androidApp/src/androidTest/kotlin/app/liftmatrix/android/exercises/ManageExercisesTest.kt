package app.liftmatrix.android.exercises

import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.datetime.DatePeriod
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
 * User Story 2 acceptance scenarios 1–5 through the real app: the exercise list, add / edit exercise and the
 * categories screen on the app's own database, with the accessibility checks on for every interaction (SC-010). Each
 * test resets the debug app's data to a fresh install first. History is logged yesterday so Home opens empty.
 */
@RunWith(AndroidJUnit4::class)
class ManageExercisesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database: LiftMatrixDb = koin.get()
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val yesterday = koin.get<CurrentDay>().today().minus(DatePeriod(days = 1))

    @Before
    fun reset() = FreshInstall.reset()

    /** Scenario 1: a fresh install lists the 11 seeded categories and the 102 seeded exercises. */
    @Test
    fun freshInstallListsTheSeededCategoriesAndExercises() {
        openExerciseList()
        rule.onNode(collection(rows = 1, columns = 12)).assertExists() // All + 11 category chips
        rule.onNode(collection(rows = 103, columns = 1)).assertExists() // the A–Z header + 102 exercises
        rule.onNodeWithText(str(R.string.picker_section_all)).assertExists()
    }

    /**
     * Selection design: the category chips are one choice at a time, each a radio button and a 48 dp target around
     * its 36 dp chip. Choosing a category moves the selection from *All*.
     */
    @Test
    fun theCategoryChipsAreOneChoiceAndTouchTargets() {
        openExerciseList()
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        val all = hasText(str(R.string.picker_all)) and radio
        val abs = hasText(ABS) and radio
        rule.onNode(all).assertIsSelected().assertHeightIsAtLeast(TOUCH_TARGET).assertWidthIsAtLeast(TOUCH_TARGET)
        rule.onNode(abs).assertIsNotSelected().performClick()

        rule.onNode(abs).assertIsSelected().assertHeightIsAtLeast(TOUCH_TARGET)
        rule.onNode(all).assertIsNotSelected()
        val section = str(R.string.picker_section_filtered, ABS.uppercase(), 0).substringBefore("0")
        rule.onNodeWithText(section, substring = true).assertExists()
    }

    /** Scenario 2: "bench inc" shows only names containing both words, in any order and case. */
    @Test
    fun searchNeedsEveryWordInAnyOrder() {
        openExerciseList()
        rule.onNode(hasSetTextAction()).performTextInput("bench inc")

        waitFor(hasText(plural(R.plurals.picker_matches, 2)))
        rule.onNodeWithText("Barbell Incline Bench Press").assertExists()
        rule.onNodeWithText("Dumbbell Incline Bench Press").assertExists()
        rule.onNodeWithText("Barbell Flat Bench Press").assertDoesNotExist()

        rule.onNode(hasSetTextAction()).performTextReplacement("INC bench")
        waitFor(hasText(plural(R.plurals.picker_matches, 2)))
    }

    /**
     * Scenario 2 continued: no match offers to create the exercise, with the name filled in. *New exercise* is hidden
     * meanwhile, as designed.
     */
    @Test
    fun noMatchOffersToCreateTheExercise() {
        openExerciseList()
        rule.onNode(hasSetTextAction()).performTextInput("cable incline fly")
        rule.onNodeWithText(str(R.string.picker_no_matches_title)).assertExists()
        rule.onNodeWithText(str(R.string.picker_new_exercise), useUnmergedTree = true).assertDoesNotExist()

        // With the keyboard open the screen ends at its top, so *Create* may need a scroll first, as by hand (T294).
        rule.onNodeWithText(str(R.string.picker_create, "Cable Incline Fly")).performScrollTo().performClick()

        waitFor(hasText(str(R.string.exercise_new)))
        rule.onNode(hasSetTextAction() and hasText("Cable Incline Fly")).assertExists()
    }

    /** Scenario 3: saving a new exercise with an existing name is refused. */
    @Test
    fun anExistingNameIsRefused() {
        openExerciseList()
        // An extended button's label is in the unmerged tree only.
        rule.onNodeWithText(str(R.string.picker_new_exercise), useUnmergedTree = true).performClick()
        waitFor(hasText(str(R.string.exercise_new)))
        rule.onNode(hasSetTextAction() and hasText(str(R.string.exercise_name))).performTextInput("Barbell Squat")
        rule.onNode(hasText(str(R.string.exercise_category)) and hasClickAction()).performClick()
        rule.onNodeWithText("Quads").performClick()

        rule.onNodeWithText(str(R.string.action_save)).performScrollTo().performClick()

        waitFor(hasText(str(R.string.name_problem_duplicate)))
        assertEquals(1, count("SELECT count(*) FROM exercise WHERE name = 'Barbell Squat'"))
    }

    /** Scenario 4: changing the weight unit of an exercise with logged weights asks how, with an example. */
    @Test
    fun changingTheWeightUnitAsksHowToConvert() {
        val set = log.insert(BENCH, yesterday, SetValues(100.0, 5))
        openExerciseList()
        scrollTo(BENCH_NAME)
        rule.onNodeWithContentDescription(str(R.string.picker_row_options, BENCH_NAME)).performClick()
        rule.onNodeWithText(str(R.string.action_edit)).performClick()
        waitFor(hasText(str(R.string.exercise_update)))
        rule.onNodeWithText(str(R.string.settings_unit_imperial)).performScrollTo().performClick()

        rule.onNodeWithText(str(R.string.action_save)).performScrollTo().performClick()

        waitFor(hasText(str(R.string.unit_change_title)))
        rule.onNodeWithText(str(R.string.unit_change_example, "100 kg", "220.46 lbs")).assertExists()
        rule.onNodeWithText(str(R.string.unit_change_example, "100 kg", "100 lbs")).assertExists()
        rule.onNodeWithText(str(R.string.action_ok)).assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.unit_change_keep)).performClick()
        rule.onNodeWithText(str(R.string.action_ok)).assertIsEnabled().performClick()

        rule.waitUntil(TIMEOUT) { count("SELECT weight_unit_id FROM exercise WHERE _id = $BENCH") == 2L }
        assertEquals(100.0 * Units.KEEP_NUMBER_TO_LBS_FACTOR, weightOf(set), 1e-9)
    }

    /** Scenario 5: deleting a category with history, after the required confirmation, leaves nothing behind. */
    @Test
    fun deletingACategoryRemovesEverythingItOwns() {
        val set = log.insert(EZ_BAR_CURL, yesterday, SetValues(30.0, 10))
        comments.saveSetComment(set, "Strict")
        database.goalQueries.insert(0, EZ_BAR_CURL, 40.0, 0, 2, null, 0, 0.0, 0, null)
        openExerciseList()
        rule.onNodeWithContentDescription(str(R.string.picker_categories)).performClick()
        rule.onNodeWithContentDescription(str(R.string.picker_row_options, "Biceps")).performClick()
        rule.onNodeWithText(str(R.string.action_delete)).performClick()

        waitFor(hasText(str(R.string.delete_category_title, "Biceps")))
        val message = hasText(str(R.string.delete_impact_intro), substring = true)
        rule.onNode(message and hasText(plural(R.plurals.delete_impact_exercises, 10), substring = true)).assertExists()
        rule.onNode(message and hasText(plural(R.plurals.delete_impact_workouts, 1), substring = true)).assertExists()
        rule.onNode(message and hasText(plural(R.plurals.delete_impact_goals, 1), substring = true)).assertExists()
        rule.onNodeWithText(str(R.string.action_delete)).assertIsNotEnabled()
        rule.onNodeWithText(str(R.string.delete_cannot_be_undone)).performClick()
        rule.onNodeWithText(str(R.string.action_delete)).assertIsEnabled().performClick()

        rule.waitUntil(TIMEOUT) { count("SELECT count(*) FROM Category WHERE _id = $BICEPS") == 0L }
        assertEquals(0, count("SELECT count(*) FROM exercise WHERE category_id = $BICEPS"))
        assertEquals(0, count("SELECT count(*) FROM training_log WHERE exercise_id = $EZ_BAR_CURL"))
        assertEquals(0, count("SELECT count(*) FROM Goal WHERE exercise_id = $EZ_BAR_CURL"))
        assertEquals(0, count("SELECT count(*) FROM Barbell WHERE exercise_id = $EZ_BAR_CURL"))
        assertNull(comments.setComment(set))
        assertTrue("no orphans", FreshInstall.strings(driver(), "SELECT * FROM pragma_foreign_key_check").isEmpty())
        rule.onNodeWithText("Biceps").assertDoesNotExist()
    }

    private fun openExerciseList() {
        rule.setAccessibleContent { AppNavHost() }
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        waitFor(hasText(str(R.string.picker_section_all)))
    }

    private fun scrollTo(name: String) {
        rule.onNode(hasScrollToNodeAction() and collection(rows = 103, columns = 1)).performScrollToNode(hasText(name))
    }

    /** A lazy list or row by its size: header and items in rows, chips in columns. */
    private fun collection(rows: Int, columns: Int) = SemanticsMatcher("collection $rows × $columns") { node ->
        node.config.getOrNull(SemanticsProperties.CollectionInfo) == CollectionInfo(rows, columns)
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun driver(): SqlDriver = koin.get()

    private fun count(sql: String): Long = FreshInstall.strings(driver(), sql).single().toLong()

    private fun weightOf(setId: Long): Double =
        database.trainingLogQueries.selectById(setId).executeAsOne().metric_weight

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    private companion object {
        const val TIMEOUT = 5_000L
        const val ABS = "Abs"
        val TOUCH_TARGET = 48.dp

        // Seeded rows (docs/seed-data.md).
        const val BENCH = 37L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val EZ_BAR_CURL = 28L
        const val BICEPS = 3L
    }
}
