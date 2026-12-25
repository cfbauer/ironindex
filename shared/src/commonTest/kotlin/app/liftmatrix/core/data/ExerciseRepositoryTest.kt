package app.liftmatrix.core.data

import app.liftmatrix.core.domain.exercises.ExerciseFixture
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.BENCH
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.CHEST
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.DAY
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.EZ_BAR_CURL
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.LATER
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.SQUAT
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.GoalType
import app.liftmatrix.core.model.GraphType
import app.liftmatrix.core.model.WeightUnitChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Exercises: names, order, small updates and delete (data-model.md exercise, Detail §5, FR-024). */
class ExerciseRepositoryTest {
    private val f = ExerciseFixture()
    private val repo = f.exercises

    private fun create(name: String, category: Long = CHEST, type: ExerciseType = ExerciseType.WEIGHT_AND_REPS) =
        repo.create(ExerciseDraft(name, category, type))

    private fun createdId(name: String, category: Long = CHEST): Long =
        (create(name, category) as NameSaveResult.Saved).id

    @Test
    fun createdNamesAreTrimmedAndStoredWithoutABuiltInKey() {
        val id = createdId("  Cable Fly  ")
        val created = repo.byId(id)!!
        assertEquals("Cable Fly", created.name)
        assertNull(created.builtinKey)
        assertEquals(CHEST, created.categoryId)
        assertEquals(WeightUnitChoice.DEFAULT, created.weightUnit)
    }

    @Test
    fun blankNamesAreRefused() {
        assertEquals(NameSaveResult.Rejected(NameProblem.EMPTY), create("   "))
    }

    @Test
    fun namesAreUniqueByExactDisplayedName() {
        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), create("Barbell Squat"))
        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), create(" Barbell Squat "), "after trimming")
        assertTrue(create("barbell squat") is NameSaveResult.Saved, "an exact match only, so case differs is allowed")
    }

    @Test
    fun renamingClearsTheBuiltInKeyAndKeepingTheNameKeepsIt() {
        repo.update(SQUAT, "Barbell Squat", CHEST, notes = "moved")
        assertEquals("barbell_squat", repo.byId(SQUAT)!!.builtinKey, "same name keeps the key")
        assertEquals(CHEST, repo.byId(SQUAT)!!.categoryId)

        assertTrue(repo.update(SQUAT, "Back Squat", CHEST, notes = null) is NameSaveResult.Saved)
        assertNull(repo.byId(SQUAT)!!.builtinKey)
        assertEquals("Back Squat", repo.byId(SQUAT)!!.name)
    }

    @Test
    fun renamingToAnotherExercisesNameIsRefused() {
        val result = repo.update(SQUAT, "Barbell Flat Bench Press", CHEST, notes = null)
        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), result)
        assertEquals("Barbell Squat", repo.byId(SQUAT)!!.name)
    }

    @Test
    fun listIsAlphabeticalIgnoringLetterCase() = runTest {
        createdId("aardvark curl")
        createdId("zercher squat")
        createdId("Écarté Press")
        val names = repo.observeAll().first().map { it.displayName }
        assertEquals(names.sortedWith(compareBy { it.lowercase() }), names)
        assertTrue(names.indexOf("aardvark curl") < names.indexOf("Ab Wheel Rollout"))
        assertTrue(names.indexOf("Treadmill Running") < names.indexOf("zercher squat"))
    }

    @Test
    fun smallUpdatesChangeOneColumn() {
        repo.setFavourite(BENCH, true)
        repo.updateNotes(BENCH, "  Elbows in  ")
        repo.updateWeightIncrement(BENCH, 1.25)
        repo.updateDefaultRestTime(BENCH, 120)
        val bench = repo.byId(BENCH)!!
        assertTrue(bench.isFavourite)
        assertEquals("Elbows in", bench.notes)
        assertEquals(1.25, bench.weightIncrement)
        assertEquals(120, bench.defaultRestTime)

        repo.updateNotes(BENCH, "   ")
        repo.updateWeightIncrement(BENCH, null)
        repo.updateDefaultRestTime(BENCH, null)
        assertNull(repo.byId(BENCH)!!.notes, "blank notes are cleared")
        assertNull(repo.byId(BENCH)!!.weightIncrement)
        assertNull(repo.byId(BENCH)!!.defaultRestTime)
    }

    @Test
    fun theNotesDialogSavesEverythingInOneUpdate() {
        repo.updateNotesDetails(BENCH, " Pause at the chest ", 2.5, 150)
        val bench = repo.byId(BENCH)!!
        assertEquals("Pause at the chest", bench.notes)
        assertEquals(2.5, bench.weightIncrement, "the shown increment is pinned to the exercise")
        assertEquals(150, bench.defaultRestTime)

        assertFailsWith<IllegalArgumentException> { repo.updateNotesDetails(BENCH, "Changed", 2.5, 4000) }
        assertEquals("Pause at the chest", repo.byId(BENCH)!!.notes, "a refused value leaves the others unsaved")
    }

    @Test
    fun smallUpdatesRefuseOutOfRangeValues() {
        assertFailsWith<IllegalArgumentException> { repo.updateWeightIncrement(BENCH, 0.0) }
        assertFailsWith<IllegalArgumentException> { repo.updateDefaultRestTime(BENCH, 0) }
        assertFailsWith<IllegalArgumentException> { repo.updateDefaultRestTime(BENCH, 3601) }
    }

    @Test
    fun workoutCountIsTheNumberOfDatesWithSets() {
        assertEquals(0, repo.workoutCount(BENCH))
        f.log(BENCH, DAY, 100.0, 5)
        f.log(BENCH, DAY, 105.0, 3)
        f.log(BENCH, LATER, 100.0, 5)
        assertEquals(2, repo.workoutCount(BENCH))
    }

    @Test
    fun deleteImpactCountsWhatElseGoes() {
        assertFalse(repo.deleteImpact(BENCH).removesAnything, "a never-used exercise gets a plain confirmation")
        f.log(BENCH, DAY, 100.0, 5)
        f.log(BENCH, LATER, 100.0, 5)
        f.routineSet(BENCH, weight = 100.0, reps = 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)
        f.goal(BENCH, GoalType.MAX_REPS, reps = 10)
        f.graphFavourite(1, GraphType.MAX_WEIGHT, BENCH, SQUAT)
        assertEquals(DeleteImpact(workouts = 2, routines = 1, goals = 2, graphFavourites = 1), repo.deleteImpact(BENCH))

        val routineOnly = createdId("Cable Fly")
        f.routineSet(routineOnly, weight = 20.0, reps = 12)
        assertTrue(repo.deleteImpact(routineOnly).removesAnything, "a routine entry alone needs the checkbox")
    }

    @Test
    fun deleteRemovesEverythingThatBelongsToTheExercise() {
        val set = f.log(EZ_BAR_CURL, DAY, 30.0, 10)
        val keptSet = f.log(SQUAT, DAY, 100.0, 5)
        f.comments.saveSetComment(set, "Strict")
        f.comments.saveSetComment(keptSet, "Deep")
        f.routineSet(EZ_BAR_CURL, weight = 30.0, reps = 10)
        f.goal(EZ_BAR_CURL, GoalType.MAX_WEIGHT, weight = 40.0)
        f.graphFavourite(1, GraphType.MAX_WEIGHT, EZ_BAR_CURL)
        f.graphFavourite(2, GraphType.MAX_WEIGHT, EZ_BAR_CURL, SQUAT)
        f.database.repMaxGridFavouriteQueries.insert("$EZ_BAR_CURL,$SQUAT", "1,5", false, 0)
        f.database.repMaxGridFavouriteQueries.insert("$EZ_BAR_CURL", "1", false, 1)
        assertEquals(2, f.database.barbellQueries.selectAll().executeAsList().count { it.exercise_id == EZ_BAR_CURL })

        repo.delete(EZ_BAR_CURL)

        assertNull(repo.byId(EZ_BAR_CURL))
        assertTrue(f.database.trainingLogQueries.selectExerciseHistory(EZ_BAR_CURL).executeAsList().isEmpty())
        assertNull(f.comments.setComment(set))
        assertEquals("Deep", f.comments.setComment(keptSet), "other exercises keep their comments")
        assertTrue(f.goalTypes(EZ_BAR_CURL).isEmpty())
        assertEquals(mapOf(2L to listOf(SQUAT)), f.favouriteGroups(), "a favourite goes with its last exercise")
        assertTrue(f.database.barbellQueries.selectAll().executeAsList().none { it.exercise_id == EZ_BAR_CURL })
        assertEquals(listOf("$SQUAT"), f.database.repMaxGridFavouriteQueries.selectAll().executeAsList().map {
            it.exercise_ids
        }, "the id leaves every grid favourite, and an emptied favourite is deleted")
        f.assertNoOrphans()
    }

    @Test
    fun deleteIsAtomic() {
        val set = f.log(EZ_BAR_CURL, DAY, 30.0, 10)
        f.comments.saveSetComment(set, "Strict")
        f.database.repMaxGridFavouriteQueries.insert("$EZ_BAR_CURL,$SQUAT", "1,5", false, 0)
        f.harness.assertAtomic { repo.delete(EZ_BAR_CURL) }
        assertNull(repo.byId(EZ_BAR_CURL))
        f.assertNoOrphans()
    }

    @Test
    fun favouritesAreReported() = runTest {
        assertFalse(repo.observeAll().first().any { it.isFavourite })
        repo.setFavourite(SQUAT, true)
        assertEquals(listOf(SQUAT), repo.observeAll().first().filter { it.isFavourite }.map { it.id })
    }
}
