package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.model.CommentOwnerType
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.datetime.LocalDate

/**
 * Reordering a day (Detail §4.3, FR-013). There is no sort column: an exercise's position is the minimum id of its
 * sets, and sets are ordered by id. Both operations are atomic (Constitution II).
 */
class Ordering(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    private val log get() = database.trainingLogQueries
    private val comments get() = database.commentQueries

    /**
     * Puts the day's exercises in [exerciseOrder] (every exercise on [date], each once). Deletes all of the date's
     * rows and re-inserts them in the new order, each exercise's sets in their current order, so every row gets a new
     * id. Set comments are re-pointed to the new ids; every other column is kept.
     */
    fun reorderExercises(date: LocalDate, exerciseOrder: List<Long>) {
        transactions.write {
            val day = log.selectDay(date.toString()).executeAsList()
            val onDay = day.map { it.exercise_id }.distinct()
            require(exerciseOrder.size == onDay.size && exerciseOrder.toSet() == onDay.toSet()) {
                "The new order must list every exercise on $date exactly once"
            }
            log.deleteDay(date.toString())
            exerciseOrder.forEach { exerciseId ->
                day.filter { it.exercise_id == exerciseId }.sortedBy { it._id }.forEach { row ->
                    log.insert(
                        exercise_id = row.exercise_id,
                        date = row.date,
                        metric_weight = row.metric_weight,
                        reps = row.reps,
                        unit = row.unit,
                        distance = row.distance,
                        duration_seconds = row.duration_seconds,
                        routine_section_exercise_set_id = row.routine_section_exercise_set_id,
                        timer_auto_start = row.timer_auto_start,
                        is_personal_record = row.is_personal_record,
                        is_complete = row.is_complete,
                        is_pending_update = row.is_pending_update,
                    )
                    val newId = log.lastInsertedId().executeAsOne()
                    // Ids are never reused, so an old id can't collide with a new one.
                    comments.repoint(newOwnerId = newId, ownerTypeId = CommentOwnerType.SET, oldOwnerId = row._id)
                }
            }
        }
    }

    /**
     * Puts one exercise's sets on [date] in [setOrder] (exactly those set ids). The rows keep their ids in ascending
     * order and each takes the content of the set now in its position; comments follow their content. PR flags are
     * recomputed because their order changed.
     */
    fun reorderSets(exerciseId: Long, date: LocalDate, setOrder: List<Long>) {
        transactions.write {
            val sets = log.selectExerciseDay(exerciseId, date.toString()).executeAsList().map { it.toModel() }
            require(setOrder.size == sets.size && setOrder.toSet() == sets.map { it.id }.toSet()) {
                "The new order must list every set of exercise $exerciseId on $date exactly once"
            }
            val byId = sets.associateBy { it.id }
            val slots = sets.map { it.id }.sorted()
            // Park comments on negative ids first so swapping two sets' comments can't collide.
            sets.forEach {
                comments.repoint(newOwnerId = -it.id, ownerTypeId = CommentOwnerType.SET, oldOwnerId = it.id)
            }
            slots.zip(setOrder).forEach { (slot, contentId) ->
                val content = byId.getValue(contentId)
                log.overwriteContent(
                    metricWeight = content.values.metricWeight,
                    reps = content.values.reps,
                    unit = content.values.distanceUnit.id,
                    distance = content.values.distance,
                    durationSeconds = content.values.durationSeconds,
                    routineSetId = content.routineSetId,
                    timerAutoStart = content.timerAutoStart,
                    isPersonalRecord = content.isPersonalRecord,
                    isComplete = content.isComplete,
                    isPendingUpdate = content.isPending,
                    id = slot,
                )
                comments.repoint(newOwnerId = slot, ownerTypeId = CommentOwnerType.SET, oldOwnerId = -contentId)
            }
            records.afterExercisesChanged(setOf(exerciseId))
        }
    }
}
