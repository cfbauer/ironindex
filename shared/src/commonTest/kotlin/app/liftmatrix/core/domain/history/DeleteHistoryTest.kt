package app.liftmatrix.core.domain.history

import app.liftmatrix.core.domain.history.HistoryFixture.Companion.BENCH
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.SQUAT
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.day
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.stamps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Delete Workout History (Detail §7, FR-052, US4 scenario 4): date range × exercises, comment and time rule. */
class DeleteHistoryTest {
    private val f = HistoryFixture()
    private val before = day(11, 1)
    private val start = day(11, 10)
    private val inside = day(11, 15)
    private val end = day(11, 20)
    private val after = day(11, 25)

    // Preview (Settings › Delete Workout History shows what a delete would remove)

    @Test
    fun thePreviewCountsTheSetsAndEveryDateTheDeleteWouldTouch() {
        f.log(BENCH, before, 100.0, 5)
        f.log(BENCH, start, 100.0, 5)
        f.log(SQUAT, start, 140.0, 5)
        f.log(SQUAT, end, 140.0, 5, pending = true)
        f.workoutComment(inside, "Rest day")
        f.workoutTime(end, "18:00", "19:00")

        assertEquals(DeletePreview(sets = 3, dates = 3), f.deleteHistory.preview(DateRange(start, end), null))
        assertEquals(
            DeletePreview(sets = 2, dates = 2),
            f.deleteHistory.preview(DateRange(start, end), setOf(SQUAT)),
            "with chosen exercises, a comment-only date isn't touched",
        )
        assertEquals(DeletePreview(sets = 0, dates = 0), f.deleteHistory.preview(DateRange(start, end), emptySet()))
        assertEquals(4L, f.database.trainingLogQueries.countAll().executeAsOne(), "a preview deletes nothing")
    }

    @Test
    fun everythingForAllExercisesRemovesEverySetCommentAndTime() {
        val set = f.log(BENCH, before, 100.0, 5)
        f.setComment(set, "Paused")
        f.log(SQUAT, after, 140.0, 5)
        f.workoutComment(before, "Felt strong")
        f.workoutTime(after, "18:00", "19:00")
        f.workoutComment(inside, "Rest day") // a date with only a comment

        val result = f.deleteHistory.delete(DateRange.ALL, exerciseIds = null)

        assertEquals(2, result.deletedSets)
        assertEquals(0L, f.database.trainingLogQueries.countAll().executeAsOne())
        assertTrue(f.database.workoutCommentQueries.datesWithComment().executeAsList().isEmpty())
        assertTrue(f.database.workoutTimeQueries.datesWithTime().executeAsList().isEmpty())
        f.assertNoOrphans()
    }

    @Test
    fun aRangeForAllExercisesRemovesThoseDatesSetsCommentsAndTimesOnly() {
        // US4 scenario 4.
        val kept = listOf(f.log(BENCH, before, 100.0, 5), f.log(BENCH, after, 100.0, 5))
        val gone = f.log(BENCH, start, 100.0, 5)
        f.log(SQUAT, end, 140.0, 5)
        f.setComment(gone, "Paused")
        listOf(before, start, inside, end, after).forEach { f.workoutComment(it, "Note $it") }
        listOf(start, after).forEach { f.workoutTime(it, "18:00", "19:00") }

        f.deleteHistory.delete(DateRange(start, end), exerciseIds = null)

        assertEquals(kept, f.trainingLog.daySets(before).map { it.id } + f.trainingLog.daySets(after).map { it.id })
        assertTrue(f.day(start).isEmpty() && f.day(end).isEmpty())
        assertEquals(
            listOf(before.toString(), after.toString()),
            f.database.workoutCommentQueries.datesWithComment().executeAsList(),
            "the range is inclusive, and a comment-only date inside it goes too",
        )
        assertEquals(listOf(after.toString()), f.database.workoutTimeQueries.datesWithTime().executeAsList())
        f.assertNoOrphans()
    }

    @Test
    fun chosenExercisesLeaveOtherExercisesAndTheDaysCommentAndTime() {
        val bench = f.log(BENCH, inside, 100.0, 5)
        val squat = f.log(SQUAT, inside, 140.0, 5)
        f.setComment(bench, "Paused")
        f.workoutComment(inside, "Felt strong")
        f.workoutTime(inside, "18:00", "19:00")

        f.deleteHistory.delete(DateRange(start, end), exerciseIds = setOf(BENCH))

        assertEquals(listOf(squat), f.day(inside).map { it.id })
        assertEquals("Felt strong", f.comments.workoutComment(inside))
        assertEquals(stamps(inside, "18:00", "19:00"), f.timeOn(inside))
        f.assertNoOrphans()
    }

    @Test
    fun chosenExercisesRemoveTheCommentAndTimeOfADayLeftEmpty() {
        f.log(BENCH, inside, 100.0, 5)
        f.workoutComment(inside, "Felt strong")
        f.workoutTime(inside, "18:00", "19:00")
        f.workoutComment(end, "Only a comment") // no sets were deleted here, so it stays

        f.deleteHistory.delete(DateRange(start, end), exerciseIds = setOf(BENCH))

        assertNull(f.comments.workoutComment(inside))
        assertNull(f.timeOn(inside))
        assertEquals("Only a comment", f.comments.workoutComment(end))
    }

    @Test
    fun chosenExercisesOverAllDatesKeepOtherExercises() {
        f.log(BENCH, before, 100.0, 5)
        f.log(BENCH, after, 100.0, 5)
        val squat = f.log(SQUAT, after, 140.0, 5)
        f.workoutComment(before, "Bench day")
        f.workoutComment(after, "Mixed day")

        val result = f.deleteHistory.delete(DateRange.ALL, exerciseIds = setOf(BENCH))

        assertEquals(2, result.deletedSets)
        assertEquals(listOf(squat), f.day(after).map { it.id })
        assertNull(f.comments.workoutComment(before), "no sets remain on that date")
        assertEquals("Mixed day", f.comments.workoutComment(after))
    }

    @Test
    fun pendingSetsCountAsSetsThatRemain() {
        f.log(BENCH, inside, 100.0, 5)
        f.log(SQUAT, inside, 140.0, 5, pending = true)
        f.workoutComment(inside, "Felt strong")
        f.deleteHistory.delete(DateRange(start, end), exerciseIds = setOf(BENCH))
        assertEquals("Felt strong", f.comments.workoutComment(inside))
    }

    @Test
    fun deletingARecordRecomputesTheExerciseAndSaysSo() {
        val older = f.log(BENCH, before, 100.0, 5)
        val record = f.log(BENCH, inside, 110.0, 5)
        f.markRecord(record)

        val result = f.deleteHistory.delete(DateRange(start, end), exerciseIds = null)

        assertTrue(result.removedRecords)
        assertTrue(f.trainingLog.setById(older)!!.isPersonalRecord)
    }

    @Test
    fun deletingNoRecordsSaysSo() {
        f.log(BENCH, inside, 100.0, 5)
        val result = f.deleteHistory.delete(DateRange(start, end), exerciseIds = null)
        assertFalse(result.removedRecords)
        assertEquals(1, result.deletedSets)
    }

    @Test
    fun noExercisesChosenDeletesNothing() {
        f.log(BENCH, inside, 100.0, 5)
        f.workoutComment(inside, "Felt strong")
        val before = f.harness.snapshot()
        assertEquals(0, f.deleteHistory.delete(DateRange.ALL, exerciseIds = emptySet()).deletedSets)
        assertEquals(before, f.harness.snapshot())
    }

    @Test
    fun manySetsAreDeletedInBatches() {
        // More rows than SQLite 3.22 allows as bound variables in one statement (999).
        repeat(1_200) { f.log(BENCH, inside, 100.0, 5) }
        f.log(SQUAT, inside, 140.0, 5)
        assertEquals(1_200, f.deleteHistory.delete(DateRange.ALL, exerciseIds = setOf(BENCH)).deletedSets)
        assertEquals(1, f.day(inside).size)
        f.assertNoOrphans()
    }

    @Test
    fun deletingIsAtomic() {
        val set = f.log(BENCH, inside, 100.0, 5)
        f.setComment(set, "Paused")
        f.markRecord(set)
        f.log(BENCH, before, 90.0, 5)
        f.workoutComment(inside, "Felt strong")
        f.workoutTime(inside, "18:00", "19:00")

        f.harness.assertAtomic { f.deleteHistory.delete(DateRange(start, end), exerciseIds = setOf(BENCH)) }

        assertTrue(f.day(inside).isEmpty())
        f.assertNoOrphans()
    }
}
