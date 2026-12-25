package app.liftmatrix.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.format.Timestamps
import app.liftmatrix.core.model.CommentOwnerType
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/**
 * Set comments and workout comments (Detail §4.4, data-model.md Comment and WorkoutComment).
 *
 * - One comment per set, stamped `yyyy-MM-dd HH:mm:ss` local time. Saving again updates it. Deleting a set deletes
 *   its comment (TrainingLogRepository).
 * - One workout comment per date: saving inserts or replaces that date's row.
 * - Text is trimmed; empty text is refused (the dialog says so) and nothing is written.
 */
class CommentRepository(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val clock: Clock,
) {
    private val comments get() = database.commentQueries
    private val workoutComments get() = database.workoutCommentQueries

    fun setComment(setId: Long): String? =
        comments.selectForOwner(CommentOwnerType.SET, setId).executeAsOneOrNull()?.comment

    /** Returns false, writing nothing, when [text] is blank. */
    fun saveSetComment(setId: Long, text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val stamp = Timestamps.format(clock.now().toLocalDateTime(clock.timeZone()))
        transactions.write {
            val existing = comments.selectForOwner(CommentOwnerType.SET, setId).executeAsOneOrNull()
            if (existing == null) {
                comments.insert(stamp, CommentOwnerType.SET, setId, trimmed)
            } else {
                comments.updateText(comment = trimmed, date = stamp, id = existing._id)
            }
        }
        return true
    }

    fun deleteSetComment(setId: Long) {
        comments.deleteForOwner(CommentOwnerType.SET, setId)
    }

    /** Set id to comment, for every commented set on [date]: drives the filled comment icons. */
    fun setCommentsOnDate(date: LocalDate): Map<Long, String> =
        comments.selectSetCommentsOnDate(date.toString()).executeAsList().associate { it.owner_id to it.comment }

    /** [setCommentsOnDate], re-emitted whenever comments change. */
    fun observeSetCommentsOnDate(date: LocalDate): Flow<Map<Long, String>> =
        comments.selectSetCommentsOnDate(date.toString()).asFlow().mapToList(Dispatchers.IO)
            .map { rows -> rows.associate { it.owner_id to it.comment } }

    /** Set id to comment for every commented set of one exercise, kept current: the History tab. */
    fun observeSetCommentsForExercise(exerciseId: Long): Flow<Map<Long, String>> =
        comments.selectSetCommentsForExercise(exerciseId).asFlow().mapToList(Dispatchers.IO)
            .map { rows -> rows.associate { it.owner_id to it.comment } }

    fun workoutComment(date: LocalDate): String? =
        workoutComments.selectForDate(date.toString()).executeAsOneOrNull()?.comment

    /** [workoutComment], re-emitted whenever workout comments change. */
    fun observeWorkoutComment(date: LocalDate): Flow<String?> =
        workoutComments.selectForDate(date.toString()).asFlow().mapToOneOrNull(Dispatchers.IO).map { it?.comment }

    /** Returns false, writing nothing, when [text] is blank. */
    fun saveWorkoutComment(date: LocalDate, text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        workoutComments.upsert(date.toString(), trimmed)
        return true
    }

    fun deleteWorkoutComment(date: LocalDate) {
        workoutComments.deleteForDate(date.toString())
    }
}
