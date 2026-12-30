package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.model.CommentOwnerType
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.datetime.LocalDate

/**
 * Home's day-summary actions on selected exercises (Detail §14.1). Each runs in one transaction with its
 * personal-record recompute. Reorder is in [Ordering].
 */
class DayActions(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    private val log get() = database.trainingLogQueries

    /** Deletes every set of [exerciseIds] on [date], with their comments. Other dates are untouched. */
    fun deleteExercisesFromDay(date: LocalDate, exerciseIds: Set<Long>) {
        transactions.write {
            exerciseIds.forEach { exerciseId ->
                log.selectExerciseDay(exerciseId, date.toString()).executeAsList().forEach {
                    database.commentQueries.deleteForOwner(CommentOwnerType.SET, it._id)
                }
                log.deleteExerciseOnDate(exerciseId, date.toString())
            }
            records.afterExercisesChanged(exerciseIds)
        }
    }

    /**
     * Moves the chosen sets of [fromExerciseId] on [date] to [toExerciseId]. Each set keeps its id (so its comment and
     * position stay), loses the fields [toType] doesn't have, and loses its PR flag; both exercises' records are then
     * recomputed. Ids that aren't sets of [fromExerciseId] on [date] are ignored.
     */
    @Suppress("LongParameterList")
    fun replaceExercise(
        date: LocalDate,
        fromExerciseId: Long,
        toExerciseId: Long,
        toType: ExerciseType,
        setIds: List<Long>,
    ) {
        transactions.write {
            val chosen = setIds.toSet()
            log.selectExerciseDay(fromExerciseId, date.toString()).executeAsList()
                .map { it.toModel() }
                .filter { it.id in chosen }
                .forEach { set ->
                    val values = set.values.keepingFieldsOf(toType)
                    log.replaceExercise(
                        exerciseId = toExerciseId,
                        metricWeight = values.metricWeight,
                        reps = values.reps,
                        distance = values.distance,
                        durationSeconds = values.durationSeconds,
                        id = set.id,
                    )
                }
            records.afterExercisesChanged(setOf(fromExerciseId, toExerciseId))
        }
    }
}
