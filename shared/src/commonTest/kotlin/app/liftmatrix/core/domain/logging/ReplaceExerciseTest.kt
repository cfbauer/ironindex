package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.TODAY
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.YESTERDAY
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Day-summary actions: replace exercise and delete from the day (Detail §14.1). */
class ReplaceExerciseTest {
    private val f = LoggingFixture()

    private fun markPersonalRecord(id: Long) = f.database.trainingLogQueries.updatePersonalRecord(true, id)

    private fun replace(to: Long, type: ExerciseType, sets: List<Long>) =
        f.dayActions.replaceExercise(TODAY, Seeded.BENCH, to, type, sets)

    @Test
    fun replacingKeepsIdsZeroesMissingFieldsAndClearsRecords() {
        val pr = f.log(Seeded.BENCH, TODAY, 100.0, 12)
        val moved = f.log(Seeded.BENCH, TODAY, 90.0, 10)
        val stays = f.log(Seeded.BENCH, TODAY, 80.0, 8)
        markPersonalRecord(pr)
        f.comments.saveSetComment(moved, "Strict")

        replace(Seeded.HANGING_LEG_RAISE, ExerciseType.REPS, listOf(pr, moved))

        val replaced = f.trainingLog.exerciseDaySets(Seeded.HANGING_LEG_RAISE, TODAY)
        assertEquals(listOf(pr, moved), replaced.map { it.id }, "sets keep their ids")
        assertEquals(listOf(SetValues(reps = 12), SetValues(reps = 10)), replaced.map { it.values }, "weight zeroed")
        assertTrue(replaced.none { it.isPersonalRecord }, "PR flags cleared")
        assertEquals("Strict", f.comments.setComment(moved), "comments stay with their set")
        assertEquals(listOf(stays), f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY).map { it.id })
        assertEquals(listOf(setOf(Seeded.BENCH, Seeded.HANGING_LEG_RAISE)), f.records.changed)
        f.assertNoOrphans()
    }

    @Test
    fun aSameTypeReplacementKeepsEveryValue() {
        val set = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        replace(Seeded.DUMBBELL_BENCH, ExerciseType.WEIGHT_AND_REPS, listOf(set))
        assertEquals(SetValues(100.0, 5), f.trainingLog.setById(set)!!.values)
    }

    @Test
    fun onlySetsOfTheReplacedExerciseOnThatDayCanMove() {
        val yesterday = f.log(Seeded.BENCH, YESTERDAY, 100.0, 5)
        val squat = f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        replace(Seeded.DUMBBELL_BENCH, ExerciseType.WEIGHT_AND_REPS, listOf(yesterday, squat))
        assertEquals(Seeded.BENCH, f.trainingLog.setById(yesterday)!!.exerciseId)
        assertEquals(Seeded.SQUAT, f.trainingLog.setById(squat)!!.exerciseId)
    }

    @Test
    fun replacingIsAtomic() {
        val a = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val b = f.log(Seeded.BENCH, TODAY, 105.0, 5)
        f.harness.assertAtomic {
            replace(Seeded.DUMBBELL_BENCH, ExerciseType.WEIGHT_AND_REPS, listOf(a, b))
        }
    }

    @Test
    fun deletingExercisesFromTheDayRemovesOnlyThatDaysSetsAndComments() {
        val bench = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val squat = f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        val keep = f.log(Seeded.TREADMILL, TODAY, distance = 5.0, seconds = 1_500)
        val yesterday = f.log(Seeded.BENCH, YESTERDAY, 95.0, 5)
        f.comments.saveSetComment(bench, "Bench")
        f.comments.saveSetComment(squat, "Squat")

        f.dayActions.deleteExercisesFromDay(TODAY, setOf(Seeded.BENCH, Seeded.SQUAT))

        assertEquals(listOf(keep), f.trainingLog.daySets(TODAY).map { it.id })
        assertEquals(listOf(yesterday), f.trainingLog.daySets(YESTERDAY).map { it.id })
        assertFalse(f.comments.setCommentsOnDate(TODAY).isNotEmpty())
        assertEquals(listOf(setOf(Seeded.BENCH, Seeded.SQUAT)), f.records.changed)
        f.assertNoOrphans()
    }

    @Test
    fun deletingExercisesIsAtomic() {
        val bench = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        f.comments.saveSetComment(bench, "Bench")
        f.harness.assertAtomic { f.dayActions.deleteExercisesFromDay(TODAY, setOf(Seeded.BENCH, Seeded.SQUAT)) }
    }
}
