package app.liftmatrix.core.domain.history

import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.datetime.LocalDate

/** Dates from [start] to [end], both included. */
data class DateRange(val start: LocalDate, val end: LocalDate) {
    companion object {
        /** Every date: the stored `yyyy-MM-dd` text of any date sorts between these. */
        val ALL = DateRange(LocalDate(1, 1, 1), LocalDate(9999, 12, 31))
    }
}

/**
 * What a history delete would remove: [sets] logged sets (planned ones included), on [dates] dates. A date counts when
 * it loses a set, or, when the delete covers every exercise, a workout comment or time.
 */
data class DeletePreview(val sets: Int, val dates: Int)

/** What a history delete removed. [removedRecords]: at least one deleted set was a personal record. */
data class DeleteHistoryResult(val deletedSets: Int, val removedRecords: Boolean)

/**
 * Settings › Delete Workout History (Detail §7, FR-052), in one transaction: the sets in [DateRange] of every exercise
 * or of the chosen ones, with their set comments. The workout comment and time of a date go too when the delete covers
 * every exercise (for every date in the range, even one with only a comment or time) or when no sets at all remain on
 * a date the delete took sets from. Exercises that lost a personal record are recomputed (FR-030).
 */
class DeleteHistory(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    private val log get() = database.trainingLogQueries

    /** What [delete] with the same arguments would remove, without removing anything. */
    fun preview(range: DateRange, exerciseIds: Set<Long>?): DeletePreview {
        val start = range.start.toString()
        val end = range.end.toString()
        val rows = log.selectInDateRange(start, end).executeAsList()
            .filter { exerciseIds == null || it.exercise_id in exerciseIds }
        val dates = rows.map { it.date }.toMutableSet()
        if (exerciseIds == null) {
            dates += database.workoutCommentQueries.datesWithCommentBetween(start, end).executeAsList()
            dates += database.workoutTimeQueries.datesWithTimeBetween(start, end).executeAsList()
        }
        return DeletePreview(sets = rows.size, dates = dates.size)
    }

    /** [exerciseIds] null is every exercise; an empty set deletes nothing. */
    fun delete(range: DateRange, exerciseIds: Set<Long>?): DeleteHistoryResult = transactions.write {
        val start = range.start.toString()
        val end = range.end.toString()
        val rows = log.selectInDateRange(start, end).executeAsList()
            .filter { exerciseIds == null || it.exercise_id in exerciseIds }

        rows.map { it._id }.chunked(MAX_VARIABLES).forEach { ids ->
            database.commentQueries.deleteSetCommentsForSets(ids)
            log.deleteByIds(ids)
        }
        if (exerciseIds == null) {
            database.workoutCommentQueries.deleteBetween(start, end)
            database.workoutTimeQueries.deleteBetween(start, end)
        } else {
            rows.map { it.date }.distinct()
                .filter { log.countOnDate(it).executeAsOne() == 0L }
                .forEach { date ->
                    database.workoutCommentQueries.deleteForDate(date)
                    database.workoutTimeQueries.deleteForDate(date)
                }
        }
        val lostRecords = rows.filter { it.is_personal_record }.map { it.exercise_id }.toSet()
        if (lostRecords.isNotEmpty()) records.afterExercisesChanged(lostRecords)
        DeleteHistoryResult(deletedSets = rows.size, removedRecords = lostRecords.isNotEmpty())
    }

    private companion object {
        /** Bound variables per statement: SQLite before 3.32 (Android 10 ships 3.22) allows 999. */
        const val MAX_VARIABLES = 500
    }
}
