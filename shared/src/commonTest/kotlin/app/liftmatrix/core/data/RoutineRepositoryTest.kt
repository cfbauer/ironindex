package app.liftmatrix.core.data

import app.cash.sqldelight.db.QueryResult
import app.liftmatrix.core.domain.routines.RoutineFixture
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.BENCH
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.DEADLIFT
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.LAST_WEEK
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.PLANK
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.SQUAT
import app.liftmatrix.core.domain.routines.RoutineFixture.Companion.TODAY
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Routines, days, exercises and predefined sets (data-model.md Routine…, Detail §6, FR-030–FR-033). */
class RoutineRepositoryTest {
    private val f = RoutineFixture()
    private val repo = f.routines

    private fun count(table: String): Long = f.harness.driver.executeQuery(
        identifier = null,
        sql = "SELECT count(*) FROM $table",
        mapper = { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0)!!)
        },
        parameters = 0,
    ).value

    // Names

    @Test
    fun namesAreTrimmedAndNotesBlankMeansNone() {
        val id = f.routine("  Upper Lower  ", notes = "   ")
        val routine = repo.byId(id)!!
        assertEquals("Upper Lower", routine.name)
        assertNull(routine.notes)
    }

    @Test
    fun namesAreRequiredAndUniqueByExactMatch() {
        f.routine("5x5")
        assertEquals(NameSaveResult.Rejected(NameProblem.EMPTY), repo.create("  ", null))
        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), repo.create(" 5x5 ", null))
        assertIs<NameSaveResult.Saved>(repo.create("5X5", null), "an exact match only, so case differs is allowed")
    }

    @Test
    fun renamingToItsOwnNameIsAllowedButNotToAnothers() {
        val a = f.routine("A")
        f.routine("B")
        assertEquals(NameSaveResult.Saved(a), repo.update(a, "A", "Notes"))
        assertEquals("Notes", repo.byId(a)!!.notes)
        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), repo.update(a, "B", null))
        assertEquals("A", repo.byId(a)!!.name)
    }

    @Test
    fun theListIsAlphabeticalIgnoringCase() = runTest {
        f.routine("beta")
        f.routine("Alpha")
        f.routine("Gamma")
        assertEquals(listOf("Alpha", "beta", "Gamma"), repo.observeAll().first().map { it.name })
    }

    // Days

    @Test
    fun aNewDayGoesAfterTheHighestSortOrderSoTheFirstIsOne() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        assertEquals(listOf(a to 1, b to 2), repo.days(routine).map { it.id to it.sortOrder })
    }

    @Test
    fun dayNamesAreRequiredAndTrimmed() {
        val routine = f.routine()
        assertEquals(NameSaveResult.Rejected(NameProblem.EMPTY), repo.addDay(routine, "  "))
        val day = f.day(routine, " Legs ")
        assertEquals(NameSaveResult.Rejected(NameProblem.EMPTY), repo.renameDay(day, ""))
        assertEquals(NameSaveResult.Saved(day), repo.renameDay(day, " Lower "))
        assertEquals("Lower", repo.days(routine).single().name)
    }

    @Test
    fun reorderingDaysRewritesSortOrderFromZeroAndANewDayFollows() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val c = f.day(routine, "C")

        repo.reorderDays(routine, listOf(c, a, b))
        val d = f.day(routine, "D")

        assertEquals(listOf(c to 0, a to 1, b to 2, d to 3), repo.days(routine).map { it.id to it.sortOrder })
    }

    // Exercises in a day

    @Test
    fun exercisesAreAddedInOrderAfterTheHighestSortOrderWithNothingToPopulate() {
        val day = f.day(f.routine())
        val ids = repo.addExercises(day, listOf(SQUAT, BENCH))
        val more = repo.addExercises(day, listOf(DEADLIFT))

        val entries = repo.day(day)!!.exercises
        assertEquals(ids + more, entries.map { it.id })
        assertEquals(listOf(SQUAT to 1, BENCH to 2, DEADLIFT to 3), entries.map { it.exerciseId to it.sortOrder })
        assertTrue(entries.all { it.populateSetsType == PopulateSetsType.NONE && it.sets.isEmpty() })
    }

    @Test
    fun anExerciseAppearsAtMostOncePerDay() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val first = repo.addExercises(a, listOf(SQUAT))

        assertEquals(emptyList(), repo.addExercises(a, listOf(SQUAT)), "already in the day")
        assertEquals(1, repo.addExercises(a, listOf(SQUAT, BENCH, BENCH)).size, "only bench is new, once")
        assertEquals(1, repo.addExercises(b, listOf(SQUAT)).size, "another day may have it")
        assertEquals(listOf(SQUAT, BENCH), repo.day(a)!!.exercises.map { it.exerciseId })
        assertEquals(first, repo.day(a)!!.exercises.take(1).map { it.id })
        // The unique pair backs the rule up.
        assertFails { f.database.routineQueries.insertSectionExercise(a, SQUAT, 9, 0) }
    }

    @Test
    fun reorderingExercisesRewritesSortOrderFromZero() {
        val day = f.day(f.routine())
        val (squat, bench, deadlift) = repo.addExercises(day, listOf(SQUAT, BENCH, DEADLIFT))

        repo.reorderExercises(day, listOf(deadlift, squat, bench))

        assertEquals(
            listOf(deadlift to 0, squat to 1, bench to 2),
            repo.day(day)!!.exercises.map { it.id to it.sortOrder },
        )
    }

    @Test
    fun moveDayTakesTheEntryAndItsSetsToTheEndOfTheOtherDay() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val squat = f.entry(a, SQUAT)
        f.entry(b, BENCH)
        val sets = f.predefined(squat, SetValues(100.0, 5))

        assertEquals(MoveDayResult.Moved, repo.moveToDay(squat, b))

        assertTrue(repo.day(a)!!.exercises.isEmpty())
        val moved = repo.day(b)!!.exercises.last()
        assertEquals(squat, moved.id)
        assertEquals(2, moved.sortOrder)
        assertEquals(sets, moved.sets.map { it.id })
    }

    @Test
    fun moveDayIsRefusedWhenTheOtherDayHasTheExercise() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        val squat = f.entry(a, SQUAT)
        f.entry(b, SQUAT)

        assertEquals(MoveDayResult.AlreadyInDay, repo.moveToDay(squat, b))
        assertEquals(listOf(squat), repo.day(a)!!.exercises.map { it.id })
    }

    @Test
    fun addFromWorkoutAddsTheDatesExercisesInDayOrderAsCopyPrevious() {
        val day = f.day(f.routine())
        f.entry(day, BENCH)
        f.log(DEADLIFT, LAST_WEEK, 180.0, 3)
        f.log(BENCH, LAST_WEEK, 100.0, 5) // Already in the day.
        f.log(SQUAT, LAST_WEEK, 140.0, 5)
        f.log(DEADLIFT, LAST_WEEK, 185.0, 2)
        f.log(PLANK, LAST_WEEK, pending = true, seconds = 60) // Planned, never done.
        f.log(SQUAT, TODAY, 150.0, 1) // Another date.

        val added = repo.addFromWorkout(day, LAST_WEEK)

        val entries = repo.day(day)!!.exercises
        assertEquals(listOf(BENCH, DEADLIFT, SQUAT), entries.map { it.exerciseId })
        assertEquals(entries.drop(1).map { it.id }, added)
        assertTrue(entries.drop(1).all { it.populateSetsType == PopulateSetsType.COPY_PREVIOUS_WORKOUT })
        assertTrue(entries.all { it.sets.isEmpty() }, "no predefined sets")
    }

    // Predefined sets

    @Test
    fun savingSetsKeepsTheIdsOfSetsThatStaySoTheirLogsStayLinked() {
        val entry = f.entry(f.day(f.routine()), BENCH)
        val (first, second, third) =
            f.predefined(entry, SetValues(100.0, 5), SetValues(105.0, 3), SetValues(110.0, 1))
        val logged = f.log(BENCH, LAST_WEEK, 100.0, 5, routineSetId = first)

        val result = repo.saveSets(
            entry,
            PopulateSetsType.PREDEFINED_SETS,
            listOf(
                RoutineSetDraft(third, SetValues(112.5, 1)),
                RoutineSetDraft(first, SetValues(100.0, 6)),
                RoutineSetDraft(values = SetValues(60.0, 10)),
            ),
        )

        assertEquals(SetsSaveResult.Saved, result)
        val sets = repo.sets(entry)
        assertEquals(listOf(third, first), sets.take(2).map { it.id }, "kept sets keep their ids, in the new order")
        assertNotEquals(second, sets[2].id, "the removed set is gone and the new one has a new id")
        assertEquals(listOf(0, 1, 2), sets.map { it.sortOrder })
        assertEquals(
            listOf(SetValues(112.5, 1), SetValues(100.0, 6), SetValues(60.0, 10)),
            sets.map { it.values },
        )
        assertEquals(first, f.trainingLog.setById(logged)!!.routineSetId)
        f.assertNoOrphans()
    }

    @Test
    fun predefinedSetsKeepTheirDistanceUnit() {
        val entry = f.entry(f.day(f.routine()), RoutineFixture.TREADMILL)
        f.predefined(entry, SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES, durationSeconds = 1500))
        assertEquals(DistanceUnit.KILOMETRES, repo.sets(entry).single().values.distanceUnit)
    }

    @Test
    fun predefinedWithNoSetsIsRefused() {
        val entry = f.entry(f.day(f.routine()), BENCH)
        assertEquals(SetsSaveResult.NoSets, repo.saveSets(entry, PopulateSetsType.PREDEFINED_SETS, emptyList()))
        assertEquals(PopulateSetsType.NONE, repo.entry(entry)!!.populateSetsType)
    }

    @Test
    fun anotherPopulateTypeRemovesThePredefinedSetsAndUntiesTheirLogs() {
        val entry = f.entry(f.day(f.routine()), BENCH)
        val (set) = f.predefined(entry, SetValues(100.0, 5))
        val logged = f.log(BENCH, LAST_WEEK, 100.0, 5, routineSetId = set)

        repo.saveSets(entry, PopulateSetsType.COPY_PREVIOUS_WORKOUT, listOf(RoutineSetDraft(set, SetValues(1.0, 1))))

        assertEquals(PopulateSetsType.COPY_PREVIOUS_WORKOUT, repo.entry(entry)!!.populateSetsType)
        assertTrue(repo.sets(entry).isEmpty())
        val log = f.trainingLog.setById(logged)!!
        assertNull(log.routineSetId)
        assertEquals(SetValues(100.0, 5), log.values, "the logged set keeps its values")
    }

    // Copy and delete

    @Test
    fun copyIsADeepCopyUnderANewName() {
        val routine = f.routine("PPL", notes = "Three days")
        val push = f.day(routine, "Push")
        val pull = f.day(routine, "Pull")
        val bench = f.entry(push, BENCH)
        f.predefined(bench, SetValues(100.0, 5), SetValues(105.0, 3))
        f.copyPrevious(f.entry(pull, DEADLIFT))
        repo.reorderDays(routine, listOf(pull, push))

        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), repo.copy(routine, "PPL"))
        val copy = assertIs<NameSaveResult.Saved>(repo.copy(routine, "PPL 2")).id

        assertEquals("Three days", repo.byId(copy)!!.notes)
        val original = repo.days(routine)
        val copied = repo.days(copy)
        assertEquals(original.map { it.withoutIds() }, copied.map { it.withoutIds() })
        assertTrue(original.allIds().intersect(copied.allIds()).isEmpty(), "every row is new")

        repo.delete(routine)
        assertEquals(copied, repo.days(copy), "the copy doesn't depend on the original")
    }

    @Test
    fun deletingARoutineRemovesItsDaysExercisesAndSetsAndUntiesItsLogs() {
        val routine = f.routine()
        val entry = f.entry(f.day(routine), BENCH)
        val (set) = f.predefined(entry, SetValues(100.0, 5))
        val logged = f.log(BENCH, LAST_WEEK, 100.0, 5, routineSetId = set)
        val other = f.routine("Other")
        f.predefined(f.entry(f.day(other), SQUAT), SetValues(140.0, 5))

        repo.delete(routine)

        assertNull(repo.byId(routine))
        assertEquals(1, count("RoutineSection"))
        assertEquals(1, count("RoutineSectionExercise"))
        assertEquals(1, count("RoutineSectionExerciseSet"))
        assertNull(f.trainingLog.setById(logged)!!.routineSetId)
        f.assertNoOrphans()
    }

    @Test
    fun deletingADayRemovesOnlyThatDaysExercisesAndSets() {
        val routine = f.routine()
        val a = f.day(routine, "A")
        val b = f.day(routine, "B")
        f.predefined(f.entry(a, BENCH), SetValues(100.0, 5))
        val kept = f.entry(b, SQUAT)
        f.predefined(kept, SetValues(140.0, 5))

        repo.deleteDay(a)

        assertEquals(listOf(b), repo.days(routine).map { it.id })
        assertEquals(listOf(kept), repo.days(routine).single().exercises.map { it.id })
        assertEquals(1, count("RoutineSectionExerciseSet"))
        f.assertNoOrphans()
    }

    @Test
    fun removingAnExerciseRemovesItsSets() {
        val day = f.day(f.routine())
        val bench = f.entry(day, BENCH)
        f.predefined(bench, SetValues(100.0, 5))

        repo.removeExercise(bench)

        assertTrue(repo.day(day)!!.exercises.isEmpty())
        assertEquals(0, count("RoutineSectionExerciseSet"))
        f.assertNoOrphans()
    }

    @Test
    fun theRoutinesDaysAreKeptCurrent() = runTest {
        val routine = f.routine()
        val day = f.day(routine)
        f.predefined(f.entry(day, BENCH), SetValues(100.0, 5))

        val observed = repo.observeDays(routine).first()

        assertEquals(repo.days(routine), observed)
        val values = observed.single().exercises.map { e -> e.sets.map { it.values } }
        assertEquals(listOf(listOf(SetValues(100.0, 5))), values)
    }

    private fun List<RoutineDay>.allIds(): Set<Long> =
        flatMap { d -> listOf(d.id) + d.exercises.flatMap { e -> listOf(e.id) + e.sets.map { it.id } } }.toSet()

    private fun RoutineDay.withoutIds() = Triple(
        name to sortOrder,
        exercises.map { Triple(it.exerciseId, it.sortOrder, it.populateSetsType) },
        exercises.map { e -> e.sets.map { it.values to it.sortOrder } },
    )
}
