package app.liftmatrix.android.routines

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.RoutineRoutes
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * Building and editing routines through the real screens (Detail §6, tasks.md T128–T131): the routine list, edit mode
 * saving on Done and discarding on ✕, Edit sets and Move to another day. The accessibility checks are on for every
 * interaction (SC-010). Applying a routine, and Home's way in, are in [RoutinesTest].
 */
@RunWith(AndroidJUnit4::class)
class RoutineEditingTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val routines: RoutineRepository = koin.get()

    @Before
    fun reset() = FreshInstall.reset()

    @Test
    fun aNewRoutineWithADayAnExerciseAndPlannedSetsIsSavedOnDone() {
        launch()
        waitFor(hasText(str(R.string.routines_empty_title)))
        rule.onNode(hasText(str(R.string.routines_new)) and hasClickAction()).performClick()

        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("Push Pull")
        rule.onNodeWithText(str(R.string.routine_add_day)).performClick()
        rule.onNode(hasText(str(R.string.action_save)) and hasAnyAncestor(isDialog())).performClick()
        waitFor(hasText(str(R.string.routine_day_default_name, 1).uppercase()))

        rule.onNodeWithText(str(R.string.routine_add_exercise)).performClick()
        rule.waitForIdle()
        rule.onNode(hasSetTextAction()).performTextInput("Flat Bench")
        rule.onNodeWithText(BENCH_NAME).performClick()
        waitFor(hasText(BENCH_NAME))

        rule.onNodeWithText(BENCH_NAME).performClick()
        rule.onNodeWithText(str(R.string.routine_populate_predefined)).performClick()
        val weight = hasSetTextAction() and hasContentDescription("${str(R.string.field_weight)} (kg)")
        rule.onNode(weight).performTextInput("100")
        rule.onNode(hasSetTextAction() and hasContentDescription(str(R.string.field_reps))).performTextInput("5")
        val addSet = hasText(str(R.string.routine_add_set))
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(addSet)
        rule.onNode(addSet).performClick()
        rule.onNode(addSet).performClick()
        rule.onNodeWithText(str(R.string.action_done)).performClick()
        waitFor(hasText(context.resources.getQuantityString(R.plurals.sets_count, 2, 2), substring = true))

        rule.onNodeWithText(str(R.string.action_done)).performClick()
        waitFor(hasText("1 day · 1 exercise"))

        val summary = routines.observeSummariesNow().single()
        assertEquals("Push Pull" to (1L to 1L), summary.name to (summary.days to summary.exercises))
        val entry = routines.days(summary.id).single().exercises.single()
        assertEquals(PopulateSetsType.PREDEFINED_SETS, entry.populateSetsType)
        assertEquals(listOf(SetValues(100.0, 5), SetValues(100.0, 5)), entry.sets.map { it.values })
    }

    @Test
    fun closingEditModeWithoutSavingKeepsTheRoutineAsItWas() {
        val id = routine("Hotel Gym")
        launch()
        rule.onNodeWithContentDescription(str(R.string.routine_more, "Hotel Gym")).performClick()
        rule.onNodeWithText(str(R.string.action_edit)).performClick()
        waitFor(hasText(str(R.string.routine_edit_title)))

        rule.onNodeWithText(str(R.string.routine_add_day)).performClick()
        rule.onNode(hasText(str(R.string.action_save)) and hasAnyAncestor(isDialog())).performClick()
        rule.onNodeWithContentDescription(str(R.string.routine_close_without_saving)).performClick()
        rule.onNodeWithText(str(R.string.discard_changes_discard)).performClick()

        waitFor(hasText(str(R.string.routines_title)))
        assertTrue(routines.days(id).isEmpty())
    }

    @Test
    fun moveToAnotherDayRefusesADayThatHasTheExercise() {
        val id = routine("Split")
        val a = day(id, "Legs A")
        val b = day(id, "Legs B")
        day(id, "Arms")
        routines.addExercises(a, listOf(SQUAT))
        routines.addExercises(b, listOf(SQUAT))
        launch()
        rule.onNodeWithContentDescription(str(R.string.routine_more, "Split")).performClick()
        rule.onNodeWithText(str(R.string.action_edit)).performClick()
        waitFor(hasText(SQUAT_NAME))

        rule.onAllNodesWithText(SQUAT_NAME)[0].performClick()
        rule.onNodeWithText(str(R.string.routine_move_to_day)).performClick()
        rule.onNode(hasText("Legs B") and hasAnyAncestor(isDialog()) and isNotEnabled()).assertExists()
        rule.onNode(hasText(str(R.string.routine_day_has_exercise))).assertExists()
        rule.onNode(hasText("Arms") and hasAnyAncestor(isDialog()) and isEnabled()).performClick()
        waitFor(hasText(str(R.string.routine_edit_title)))
        rule.onNodeWithText(str(R.string.action_done)).performClick()
        waitFor(hasText(str(R.string.routines_title)))

        val days = routines.days(id)
        val exercises = days.map { d -> d.exercises.map { it.exerciseId } }
        assertEquals(listOf(emptyList(), listOf(SQUAT), listOf(SQUAT)), exercises)
    }

    /**
     * A routine with no days shows the empty state (Detail §6). Its *Add day* opens edit mode asking for the first day,
     * prefilled "Day 1"; saving the dialog and then *Done* keeps the new day.
     */
    @Test
    fun aRoutineWithNoDaysOffersAddDayWhichAsksForTheFirstDay() {
        val id = routine("Hotel Gym")
        launch()
        rule.onNodeWithText("Hotel Gym").performClick()
        waitFor(hasText(str(R.string.routine_no_days_title)))
        rule.onNode(hasText(str(R.string.routine_no_days_message))).assertExists()

        rule.onNode(hasText(str(R.string.routine_add_day)) and hasClickAction()).performClick()
        val dayName = str(R.string.routine_day_default_name, 1)
        waitFor(hasSetTextAction() and hasText(dayName) and hasAnyAncestor(isDialog()))
        rule.onNode(hasText(str(R.string.action_save)) and hasAnyAncestor(isDialog())).performClick()
        waitFor(hasText(dayName.uppercase()))
        rule.onNodeWithText(str(R.string.action_done)).performClick()

        waitFor(hasContentDescription(str(R.string.routine_log_all_of, dayName)))
        assertEquals(listOf(dayName), routines.days(id).map { it.name })
    }

    /**
     * Routines design: the name and notes sit under their labels, and TalkBack reads each label as its field's name.
     * Done with no name marks the name field with the error.
     */
    @Test
    fun theNameFieldsAreLabelledAndAnEmptyNameIsAnError() {
        launch()
        waitFor(hasText(str(R.string.routines_empty_title)))
        rule.onNode(hasText(str(R.string.routines_new)) and hasClickAction()).performClick()

        val name = hasSetTextAction() and hasContentDescription(str(R.string.routine_name))
        waitFor(name)
        rule.onNode(hasSetTextAction() and hasContentDescription(str(R.string.routine_notes))).assertExists()
        rule.onNodeWithText(str(R.string.action_done)).performClick()
        waitFor(name and SemanticsMatcher.expectValue(SemanticsProperties.Error, str(R.string.name_problem_empty)))
    }

    private fun launch() {
        rule.setAccessibleContent {
            val navController = rememberNavController()
            AppNavHost(navController)
            LaunchedEffect(Unit) { navController.navigate(RoutineRoutes.LIST) }
        }
        rule.waitForIdle()
    }

    private fun routine(name: String): Long = (routines.create(name, null) as NameSaveResult.Saved).id

    private fun day(routineId: Long, name: String): Long = (routines.addDay(routineId, name) as NameSaveResult.Saved).id

    private fun RoutineRepository.observeSummariesNow() = runBlocking { observeSummaries().first() }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private companion object {
        const val BENCH = 37L
        const val SQUAT = 65L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val SQUAT_NAME = "Barbell Squat"
        const val TIMEOUT = 5_000L
    }
}
