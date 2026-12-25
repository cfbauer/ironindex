package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.LAST_WEEK
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.TODAY
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** History tab Copy set(s) (Detail §5) and the Next Exercise prompt (Detail §4.2, FR-015). */
class CopyAndNextExerciseTest {
    private val f = LoggingFixture()

    @Test
    fun copyCreatesPendingSetsOnTheViewedDate() {
        val a = f.log(Seeded.BENCH, LAST_WEEK, 100.0, 5)
        val b = f.log(Seeded.BENCH, LAST_WEEK, 105.0, 3)
        f.database.trainingLogQueries.updatePersonalRecord(true, b)

        f.lifecycle.copyAsPending(listOf(a, b), TODAY)

        val copied = f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY)
        assertEquals(listOf(SetValues(100.0, 5), SetValues(105.0, 3)), copied.map { it.values })
        assertTrue(copied.all { it.isPending && it.timerAutoStart && !it.isComplete && !it.isPersonalRecord })
        assertEquals(2, f.trainingLog.exerciseDaySets(Seeded.BENCH, LAST_WEEK).size, "the source is untouched")
    }

    @Test
    fun copyIsAtomic() {
        val a = f.log(Seeded.BENCH, LAST_WEEK, 100.0, 5)
        val b = f.log(Seeded.BENCH, LAST_WEEK, 105.0, 3)
        f.harness.assertAtomic { f.lifecycle.copyAsPending(listOf(a, b), TODAY) }
    }

    @Test
    fun anExerciseIsDoneWhenEverySetIsCompleteWithMarkSetsComplete() {
        val a = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val b = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.trainingLog.setComplete(a, true)
        assertFalse(NextExercise.isDone(f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY), markSetsComplete = true))
        f.trainingLog.setComplete(b, true)
        assertTrue(NextExercise.isDone(f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY), markSetsComplete = true))
    }

    @Test
    fun withOnlyAutoSelectItIsDoneWhenNoneArePending() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val pending = f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)
        assertFalse(NextExercise.isDone(f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY), markSetsComplete = false))
        f.lifecycle.save(Seeded.BENCH, ExerciseType.WEIGHT_AND_REPS, TODAY, SetValues(100.0, 5))
        assertFalse(f.trainingLog.setById(pending)!!.isPending)
        assertTrue(NextExercise.isDone(f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY), markSetsComplete = false))
    }

    @Test
    fun offersTheNextUnfinishedExerciseAfterTheCurrentWrapping() {
        f.log(Seeded.SQUAT, TODAY, 140.0, 3, pending = true) // first, unfinished
        f.log(Seeded.BENCH, TODAY, 100.0, 5) // current
        f.log(Seeded.PUSHDOWN, TODAY, 25.0, 12) // after current, not complete
        val day = f.trainingLog.daySets(TODAY)

        assertEquals(Seeded.PUSHDOWN, NextExercise.next(day, Seeded.BENCH, markSetsComplete = true))
        f.trainingLog.daySets(TODAY)
            .filter { it.exerciseId == Seeded.PUSHDOWN }
            .forEach { f.trainingLog.setComplete(it.id, true) }
        val wrapped = NextExercise.next(f.trainingLog.daySets(TODAY), Seeded.BENCH, markSetsComplete = true)
        assertEquals(Seeded.SQUAT, wrapped, "wraps")
    }

    @Test
    fun noOfferWhenEverythingElseIsFinished() {
        val bench = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.trainingLog.setComplete(bench, true)
        assertNull(NextExercise.next(f.trainingLog.daySets(TODAY), Seeded.BENCH, markSetsComplete = true))
    }
}
