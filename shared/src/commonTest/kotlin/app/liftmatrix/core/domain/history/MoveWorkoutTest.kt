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

/** Move workout (Detail §7, FR-051, US4 scenario 2). */
class MoveWorkoutTest {
    private val f = HistoryFixture()
    private val source = day(11, 20)
    private val target = day(11, 28)

    @Test
    fun movedSetsKeepTheirIdsAndCommentsAndGetTheNewDate() {
        val a = f.log(BENCH, source, 100.0, 5)
        val b = f.log(BENCH, source, 105.0, 3)
        f.setComment(a, "Paused")

        f.move.move(source, target, listOf(a, b), MoveOptions())

        assertTrue(f.day(source).isEmpty())
        assertEquals(listOf(a, b), f.day(target).map { it.id })
        assertEquals("Paused", f.comments.setComment(a))
        f.assertNoOrphans()
    }

    @Test
    fun movedSetsInterleaveWithTheTargetsByCreationOrder() {
        val moved = f.log(BENCH, source, 100.0, 5)
        val existing = f.log(BENCH, target, 80.0, 5)
        f.move.move(source, target, listOf(moved), MoveOptions())
        assertEquals(listOf(moved, existing), f.day(target).map { it.id })
    }

    @Test
    fun aFullMoveCarriesTheCommentAndTimeReplacingTheTargets() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutComment(source, "Felt strong")
        f.workoutTime(source, "18:00", "19:10")
        f.workoutComment(target, "Old note")
        f.workoutTime(target, "07:00", "07:45")
        assertEquals(MoveOffer(workoutComment = true, workoutTime = true), f.move.offer(source, listOf(set)))

        f.move.move(source, target, listOf(set), MoveOptions(workoutComment = true, workoutTime = true))

        assertEquals("Felt strong", f.comments.workoutComment(target))
        assertEquals(stamps(target, "18:00", "19:10"), f.timeOn(target), "same clock times on the new date")
        assertNull(f.comments.workoutComment(source))
        assertNull(f.timeOn(source))
    }

    @Test
    fun aFullMoveWithTheBoxesUntickedLeavesTheCommentAndTimeBehind() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutComment(source, "Felt strong")
        f.workoutTime(source, "18:00", "19:10")

        f.move.move(source, target, listOf(set), MoveOptions(workoutComment = false, workoutTime = false))

        assertEquals("Felt strong", f.comments.workoutComment(source))
        assertEquals(stamps(source, "18:00", "19:10"), f.timeOn(source))
        assertNull(f.comments.workoutComment(target))
        assertNull(f.timeOn(target))
    }

    @Test
    fun aPartialMoveLeavesTheCommentAndTimeOnTheSourceDate() {
        val moved = f.log(BENCH, source, 100.0, 5)
        f.log(SQUAT, source, 140.0, 5)
        f.workoutComment(source, "Felt strong")
        f.workoutTime(source, "18:00", "19:10")
        assertEquals(MoveOffer(workoutComment = false, workoutTime = false), f.move.offer(source, listOf(moved)))

        // Even if asked, nothing but the sets moves while sets remain on the source date.
        f.move.move(source, target, listOf(moved), MoveOptions(workoutComment = true, workoutTime = true))

        assertEquals(listOf(moved), f.day(target).map { it.id })
        assertEquals("Felt strong", f.comments.workoutComment(source))
        assertEquals(stamps(source, "18:00", "19:10"), f.timeOn(source))
        assertNull(f.comments.workoutComment(target))
    }

    @Test
    fun theOfferNamesOnlyWhatTheSourceDayHas() {
        val set = f.log(BENCH, source, 100.0, 5)
        assertEquals(MoveOffer(workoutComment = false, workoutTime = false), f.move.offer(source, listOf(set)))
        f.workoutTime(source, "18:00", "19:10")
        assertEquals(MoveOffer(workoutComment = false, workoutTime = true), f.move.offer(source, listOf(set)))
    }

    @Test
    fun aMissingSourceCommentLeavesTheTargetsComment() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutComment(target, "Keep me")
        f.move.move(source, target, listOf(set), MoveOptions(workoutComment = true, workoutTime = true))
        assertEquals("Keep me", f.comments.workoutComment(target))
    }

    @Test
    fun onlyTheChosenSetsOfTheSourceDateMove() {
        val chosen = f.log(BENCH, source, 100.0, 5)
        val elsewhere = f.log(BENCH, day(11, 21), 105.0, 3)
        f.move.move(source, target, listOf(chosen, elsewhere, 9_999), MoveOptions())
        assertEquals(listOf(chosen), f.day(target).map { it.id })
        assertEquals(day(11, 21), f.trainingLog.setById(elsewhere)!!.date)
    }

    @Test
    fun movingToTheSameDateChangesNothing() {
        val set = f.log(BENCH, source, 100.0, 5)
        f.workoutComment(source, "Felt strong")
        val before = f.harness.snapshot()
        f.move.move(source, source, listOf(set), MoveOptions())
        assertEquals(before, f.harness.snapshot())
    }

    @Test
    fun recordsAreRecomputedForTheMovedExercises() {
        // Equal sets: the earlier one is the record. Moving it after the other hands the record over.
        val first = f.log(BENCH, source, 100.0, 5)
        val second = f.log(BENCH, day(11, 24), 100.0, 5)
        f.markRecord(first)

        f.move.move(source, target, listOf(first), MoveOptions())

        assertFalse(f.trainingLog.setById(first)!!.isPersonalRecord)
        assertTrue(f.trainingLog.setById(second)!!.isPersonalRecord)
    }

    @Test
    fun movingIsAtomic() {
        val a = f.log(BENCH, source, 100.0, 5)
        val b = f.log(SQUAT, source, 140.0, 5)
        f.markRecord(a)
        f.workoutComment(source, "Felt strong")
        f.workoutTime(source, "18:00", "19:10")
        f.workoutComment(target, "Old note")

        f.harness.assertAtomic {
            f.move.move(source, target, listOf(a, b), MoveOptions(workoutComment = true, workoutTime = true))
        }

        assertEquals(listOf(a, b), f.day(target).map { it.id })
        assertEquals("Felt strong", f.comments.workoutComment(target))
    }
}
