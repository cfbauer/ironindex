package app.liftmatrix.core.domain.records

import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.db.LiftMatrixDb

/**
 * The app's [PersonalRecordHook] (Detail §12, FR-030). Runs inside the caller's transaction, so flags commit with the
 * change. Does nothing while `track_personal_records` ([isTracking]) is off; turning it back on offers a full
 * recompute.
 *
 * A saved set is checked against the exercise's other sets ([PersonalRecords.detect]). A set that was already a record
 * is recomputed instead, since an edit may have lowered it and handed the record back to another set.
 */
class PersonalRecordTracker(
    private val database: LiftMatrixDb,
    private val recompute: Recompute,
    private val isTracking: () -> Boolean,
) : PersonalRecordHook {
    override fun afterSetSaved(set: LoggedSet) {
        if (!isTracking()) return
        if (set.isPersonalRecord) recompute.exercise(set.exerciseId) else detect(set)
    }

    override fun afterExercisesChanged(exerciseIds: Set<Long>) {
        if (!isTracking()) return
        exerciseIds.forEach(recompute::exercise)
    }

    private fun detect(set: LoggedSet) {
        val log = database.trainingLogQueries
        val type = database.exerciseQueries.selectById(set.exerciseId).executeAsOneOrNull()
            ?.let { ExerciseType.fromId(it.exercise_type_id) }
            ?: return
        val others = log.selectExerciseHistory(set.exerciseId).executeAsList().map { it.toModel() }
        val detection = PersonalRecords.detect(set, others, type)
        if (detection.isRecord) {
            log.updatePersonalRecord(true, set.id)
            detection.cleared.forEach { log.updatePersonalRecord(false, it) }
        }
    }
}
