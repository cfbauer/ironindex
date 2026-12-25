package app.liftmatrix.core.domain.history

import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.format.Timestamps
import app.liftmatrix.core.model.CommentOwnerType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** What a copy brings besides the sets (Detail §7). All off by default; the confirmation remembers them. */
data class CopyOptions(
    val setComments: Boolean = false,
    val workoutComment: Boolean = false,
    val workoutTime: Boolean = false,
)

/**
 * Copy workout (Detail §7, FR-051): the chosen sets of one date become planned sets on another, in one transaction.
 *
 * New rows are appended to the target date in the source day's order (exercise position, then set), as pending sets
 * that start the rest timer when logged: `is_pending_update = 1`, `timer_auto_start = 1`, not complete, not a
 * personal record, and not tied to a routine (Detail §4.2). The copied exercises' records are then recomputed. With
 * the options, set comments are copied to the new sets, and the workout comment and time replace the target's; the
 * time keeps its clock times and duration on the new date.
 */
class CopyWorkout(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    private val log get() = database.trainingLogQueries

    /** Copies the sets among [setIds] that are on [from]; returns the new sets' ids in order. */
    fun copy(from: LocalDate, to: LocalDate, setIds: Collection<Long>, options: CopyOptions): List<Long> =
        transactions.write {
            val chosen = setIds.toSet()
            val sets = log.selectDay(from.toString()).executeAsList().map { it.toModel() }.filter { it.id in chosen }
            val copies = sets.map { set -> set to insertPending(set, to) }
            if (options.setComments) copies.forEach { (set, copy) -> copySetComment(set.id, copy) }
            if (options.workoutComment) copyWorkoutComment(from, to)
            if (options.workoutTime) copyWorkoutTime(from, to)
            if (sets.isNotEmpty()) records.afterExercisesChanged(sets.map { it.exerciseId }.toSet())
            copies.map { it.second }
        }

    private fun insertPending(set: LoggedSet, date: LocalDate): Long {
        val values = set.values
        log.insert(
            exercise_id = set.exerciseId,
            date = date.toString(),
            metric_weight = values.metricWeight,
            reps = values.reps,
            unit = values.distanceUnit.id,
            distance = values.distance,
            duration_seconds = values.durationSeconds,
            routine_section_exercise_set_id = null,
            timer_auto_start = true,
            is_personal_record = false,
            is_complete = false,
            is_pending_update = true,
        )
        return log.lastInsertedId().executeAsOne()
    }

    private fun copySetComment(fromSetId: Long, toSetId: Long) {
        val comments = database.commentQueries
        comments.selectForOwner(CommentOwnerType.SET, fromSetId).executeAsOneOrNull()?.let {
            comments.insert(it.date, CommentOwnerType.SET, toSetId, it.comment)
        }
    }

    private fun copyWorkoutComment(from: LocalDate, to: LocalDate) {
        val comments = database.workoutCommentQueries
        comments.selectForDate(from.toString()).executeAsOneOrNull()?.let { comments.upsert(to.toString(), it.comment) }
    }

    private fun copyWorkoutTime(from: LocalDate, to: LocalDate) {
        val times = database.workoutTimeQueries
        val days = from.daysUntil(to)
        times.selectForDate(from.toString()).executeAsOneOrNull()?.let {
            val start = Timestamps.shiftDays(it.start_date_time, days)
            times.upsert(to.toString(), start, Timestamps.shiftDays(it.end_date_time, days))
        }
    }
}
