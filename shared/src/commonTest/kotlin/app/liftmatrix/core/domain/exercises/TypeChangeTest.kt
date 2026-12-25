package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.BENCH
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.DAY
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.DUMBBELL_BENCH
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.SQUAT
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.GoalType
import app.liftmatrix.core.model.GraphType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Changing an exercise's type (Detail §5): fields the new type lacks are zeroed; invalid goals and graphs go. */
class TypeChangeTest {
    private val f = ExerciseFixture()

    private fun values(setId: Long) = f.database.trainingLogQueries.selectById(setId).executeAsOne()

    @Test
    fun confirmationIsNeededOnlyWhenTheExerciseHasLoggedSets() {
        assertFalse(f.typeChange.needsConfirmation(BENCH))
        f.log(BENCH, DAY, 100.0, 5)
        assertTrue(f.typeChange.needsConfirmation(BENCH))
    }

    @Test
    fun fieldsTheNewTypeLacksAreZeroedInTheLogAndRoutines() {
        val set = f.log(BENCH, DAY, 100.0, 5)
        val other = f.log(SQUAT, DAY, 140.0, 3)
        val routineSet = f.routineSet(BENCH, weight = 100.0, reps = 5)

        f.typeChange.apply(BENCH, ExerciseType.REPS)

        assertEquals(ExerciseType.REPS, f.exercises.byId(BENCH)!!.type)
        assertEquals(0.0, values(set).metric_weight)
        assertEquals(5, values(set).reps)
        assertEquals(140.0, values(other).metric_weight, "other exercises are untouched")
        assertEquals(listOf(0.0, 5.0, 0.0, 0.0), f.routineSetRow(routineSet).map { it.toDouble() })
    }

    @Test
    fun aTypeWithNoSharedFieldsLeavesPlaceholderRows() {
        val set = f.log(BENCH, DAY, 100.0, 5)
        f.typeChange.apply(BENCH, ExerciseType.DISTANCE_AND_TIME)
        val row = values(set)
        assertEquals(listOf(0.0, 0.0, 0.0), listOf(row.metric_weight, row.reps.toDouble(), row.distance))
        assertEquals(0L, row.duration_seconds)
    }

    @Test
    fun goalsTheNewTypeCannotHaveAreDeleted() {
        f.log(BENCH, DAY, 100.0, 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)
        f.goal(BENCH, GoalType.MAX_REPS, reps = 10)
        f.goal(BENCH, GoalType.ESTIMATED_1RM, weight = 130.0)
        f.goal(BENCH, GoalType.TOTAL_REPS, reps = 100)

        f.typeChange.apply(BENCH, ExerciseType.REPS)

        assertEquals(listOf(GoalType.MAX_REPS, GoalType.TOTAL_REPS), f.goalTypes(BENCH))
    }

    @Test
    fun invalidGraphFavouritesAndDefaultGraphAreRemoved() {
        f.log(BENCH, DAY, 100.0, 5)
        f.graphFavourite(1, GraphType.MAX_WEIGHT, BENCH)
        f.graphFavourite(2, GraphType.MAX_REPS, BENCH)
        f.graphFavourite(3, GraphType.MAX_REPS, BENCH, DUMBBELL_BENCH) // compares with another type afterwards
        f.graphFavourite(4, GraphType.MAX_WEIGHT, SQUAT)
        f.database.exerciseQueries.updateDefaultGraph(GraphType.ESTIMATED_1RM.id, BENCH)

        f.typeChange.apply(BENCH, ExerciseType.REPS)

        assertEquals(mapOf(2L to listOf(BENCH), 4L to listOf(SQUAT)), f.favouriteGroups())
        assertNull(f.database.exerciseQueries.selectById(BENCH).executeAsOne().default_graph_id)
    }

    @Test
    fun aDefaultGraphTheNewTypeSupportsIsKept() {
        f.database.exerciseQueries.updateDefaultGraph(GraphType.MAX_REPS.id, BENCH)
        f.typeChange.apply(BENCH, ExerciseType.REPS)
        val defaultGraph = f.database.exerciseQueries.selectById(BENCH).executeAsOne().default_graph_id
        assertEquals(GraphType.MAX_REPS.id, defaultGraph)
    }

    @Test
    fun personalRecordsAreRecomputedForTheExercise() {
        f.log(BENCH, DAY, 100.0, 5)
        f.typeChange.apply(BENCH, ExerciseType.WEIGHT)
        assertEquals(listOf(setOf(BENCH)), f.records.changed)
    }

    @Test
    fun choosingTheSameTypeChangesNothing() {
        val set = f.log(BENCH, DAY, 100.0, 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)
        f.typeChange.apply(BENCH, ExerciseType.WEIGHT_AND_REPS)
        assertEquals(100.0, values(set).metric_weight)
        assertEquals(listOf(GoalType.MAX_WEIGHT), f.goalTypes(BENCH))
        assertTrue(f.records.changed.isEmpty())
    }

    @Test
    fun theChangeIsAtomicAndLeavesNoOrphans() {
        f.log(BENCH, DAY, 100.0, 5)
        f.routineSet(BENCH, weight = 100.0, reps = 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)
        f.graphFavourite(1, GraphType.MAX_WEIGHT, BENCH)
        f.harness.assertAtomic { f.typeChange.apply(BENCH, ExerciseType.DISTANCE) }
        assertEquals(ExerciseType.DISTANCE, f.exercises.byId(BENCH)!!.type)
        f.assertNoOrphans()
    }
}
