package app.liftmatrix.core.data

import app.liftmatrix.core.domain.colour.CategoryPalette
import app.liftmatrix.core.domain.exercises.ExerciseFixture
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.BENCH
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.BICEPS
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.CHEST
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.DAY
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.DUMBBELL_BENCH
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.EZ_BAR_CURL
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.LATER
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.SQUAT
import app.liftmatrix.core.model.GoalType
import app.liftmatrix.core.model.GraphType
import app.liftmatrix.core.prefs.CategorySortOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Categories: names, order, colours and delete (data-model.md Category, Detail §5, FR-024). */
class CategoryRepositoryTest {
    private val f = ExerciseFixture()
    private val repo = f.categories
    private val colour = CategoryPalette.COLOURS.first()

    private fun createdId(name: String): Long = (repo.create(name, colour) as NameSaveResult.Saved).id

    private fun sortOrder(id: Long) = f.database.categoryQueries.selectById(id).executeAsOne().sort_order

    @Test
    fun namesAreTrimmedNonEmptyAndUniqueByExactMatch() {
        val id = createdId("  Forearms  ")
        assertEquals("Forearms", repo.byId(id)!!.name)
        assertNull(repo.byId(id)!!.builtinKey)
        assertEquals(NameSaveResult.Rejected(NameProblem.EMPTY), repo.create(" ", colour))
        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), repo.create("Chest", colour))
        assertTrue(repo.create("chest", colour) is NameSaveResult.Saved, "case differs, so not an exact match")
    }

    @Test
    fun newCategoriesGoAfterTheHighestSortOrder() {
        val first = createdId("Forearms")
        val second = createdId("Neck")
        assertEquals(1, sortOrder(first), "seeded categories are 0, so the first user category gets 1")
        assertEquals(2, sortOrder(second))
    }

    @Test
    fun renamingClearsTheBuiltInKeyAndKeepingTheNameKeepsIt() {
        repo.update(CHEST, "Chest", CategoryPalette.COLOURS[2])
        assertEquals("chest", repo.byId(CHEST)!!.builtinKey)
        assertEquals(CategoryPalette.COLOURS[2], repo.byId(CHEST)!!.colour)

        assertEquals(NameSaveResult.Rejected(NameProblem.DUPLICATE), repo.update(CHEST, "Back", colour))
        assertTrue(repo.update(CHEST, "Pecs", colour) is NameSaveResult.Saved)
        assertNull(repo.byId(CHEST)!!.builtinKey)
    }

    @Test
    fun alphabeticalOrderIgnoresLetterCase() {
        createdId("arms")
        createdId("Zone 2")
        val names = repo.all(CategorySortOrder.ALPHABETICAL).map { it.displayName }
        assertEquals(names.sortedWith(compareBy { it.lowercase() }), names)
        assertEquals(listOf("Abs", "arms", "Back"), names.take(3))
    }

    @Test
    fun savingAManualOrderRewritesSortOrderFromZero() {
        val manual = repo.all(CategorySortOrder.MANUAL).map { it.id }
        val reordered = manual.reversed()

        repo.saveManualOrder(reordered)

        assertEquals(reordered, repo.all(CategorySortOrder.MANUAL).map { it.id })
        assertEquals(reordered.indices.toList(), reordered.map { sortOrder(it) })
    }

    @Test
    fun deleteImpactCountsEverythingTheCategoryOwns() {
        f.log(BENCH, DAY, 100.0, 5)
        f.log(DUMBBELL_BENCH, DAY, 40.0, 8)
        f.log(BENCH, LATER, 100.0, 5)
        f.routineSet(BENCH, weight = 100.0, reps = 5)
        f.routineSet(DUMBBELL_BENCH, weight = 40.0, reps = 8)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)
        f.graphFavourite(1, GraphType.MAX_WEIGHT, BENCH, DUMBBELL_BENCH)
        f.graphFavourite(2, GraphType.MAX_REPS, SQUAT)

        val impact = repo.deleteImpact(CHEST)

        assertEquals(DeleteImpact(exercises = 11, workouts = 2, routines = 2, goals = 1, graphFavourites = 1), impact)
        assertTrue(impact.removesAnything)
        assertFalse(repo.deleteImpact(createdId("Empty")).removesAnything)
    }

    @Test
    fun theDefaultColourIsTheFirstUnusedPaletteColour() {
        val used = repo.all(CategorySortOrder.MANUAL).map { it.colour }.toSet()
        val expected = CategoryPalette.COLOURS.first { it !in used }
        assertEquals(expected, repo.defaultColour())

        repo.create("Forearms", expected)
        assertFalse(repo.defaultColour() == expected)
    }

    @Test
    fun deleteRemovesTheCategoryItsExercisesAndEverythingTheyOwn() {
        val set = f.log(EZ_BAR_CURL, DAY, 30.0, 10)
        val kept = f.log(SQUAT, DAY, 140.0, 3)
        f.comments.saveSetComment(set, "Strict")
        f.comments.saveSetComment(kept, "Deep")
        f.routineSet(EZ_BAR_CURL, weight = 30.0, reps = 10)
        f.goal(EZ_BAR_CURL, GoalType.MAX_WEIGHT, weight = 40.0)
        f.graphFavourite(1, GraphType.MAX_WEIGHT, EZ_BAR_CURL)
        f.database.repMaxGridFavouriteQueries.insert("$EZ_BAR_CURL,$SQUAT", "1,5", false, 0)

        repo.delete(BICEPS)

        assertNull(repo.byId(BICEPS))
        assertNull(f.exercises.byId(EZ_BAR_CURL))
        assertEquals(0, f.database.exerciseQueries.countByCategory(BICEPS).executeAsOne())
        assertNull(f.comments.setComment(set))
        assertEquals("Deep", f.comments.setComment(kept))
        assertEquals(mapOf(), f.favouriteGroups())
        assertEquals(listOf("$SQUAT"), f.database.repMaxGridFavouriteQueries.selectAll().executeAsList().map {
            it.exercise_ids
        })
        f.assertNoOrphans()
    }

    @Test
    fun deleteIsOneTransaction() {
        val set = f.log(EZ_BAR_CURL, DAY, 30.0, 10)
        f.comments.saveSetComment(set, "Strict")
        f.database.repMaxGridFavouriteQueries.insert("$EZ_BAR_CURL,$SQUAT", "1,5", false, 0)
        f.harness.assertAtomic { repo.delete(BICEPS) }
        assertNull(repo.byId(BICEPS))
        f.assertNoOrphans()
    }
}
