package app.liftmatrix.core.data

import app.liftmatrix.core.domain.logging.LoggingFixture
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.TODAY
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.YESTERDAY
import app.liftmatrix.core.domain.logging.Seeded
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Set and workout comments (Detail §4.4, data-model.md Comment and WorkoutComment, US1 scenario 5). */
class CommentRepositoryTest {
    private val f = LoggingFixture()

    private fun commentRows(): Long = f.database.commentQueries.selectSetCommentsOnDate(TODAY.toString())
        .executeAsList().size.toLong()

    @Test
    fun oneCommentPerSetSavingAgainUpdatesIt() {
        val set = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        assertTrue(f.comments.saveSetComment(set, "Felt heavy"))
        assertTrue(f.comments.saveSetComment(set, "  Felt easy  "))
        assertEquals("Felt easy", f.comments.setComment(set), "text is trimmed")
        assertEquals(1L, commentRows())
    }

    @Test
    fun blankCommentsAreRefused() {
        val set = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        assertFalse(f.comments.saveSetComment(set, "   "))
        assertNull(f.comments.setComment(set))
    }

    @Test
    fun commentsAreStampedWithTheLocalTime() {
        f.clock.instant = LocalDateTime(2026, 11, 28, 18, 5, 9).toInstant(TimeZone.UTC)
        val set = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.comments.saveSetComment(set, "Stamped")
        val row = f.database.commentQueries.selectForOwner(1, set).executeAsOne()
        assertEquals("2026-11-28 18:05:09", row.date)
    }

    @Test
    fun deletingASetDeletesItsComment() {
        val keep = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val delete = f.log(Seeded.BENCH, TODAY, 105.0, 5)
        f.comments.saveSetComment(keep, "Keep")
        f.comments.saveSetComment(delete, "Delete")

        f.trainingLog.delete(delete)

        assertEquals(mapOf(keep to "Keep"), f.comments.setCommentsOnDate(TODAY))
        f.assertNoOrphans()
    }

    @Test
    fun deletingAnExerciseFromTheDayDeletesItsComments() {
        val bench = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val squat = f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        f.comments.saveSetComment(bench, "Bench")
        f.comments.saveSetComment(squat, "Squat")

        f.trainingLog.deleteExerciseOnDate(Seeded.BENCH, TODAY)

        assertEquals(mapOf(squat to "Squat"), f.comments.setCommentsOnDate(TODAY))
        f.assertNoOrphans()
    }

    @Test
    fun deletingASetCommentLeavesTheSet() {
        val set = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.comments.saveSetComment(set, "Gone soon")
        f.comments.deleteSetComment(set)
        assertNull(f.comments.setComment(set))
        assertEquals(1, f.trainingLog.daySets(TODAY).size)
    }

    @Test
    fun workoutCommentIsOneRowPerDate() {
        assertTrue(f.comments.saveWorkoutComment(TODAY, "Push day"))
        assertTrue(f.comments.saveWorkoutComment(TODAY, "Push day, deload"))
        f.comments.saveWorkoutComment(YESTERDAY, "Legs")

        assertEquals("Push day, deload", f.comments.workoutComment(TODAY))
        assertEquals("Legs", f.comments.workoutComment(YESTERDAY))
        assertEquals(
            listOf(YESTERDAY.toString(), TODAY.toString()),
            f.database.workoutCommentQueries.datesWithComment().executeAsList(),
        )

        assertFalse(f.comments.saveWorkoutComment(TODAY, " "), "blank workout comments are refused")
        f.comments.deleteWorkoutComment(TODAY)
        assertNull(f.comments.workoutComment(TODAY))
        assertEquals("Legs", f.comments.workoutComment(YESTERDAY))
    }
}
