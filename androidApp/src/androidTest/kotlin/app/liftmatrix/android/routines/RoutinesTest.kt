package app.liftmatrix.android.routines

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.RoutineSetDraft
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.domain.routines.ApplyPlan
import app.liftmatrix.core.domain.routines.ApplyRoutine
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * User Story 6 acceptance scenarios 1–5 through the real app (Detail §6, §4.2, §12): from Home's ⋮ › Routines, apply a
 * day or one exercise through the set selection dialog, then log against the planned sets. The accessibility checks
 * are on for every interaction (SC-010). Each test resets the debug app's data to a fresh install first.
 */
@RunWith(AndroidJUnit4::class)
class RoutinesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val routines: RoutineRepository = koin.get()
    private val log: TrainingLogRepository = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private val lastWeek: LocalDate = today.minus(DatePeriod(days = 7))

    @Before
    fun reset() = FreshInstall.reset()

    /** Scenario 1: one planned set per predefined set, empty values filled from that routine set's last log. */
    @Test
    fun predefinedSetsArePlannedFromTheLastTimeEachRoutineSetWasLogged() {
        val (entry, day) = routineWith("Strength", "Day 1 · Bench", BENCH)
        val (first, second) = predefined(entry, SetValues(metricWeight = 100.0), SetValues(reps = 5))
        log.insert(BENCH, lastWeek, SetValues(97.5, 6), routineSetId = first)
        log.insert(BENCH, lastWeek, SetValues(90.0, 3), routineSetId = second)
        check(day > 0)
        launchAndOpen("Strength")

        rule.onNodeWithContentDescription(str(R.string.routine_log_all_of, "Day 1 · Bench")).performClick()
        waitFor(hasText(str(R.string.routine_log_title, "Day 1 · Bench")))
        rule.onNode(hasText(str(R.string.routine_log_subtitle, str(R.string.today)))).assertExists()
        rule.onNode(hasText(str(R.string.routine_log)) and hasAnyAncestor(isDialog())).performClick()

        waitFor(hasText(str(R.string.track_save)))
        val planned = log.daySets(today)
        assertEquals(listOf(SetValues(100.0, 6), SetValues(90.0, 5)), planned.map { it.values })
        assertTrue(planned.all { it.isPending && it.timerAutoStart })
        assertEquals(listOf(first, second), planned.map { it.routineSetId })
    }

    /** Scenario 1, continued: only the sets left ticked are added, and a Don't populate exercise adds none. */
    @Test
    fun onlyTheSetsLeftTickedAreAdded() {
        val (entry, day) = routineWith("Strength", "Day 1", BENCH)
        predefined(entry, SetValues(100.0, 5), SetValues(110.0, 3))
        routines.addExercises(day, listOf(PLANK))
        launchAndOpen("Strength")

        rule.onNodeWithContentDescription(str(R.string.routine_log_all_of, "Day 1")).performClick()
        val selectAll =
            str(R.string.routine_select_all, plural(R.plurals.exercises_count, 2), plural(R.plurals.sets_count, 2))
        waitFor(hasText(selectAll))
        rule.onNode(hasText("110", substring = true) and hasAnyAncestor(isDialog())).performClick()
        rule.onNode(hasText(str(R.string.routine_log)) and hasAnyAncestor(isDialog())).performClick()

        waitFor(hasText(str(R.string.track_save)))
        assertEquals(listOf(SetValues(100.0, 5)), log.daySets(today).map { it.values })
    }

    /** Scenario 2: copy previous workout, never logged, plans one empty set. */
    @Test
    fun copyPreviousNeverLoggedPlansOneEmptySet() {
        val (entry) = routineWith("Legs", "Day 1", SQUAT)
        routines.saveSets(entry, PopulateSetsType.COPY_PREVIOUS_WORKOUT, emptyList())
        launchAndOpen("Legs")

        rule.onNodeWithText(SQUAT_NAME).performClick()
        waitFor(hasText(str(R.string.routine_log_title, SQUAT_NAME)))
        rule.onNode(hasText(str(R.string.routine_log)) and hasAnyAncestor(isDialog())).performClick()

        waitFor(hasText(str(R.string.track_save)))
        val planned = log.daySets(today).single()
        assertEquals(SQUAT, planned.exerciseId)
        assertTrue(planned.isPending && planned.isPlaceholder)
    }

    /** Scenario 3: *Log all* on a day with no exercises is refused; nothing opens and nothing is added. */
    @Test
    fun logAllOnAnEmptyDayIsRefused() {
        val id = (routines.create("Empty", null) as NameSaveResult.Saved).id
        routines.addDay(id, "Rest day")
        launchAndOpen("Empty")

        rule.onNodeWithContentDescription(str(R.string.routine_log_all_of, "Rest day")).performClick()
        rule.waitForIdle()

        rule.onAllNodes(isDialog()).assertCountEquals(0)
        assertTrue(log.daySets(today).isEmpty())
    }

    /**
     * Scenario 4: with three planned sets on today, Save without selecting a set logs the first planned set with the
     * entered values, adds no set, and the fields move on to the second planned set.
     */
    @Test
    fun saveWithoutSelectingLogsTheFirstPlannedSet() {
        val (entry, day) = routineWith("Strength", "Day 1", BENCH)
        predefined(entry, SetValues(100.0, 5), SetValues(105.0, 3), SetValues(110.0, 1))
        applyDay(day)
        launchHome()

        rule.onNodeWithText(BENCH_NAME).performClick()
        waitFor(hasContentDescription(weightLabel()) and hasText("100.0"))
        rule.onNodeWithContentDescription(weightLabel()).performTextReplacement("102.5")
        // With the keyboard open the screen ends at its top, so Save may need a scroll first, as by hand (T294).
        rule.onNodeWithText(str(R.string.track_save)).performScrollTo().performClick()

        waitFor(hasContentDescription(weightLabel()) and hasText("105.0"))
        rule.onNode(hasContentDescription(str(R.string.field_reps)) and hasText("3")).assertExists()
        val sets = log.daySets(today)
        assertEquals(3, sets.size)
        assertEquals(SetValues(102.5, 5), sets[0].values)
        assertFalse(sets[0].isPending)
        assertTrue(sets.drop(1).all { it.isPending })
    }

    /** Scenario 5: a planned set heavier than any logged set isn't a record until it is logged. */
    @Test
    fun aHeavierPlannedSetIsARecordOnlyOnceLogged() {
        log.insert(BENCH, lastWeek, SetValues(100.0, 5))
        koin.get<Recompute>().all()
        val (entry) = routineWith("Peak", "Day 1", BENCH)
        predefined(entry, SetValues(150.0, 5))
        launchAndOpen("Peak")

        rule.onNodeWithContentDescription(str(R.string.routine_log_all_of, "Day 1")).performClick()
        rule.onNode(hasText(str(R.string.routine_log)) and hasAnyAncestor(isDialog())).performClick()

        waitFor(hasText(str(R.string.set_row_planned)))
        val planned = log.daySets(today).single()
        assertTrue(planned.isPending)
        assertFalse(planned.isPersonalRecord)
        rule.onAllNodes(isRecord()).assertCountEquals(0)

        rule.onNodeWithText(str(R.string.track_save)).performClick()

        waitFor(isRecord())
        val logged = log.setById(planned.id)!!
        assertFalse(logged.isPending)
        assertTrue(logged.isPersonalRecord)
    }

    /** A set row read as a record: the trophy is decorative, so the row's description says "personal record". */
    private fun isRecord() = hasContentDescription(str(R.string.set_row_pr_description), substring = true)

    private fun launchHome() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    /** Home's ⋮ › Routines, then the routine named [name]: the only way in (FR-010a). */
    private fun launchAndOpen(name: String) {
        launchHome()
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_routines)).performClick()
        waitFor(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasContentDescription(str(R.string.routine_edit_action)))
    }

    /** A routine [name] with one day [dayName] holding [exerciseId]; returns the entry and day ids. */
    private fun routineWith(name: String, dayName: String, exerciseId: Long): Pair<Long, Long> {
        val routine = (routines.create(name, null) as NameSaveResult.Saved).id
        val day = (routines.addDay(routine, dayName) as NameSaveResult.Saved).id
        return routines.addExercises(day, listOf(exerciseId)).single() to day
    }

    private fun predefined(entry: Long, vararg sets: SetValues): List<Long> {
        routines.saveSets(entry, PopulateSetsType.PREDEFINED_SETS, sets.map { RoutineSetDraft(values = it) })
        return routines.sets(entry).map { it.id }
    }

    private fun applyDay(day: Long) = runBlocking {
        val apply = koin.get<ApplyRoutine>()
        val plan = apply.planDay(day, today) as ApplyPlan.Ready
        apply.apply(today, plan.exercises)
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun weightLabel() = "${str(R.string.field_weight)} (kg)"

    private fun plural(id: Int, count: Int) = context.resources.getQuantityString(id, count, count)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private companion object {
        const val BENCH = 37L
        const val SQUAT = 65L
        const val PLANK = 92L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val SQUAT_NAME = "Barbell Squat"
        const val TIMEOUT = 5_000L
    }
}
