package app.liftmatrix.core.domain.history

import app.liftmatrix.core.domain.history.HistoryFixture.Companion.BENCH
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.PLANK
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.SQUAT
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.day
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.stamps
import app.liftmatrix.core.model.SetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Copy workout (Detail §7, FR-051, US4 scenario 1). */
class CopyWorkoutTest {
    private val f = HistoryFixture()
    private val source = day(11, 20)
    private val target = day(11, 28)

    @Test
    fun copiedSetsArePendingAndPlannedToStartTheTimer() {
        val a = f.log(BENCH, source, 100.0, 5)
        val b = f.log(BENCH, source, 105.0, 3)
        f.markRecord(b)

        f.copy.copy(source, target, listOf(a, b), CopyOptions())

        val copied = f.day(target)
        assertEquals(listOf(SetValues(100.0, 5), SetValues(105.0, 3)), copied.map { it.values })
        assertTrue(copied.all { it.isPending && it.timerAutoStart && !it.isComplete && !it.isPersonalRecord })
        assertTrue(copied.all { it.routineSetId == null })
        assertEquals(2, f.day(source).size, "the source is untouched")
        assertTrue(f.trainingLog.setById(b)!!.isPersonalRecord, "the source keeps its record")
    }

    @Test
    fun copiedSetsAreAppendedAfterTheTargetsSetsInTheSourceOrder() {
        val existing = f.log(SQUAT, target, 140.0, 5)
        val squat = f.log(SQUAT, source, 120.0, 5)
        val bench = f.log(BENCH, source, 100.0, 5)
        val squat2 = f.log(SQUAT, source, 125.0, 5)

        // Passed out of order: the copy follows the source day's order (exercise position, then set).
        val ids = f.copy.copy(source, target, listOf(bench, squat2, squat), CopyOptions())

        val day = f.day(target)
        assertEquals(existing, day.first().id)
        assertEquals(ids, day.drop(1).map { it.id }, "new rows follow the existing ones")
        assertEquals(
            listOf(SQUAT to 140.0, SQUAT to 120.0, SQUAT to 125.0, BENCH to 100.0),
            day.map { it.exerciseId to it.values.metricWeight },
        )
    }

    @Test
    fun onlyTheChosenSetsOfTheSourceDateAreCopied() {
        val chosen = f.log(BENCH, source, 100.0, 5)
        f.log(BENCH, source, 105.0, 3)
        val otherDay = f.log(BENCH, day(11, 21), 110.0, 1)

        f.copy.copy(source, target, listOf(chosen, otherDay, 9_999), CopyOptions())

        assertEquals(listOf(SetValues(100.0, 5)), f.day(target).map { it.values })
    }

    @Test
    fun setCommentsAreCopiedOnlyWhenChosen() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.setComment(set, "Paused")

        val without = f.copy.copy(source, target, listOf(set), CopyOptions()).single()
        val with = f.copy.copy(source, target, listOf(set), CopyOptions(setComments = true)).single()

        assertNull(f.comments.setComment(without))
        assertEquals("Paused", f.comments.setComment(with))
        assertEquals("Paused", f.comments.setComment(set), "the source keeps its comment")
        f.assertNoOrphans()
    }

    @Test
    fun theWorkoutCommentIsCopiedOnlyWhenChosenAndReplacesTheTargets() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutComment(source, "Felt strong")
        f.workoutComment(target, "Old note")

        f.copy.copy(source, target, listOf(set), CopyOptions())
        assertEquals("Old note", f.comments.workoutComment(target))

        f.copy.copy(source, target, listOf(set), CopyOptions(workoutComment = true))
        assertEquals("Felt strong", f.comments.workoutComment(target))
        assertEquals("Felt strong", f.comments.workoutComment(source))
        assertEquals(1, f.database.workoutCommentQueries.datesWithComment().executeAsList().count { it == "$target" })
    }

    @Test
    fun aMissingSourceCommentLeavesTheTargetsComment() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutComment(target, "Keep me")
        f.copy.copy(source, target, listOf(set), CopyOptions(workoutComment = true, workoutTime = true))
        assertEquals("Keep me", f.comments.workoutComment(target))
    }

    @Test
    fun theWorkoutTimeIsCopiedOnlyWhenChosenAndReplacesTheTargets() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutTime(source, "18:00", "19:10")
        f.workoutTime(target, "07:00", "07:45")

        f.copy.copy(source, target, listOf(set), CopyOptions())
        assertEquals(stamps(target, "07:00", "07:45"), f.timeOn(target))

        f.copy.copy(source, target, listOf(set), CopyOptions(workoutTime = true))
        assertEquals(stamps(target, "18:00", "19:10"), f.timeOn(target), "same clock times on the new date")
        assertEquals(stamps(source, "18:00", "19:10"), f.timeOn(source))
    }

    @Test
    fun aWorkoutTimePastMidnightKeepsItsDurationOnTheNewDate() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.database.workoutTimeQueries.upsert(source.toString(), "2026-11-20 23:30:00", "2026-11-21 00:40:00")
        f.copy.copy(source, target, listOf(set), CopyOptions(workoutTime = true))
        assertEquals("2026-11-28 23:30:00" to "2026-11-29 00:40:00", f.timeOn(target))
    }

    @Test
    fun copiedSetsNeverTakeARecordAndTheTargetsRecordsAreRecomputed() {
        val set = f.log(PLANK, source, seconds = 120)
        val logged = f.log(PLANK, target, seconds = 60)
        f.markRecord(logged)
        f.markRecord(set)

        f.copy.copy(source, target, listOf(set), CopyOptions())

        assertTrue(f.day(target).none { it.isPending && it.isPersonalRecord })
        assertEquals(setOf(set), f.day(source).plus(f.day(target)).filter { it.isPersonalRecord }.map { it.id }.toSet())
    }

    @Test
    fun copyingIsAtomic() {
        val a = f.log(BENCH, source, 100.0, 5)
        val b = f.log(SQUAT, source, 140.0, 5)
        f.setComment(a, "Paused")
        f.workoutComment(source, "Felt strong")
        f.workoutTime(source, "18:00", "19:10")
        val all = CopyOptions(setComments = true, workoutComment = true, workoutTime = true)

        f.harness.assertAtomic { f.copy.copy(source, target, listOf(a, b), all) }

        assertEquals(2, f.day(target).size)
        assertFalse(f.comments.workoutComment(target).isNullOrEmpty())
    }
}
