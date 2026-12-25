package app.liftmatrix.core.domain.history

import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.format.Timestamps
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** The move confirmation's checkboxes; both start ticked and are not remembered (Detail §7). */
data class MoveOptions(val workoutComment: Boolean = true, val workoutTime: Boolean = true)

/** Which checkboxes the move confirmation shows: the source day has the item and every set is moving off it. */
data class MoveOffer(val workoutComment: Boolean, val workoutTime: Boolean)

/**
 * Move workout (Detail §7, FR-051): the chosen sets of one date get another date, in one transaction. Each set keeps
 * its id, so its comment and its place in creation order come with it; on a date that already has sets, moved sets
 * interleave by id (Detail §4.3). The moved exercises' records are then recomputed.
 *
 * The workout comment and time move only when no sets at all remain on the source date (pending and all-zero rows
 * count as remaining) and the matching [MoveOptions] box is ticked. They replace any on the target date; the time keeps
 * its clock times and duration on the new date. Otherwise they stay on the source date.
 */
class MoveWorkout(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    private val log get() = database.trainingLogQueries

    /** What the confirmation should offer for moving [setIds] off [from]. */
    fun offer(from: LocalDate, setIds: Collection<Long>): MoveOffer {
        val chosen = setIds.toSet()
        val date = from.toString()
        val day = log.selectDay(date).executeAsList()
        val emptiesDay = day.isNotEmpty() && day.all { it._id in chosen }
        val hasComment = database.workoutCommentQueries.selectForDate(date).executeAsOneOrNull() != null
        val hasTime = database.workoutTimeQueries.selectForDate(date).executeAsOneOrNull() != null
        return MoveOffer(workoutComment = emptiesDay && hasComment, workoutTime = emptiesDay && hasTime)
    }

    /** Moves the sets among [setIds] that are on [from] to [to]. Nothing happens when the dates are the same. */
    fun move(from: LocalDate, to: LocalDate, setIds: Collection<Long>, options: MoveOptions) {
        if (from == to) return
        transactions.write {
            val chosen = setIds.toSet()
            val sets = log.selectDay(from.toString()).executeAsList().map { it.toModel() }.filter { it.id in chosen }
            if (sets.isEmpty()) return@write
            sets.forEach { log.updateDate(to.toString(), it.id) }
            if (log.countOnDate(from.toString()).executeAsOne() == 0L) {
                if (options.workoutComment) moveWorkoutComment(from, to)
                if (options.workoutTime) moveWorkoutTime(from, to)
            }
            records.afterExercisesChanged(sets.map { it.exerciseId }.toSet())
        }
    }

    private fun moveWorkoutComment(from: LocalDate, to: LocalDate) {
        val comments = database.workoutCommentQueries
        comments.selectForDate(from.toString()).executeAsOneOrNull()?.let {
            comments.upsert(to.toString(), it.comment)
            comments.deleteForDate(from.toString())
        }
    }

    private fun moveWorkoutTime(from: LocalDate, to: LocalDate) {
        val times = database.workoutTimeQueries
        val days = from.daysUntil(to)
        times.selectForDate(from.toString()).executeAsOneOrNull()?.let {
            val start = Timestamps.shiftDays(it.start_date_time, days)
            times.upsert(to.toString(), start, Timestamps.shiftDays(it.end_date_time, days))
            times.deleteForDate(from.toString())
        }
    }
}
