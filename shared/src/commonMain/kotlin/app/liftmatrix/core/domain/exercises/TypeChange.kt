package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.GoalType
import app.liftmatrix.core.model.GraphType
import app.liftmatrix.db.LiftMatrixDb

/**
 * Changing an exercise's type (Detail §5). In one transaction: the fields the new type lacks are zeroed in
 * `training_log` and `RoutineSectionExerciseSet`; goals and graph favourites the new type can't have are deleted (a
 * favourite comparing it with exercises of another type too, since comparisons need one type, Detail §8); an
 * unsupported default graph is cleared; and personal records are recomputed.
 */
class TypeChange(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    /** *Edit Exercise Type* asks first only when the exercise has at least one logged set. */
    fun needsConfirmation(exerciseId: Long): Boolean =
        database.trainingLogQueries.countByExercise(exerciseId).executeAsOne() > 0

    /** Can run inside a caller's transaction, such as the edit screen's save. */
    fun apply(exerciseId: Long, newType: ExerciseType) = transactions.write {
        val exercise = database.exerciseQueries.selectById(exerciseId).executeAsOne()
        if (exercise.exercise_type_id == newType.id) return@write

        database.exerciseQueries.updateType(newType.id, exerciseId)
        database.trainingLogQueries.zeroFieldsForExercise(
            keepWeight = newType.hasWeight,
            keepReps = newType.hasReps,
            keepDistance = newType.hasDistance,
            keepTime = newType.hasTime,
            exerciseId = exerciseId,
        )
        database.routineQueries.zeroSetFieldsForExercise(
            keepWeight = newType.hasWeight,
            keepReps = newType.hasReps,
            keepDistance = newType.hasDistance,
            keepTime = newType.hasTime,
            exerciseId = exerciseId,
        )
        database.goalQueries.selectForExercise(exerciseId).executeAsList()
            .filterNot { newType.supports(GoalType.fromId(it.type_id)) }
            .forEach { database.goalQueries.deleteById(it._id) }
        removeInvalidGraphFavourites(exerciseId, newType)
        val defaultGraph = exercise.default_graph_id?.let { GraphType.fromId(it) }
        if (defaultGraph != null && !newType.supports(defaultGraph)) {
            database.exerciseQueries.updateDefaultGraph(null, exerciseId)
        }
        records.afterExercisesChanged(setOf(exerciseId))
    }

    private fun removeInvalidGraphFavourites(exerciseId: Long, newType: ExerciseType) {
        val favourites = database.exerciseGraphFavouriteQueries
        favourites.selectGroupsWithExercise(exerciseId).executeAsList().groupBy { it.group_id }
            .filter { (_, rows) ->
                val graph = GraphType.fromId(rows.first().graph_type_id)
                val othersOfAnotherType = rows.any { row ->
                    row.exercise_id != exerciseId && typeOf(row.exercise_id) != newType
                }
                !newType.supports(graph) || othersOfAnotherType
            }
            .keys.forEach { favourites.deleteGroup(it) }
    }

    private fun typeOf(exerciseId: Long): ExerciseType =
        ExerciseType.fromId(database.exerciseQueries.selectById(exerciseId).executeAsOne().exercise_type_id)
}
