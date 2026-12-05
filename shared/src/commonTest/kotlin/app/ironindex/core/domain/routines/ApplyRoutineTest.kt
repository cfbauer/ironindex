package app.ironindex.core.domain.routines

import app.ironindex.core.db.InjectedFault
import app.ironindex.core.domain.logging.SaveResult
import app.ironindex.core.domain.routines.RoutineFixture.Companion.BENCH
import app.ironindex.core.domain.routines.RoutineFixture.Companion.DEADLIFT
import app.ironindex.core.domain.routines.RoutineFixture.Companion.LAST_WEEK
import app.ironindex.core.domain.routines.RoutineFixture.Companion.PLANK
import app.ironindex.core.domain.routines.RoutineFixture.Companion.SLED_DRAG
import app.ironindex.core.domain.routines.RoutineFixture.Companion.SQUAT
import app.ironindex.core.domain.routines.RoutineFixture.Companion.TODAY
import app.ironindex.core.domain.routines.RoutineFixture.Companion.TREADMILL
import app.ironindex.core.domain.routines.RoutineFixture.Companion.TWO_WEEKS_AGO
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.model.SetValues
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Applying a routine day or one routine exercise (Detail §6, §4.2, FR-030–FR-033, US6 scenarios 1–3 and 5). */
class ApplyRoutineTest {
    private val f = RoutineFixture()
    private val routine = f.routine()
    private val dayA = f.day(routine)

    private fun planDay(section: Long = dayA, date: LocalDate = TODAY): List<PlannedExercise> =
        assertIs<ApplyPlan.Ready>(f.apply.planDay(section, date)).exercises

    private fun planOne(entry: Long, date: LocalDate = TODAY): PlannedExercise =
        assertIs<ApplyPlan.Ready>(f.apply.planExercise(entry, date)).exercises.single()

    // Predefined sets

    @Test
    fun predefinedSetsPlanOneSetEachWithTheRoutineValues() {
        val entry = f.entry(dayA, BENCH)
        val ids = f.predefined(entry, SetValues(100.0, 5), SetValues(105.0, 3))

        val planned = planOne(entry)

        assertEquals(PopulateSetsType.PREDEFINED_SETS, planned.populateSetsType)
        assertEquals(BENCH, planned.exerciseId)
        assertEquals(listOf(SetValues(100.0, 5), SetValues(105.0, 3)), planned.sets.map { it.values })
        assertEquals(ids, planned.sets.map { it.routineSetId }, "each planned set stays tied to its routine set")
    }

    @Test
    fun emptyPredefinedValuesComeFromTheLatestLogOfTheSameRoutineSet() {
        val entry = f.entry(dayA, BENCH)
        val (first, second) = f.predefined(entry, SetValues(reps = 5), SetValues(metricWeight = 80.0))
        f.log(BENCH, TWO_WEEKS_AGO, 90.0, 6, routineSetId = first)
        f.log(BENCH, LAST_WEEK, 95.0, 4, routineSetId = first) // The latest log of the first routine set.
        f.log(BENCH, LAST_WEEK, 120.0, 1) // Not from the routine.
        f.log(BENCH, TODAY, 200.0, 9, pending = true, routineSetId = first) // Planned, not logged.
        f.log(BENCH, TODAY, routineSetId = first) // All zero, not a log.

        val planned = planOne(entry).sets.map { it.values }

        assertEquals(SetValues(95.0, 5), planned[0], "weight from the latest log, reps from the routine")
        assertEquals(SetValues(80.0, 0), planned[1], "never logged: the empty value stays 0")
        assertEquals(listOf(first, second), planOne(entry).sets.map { it.routineSetId })
    }

    @Test
    fun theLatestLogIsOrderedByDateThenId() {
        val entry = f.entry(dayA, BENCH)
        val (set) = f.predefined(entry, SetValues(reps = 5))
        f.log(BENCH, LAST_WEEK, 100.0, 5, routineSetId = set)
        f.log(BENCH, LAST_WEEK, 102.5, 5, routineSetId = set)
        f.log(BENCH, TWO_WEEKS_AGO, 110.0, 5, routineSetId = set) // Inserted last but on an earlier date.

        assertEquals(102.5, planOne(entry).sets.single().values.metricWeight)
    }

    @Test
    fun distanceUnitIsTheRoutineUnitThenTheLastUnitThenMetres() {
        val withDistance = f.entry(dayA, TREADMILL)
        val (_, fromLog) = f.predefined(
            withDistance,
            SetValues(distance = 3.0, distanceUnit = DistanceUnit.MILES),
            SetValues(durationSeconds = 600),
            SetValues(durationSeconds = 900, distanceUnit = DistanceUnit.FEET),
        )
        f.log(
            TREADMILL,
            LAST_WEEK,
            distance = 5.0,
            unit = DistanceUnit.KILOMETRES,
            seconds = 1500,
            routineSetId = fromLog,
        )

        val sets = planOne(withDistance).sets.map { it.values }

        assertEquals(SetValues(distance = 3.0, distanceUnit = DistanceUnit.MILES), sets[0], "the routine's distance")
        assertEquals(
            SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES, durationSeconds = 600),
            sets[1],
            "a distance from the last log keeps its unit",
        )
        assertEquals(
            SetValues(durationSeconds = 900, distanceUnit = DistanceUnit.METRES),
            sets[2],
            "no distance anywhere: metres",
        )
    }

    @Test
    fun plannedValuesKeepOnlyTheFieldsTheExerciseHas() {
        val entry = f.entry(dayA, SLED_DRAG)
        val (set) = f.predefined(entry, SetValues(metricWeight = 40.0, distance = 20.0))
        // Reps and time written around the type-change rule (Detail §5) are still not planned for Weight and distance.
        f.database.routineQueries.updateSet(40.0, 8, 0, 20.0, 30, DistanceUnit.METRES.id, set)

        assertEquals(SetValues(metricWeight = 40.0, distance = 20.0), planOne(entry).sets.single().values)
    }

    @Test
    fun predefinedWithNoSetsIsRefused() {
        val entry = f.entry(dayA, BENCH)
        f.database.routineQueries.updatePopulateSetsType(PopulateSetsType.PREDEFINED_SETS.id, entry)

        assertEquals(ApplyPlan.NoPredefinedSets, f.apply.planExercise(entry, TODAY))
    }

    // Copy previous workout

    @Test
    fun copyPreviousPlansEveryCountedSetOfTheLatestEarlierWorkout() {
        val entry = f.entry(dayA, SQUAT)
        f.copyPrevious(entry)
        f.log(SQUAT, TWO_WEEKS_AGO, 100.0, 5)
        f.log(SQUAT, LAST_WEEK, 120.0, 5)
        f.log(SQUAT, LAST_WEEK, 125.0, 3)
        f.log(SQUAT, LAST_WEEK, 130.0, 1, pending = true) // Planned, never done.
        f.log(SQUAT, LAST_WEEK) // All zero.
        f.log(SQUAT, TODAY, 140.0, 2) // Today is the date being applied to, not a previous workout.

        val planned = planOne(entry)

        assertEquals(listOf(SetValues(120.0, 5), SetValues(125.0, 3)), planned.sets.map { it.values })
        assertTrue(planned.sets.all { it.routineSetId == null }, "copies aren't tied to a routine set")
    }

    @Test
    fun copyPreviousNeverLoggedPlansOneEmptySet() {
        val entry = f.entry(dayA, DEADLIFT)
        f.copyPrevious(entry)
        f.log(DEADLIFT, TODAY, 180.0, 3) // Only on the date being applied to.

        assertEquals(listOf(SetValues()), planOne(entry).sets.map { it.values })
    }

    // None

    @Test
    fun noneCreatesNothingAndOpensTheExercise() = runTest {
        val entry = f.entry(dayA, PLANK)

        val planned = planOne(entry)
        assertEquals(PopulateSetsType.NONE, planned.populateSetsType)
        assertTrue(planned.sets.isEmpty())

        val applied = f.apply.apply(TODAY, listOf(planned))

        assertTrue(applied.setIds.isEmpty())
        assertEquals(PLANK, applied.openExerciseId)
        assertTrue(f.dayOf(TODAY).isEmpty())
        assertTrue(f.timer.dates.isEmpty(), "nothing was added, so the workout timer isn't asked")
    }

    // Applying

    @Test
    fun appliedSetsArePendingPlannedToStartTheTimerAndNeverRecords() = runTest {
        f.log(BENCH, LAST_WEEK, 100.0, 5)
        val entry = f.entry(dayA, BENCH)
        val (routineSet) = f.predefined(entry, SetValues(150.0, 5)) // Heavier than anything logged.

        val applied = f.apply.apply(TODAY, planDay())

        val set = f.trainingLog.setById(applied.setIds.single())!!
        assertTrue(set.isPending && set.timerAutoStart)
        assertFalse(set.isComplete)
        assertFalse(set.isPersonalRecord, "a pending set is never a record (US6 scenario 5)")
        assertEquals(routineSet, set.routineSetId)
        assertEquals(TODAY, set.date)
    }

    @Test
    fun aPendingSetBecomesARecordOnlyOnceItIsLogged() = runTest {
        f.log(BENCH, LAST_WEEK, 100.0, 5)
        val entry = f.entry(dayA, BENCH)
        f.predefined(entry, SetValues(150.0, 5))
        val id = f.apply.apply(TODAY, planDay()).setIds.single()

        val saved = f.lifecycle.save(BENCH, ExerciseType.WEIGHT_AND_REPS, TODAY, SetValues(150.0, 5))

        assertEquals(id, assertIs<SaveResult.Saved>(saved).setId, "Save fills the first pending set")
        assertTrue(f.trainingLog.setById(id)!!.isPersonalRecord)
    }

    @Test
    fun aDayIsAppliedInRoutineOrderAfterTheDatesExistingSets() = runTest {
        val existing = f.log(DEADLIFT, TODAY, 180.0, 3)
        val squat = f.entry(dayA, SQUAT)
        val bench = f.entry(dayA, BENCH)
        val plank = f.entry(dayA, PLANK)
        f.predefined(squat, SetValues(100.0, 5), SetValues(110.0, 5))
        f.predefined(bench, SetValues(80.0, 8))
        assertEquals(PopulateSetsType.NONE, planOne(plank).populateSetsType)

        val applied = f.apply.apply(TODAY, planDay())

        val day = f.dayOf(TODAY)
        assertEquals(existing, day.first().id)
        assertEquals(applied.setIds, day.drop(1).map { it.id })
        assertEquals(
            listOf(DEADLIFT to 180.0, SQUAT to 100.0, SQUAT to 110.0, BENCH to 80.0),
            day.map { it.exerciseId to it.values.metricWeight },
        )
        assertEquals(SQUAT, applied.openExerciseId, "the first exercise that got sets opens")
    }

    @Test
    fun onlyTheSetsLeftTickedAreApplied() = runTest {
        val squat = f.entry(dayA, SQUAT)
        val bench = f.entry(dayA, BENCH)
        f.predefined(squat, SetValues(100.0, 5), SetValues(110.0, 5))
        f.predefined(bench, SetValues(80.0, 8))
        val plan = planDay()
        // In the set selection dialog the user unticked squat's first set and bench's only set.
        val chosen = listOf(plan[0].copy(sets = plan[0].sets.drop(1)), plan[1].copy(sets = emptyList()))

        val applied = f.apply.apply(TODAY, chosen)

        assertEquals(listOf(SQUAT to 110.0), f.dayOf(TODAY).map { it.exerciseId to it.values.metricWeight })
        assertEquals(SQUAT, applied.openExerciseId)
    }

    @Test
    fun applyingAsksTheWorkoutTimerAutomationAboutTheDate() = runTest {
        f.predefined(f.entry(dayA, BENCH), SetValues(100.0, 5))

        f.apply.apply(LAST_WEEK, planDay(date = LAST_WEEK))

        assertEquals(listOf(LAST_WEEK), f.timer.dates)
    }

    @Test
    fun logAllOnAnEmptyDayIsRefused() {
        assertEquals(ApplyPlan.EmptyDay, f.apply.planDay(dayA, TODAY))
    }

    @Test
    fun aDeletedDayOrExerciseIsNotFound() {
        val entry = f.entry(dayA, BENCH)
        f.routines.deleteDay(dayA)

        assertEquals(ApplyPlan.NotFound, f.apply.planDay(dayA, TODAY))
        assertEquals(ApplyPlan.NotFound, f.apply.planExercise(entry, TODAY))
    }

    @Test
    fun aRoutineSetDeletedSinceThePlanLeavesTheSetUntied() = runTest {
        val entry = f.entry(dayA, BENCH)
        f.predefined(entry, SetValues(100.0, 5))
        val plan = planDay()
        f.routines.saveSets(entry, PopulateSetsType.NONE, emptyList())

        val applied = f.apply.apply(TODAY, plan)

        val set = f.trainingLog.setById(applied.setIds.single())!!
        assertNull(set.routineSetId)
        assertEquals(SetValues(100.0, 5), set.values)
        f.assertNoOrphans()
    }

    @Test
    fun aFailedApplyAddsNothing() = runTest {
        val entry = f.entry(dayA, BENCH)
        f.predefined(entry, SetValues(100.0, 5), SetValues(105.0, 5), SetValues(110.0, 5))
        val plan = planDay()
        f.harness.hook.failAfterStatements = 2

        assertFailsWith<InjectedFault> { f.apply.apply(TODAY, plan) }

        f.harness.hook.failAfterStatements = null
        assertTrue(f.dayOf(TODAY).isEmpty())
        assertTrue(f.timer.dates.isEmpty())
    }
}
