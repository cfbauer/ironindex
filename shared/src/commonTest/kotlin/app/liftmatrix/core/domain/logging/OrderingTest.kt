package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.TODAY
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.YESTERDAY
import app.liftmatrix.core.model.SetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Ordering within a date: position is the minimum row id (Detail §4.3, US1 scenario 4). */
class OrderingTest {
    private val f = LoggingFixture()

    @Test
    fun exerciseReorderRewritesTheDayWithNewIdsAndRepointsComments() {
        val bench1 = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val bench2 = f.log(Seeded.BENCH, TODAY, 105.0, 5, pending = true)
        val squat = f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        val other = f.log(Seeded.BENCH, YESTERDAY, 95.0, 5)
        f.comments.saveSetComment(bench2, "Last one grindy")
        val oldIds = setOf(bench1, bench2, squat)

        f.ordering.reorderExercises(TODAY, listOf(Seeded.SQUAT, Seeded.BENCH))

        val day = f.trainingLog.daySets(TODAY)
        assertEquals(listOf(Seeded.SQUAT, Seeded.BENCH, Seeded.BENCH), day.map { it.exerciseId })
        assertEquals(listOf(140.0, 100.0, 105.0), day.map { it.values.metricWeight })
        assertTrue(day.none { it.id in oldIds }, "every row of the date gets a new id")
        assertTrue(day.all { it.id > maxOf(bench1, bench2, squat, other) }, "ids are never reused")
        assertTrue(day[2].isPending, "row flags are kept")
        assertEquals("Last one grindy", f.comments.setComment(day[2].id), "the comment follows its set")
        assertEquals(listOf(other), f.trainingLog.daySets(YESTERDAY).map { it.id }, "other dates untouched")
        f.assertNoOrphans()
    }

    @Test
    fun exerciseReorderIsAtomic() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val squat = f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        f.comments.saveSetComment(squat, "Belt")
        var order = listOf(Seeded.SQUAT, Seeded.BENCH)
        f.harness.assertAtomic {
            f.ordering.reorderExercises(TODAY, order)
            order = order.reversed()
        }
    }

    @Test
    fun exerciseReorderNeedsEveryExerciseOfTheDayOnce() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.log(Seeded.SQUAT, TODAY, 140.0, 3)
        assertFailsWith<IllegalArgumentException> { f.ordering.reorderExercises(TODAY, listOf(Seeded.SQUAT)) }
        assertFailsWith<IllegalArgumentException> {
            f.ordering.reorderExercises(TODAY, listOf(Seeded.SQUAT, Seeded.BENCH, Seeded.PLANK))
        }
    }

    @Test
    fun setReorderKeepsTheIdSequenceAndMovesContentAndComments() {
        val a = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val b = f.log(Seeded.BENCH, TODAY, 105.0, 5)
        val c = f.log(Seeded.BENCH, TODAY, 110.0, 3, pending = true)
        f.comments.saveSetComment(b, "Touch and go")

        f.ordering.reorderSets(Seeded.BENCH, TODAY, listOf(c, a, b))

        val sets = f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY)
        assertEquals(listOf(a, b, c), sets.map { it.id }, "the id sequence is kept")
        assertEquals(listOf(SetValues(110.0, 3), SetValues(100.0, 5), SetValues(105.0, 5)), sets.map { it.values })
        assertEquals(listOf(true, false, false), sets.map { it.isPending }, "flags move with their content")
        assertEquals("Touch and go", f.comments.setComment(c), "the comment follows the 105 × 5 set to row c")
        assertEquals(null, f.comments.setComment(b))
        f.assertNoOrphans()
    }

    @Test
    fun setReorderIsAtomic() {
        val a = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val b = f.log(Seeded.BENCH, TODAY, 105.0, 5)
        f.comments.saveSetComment(a, "Warm-up")
        f.harness.assertAtomic { f.ordering.reorderSets(Seeded.BENCH, TODAY, listOf(b, a)) }
    }

    @Test
    fun setReorderNeedsExactlyTheExercisesSetsOnThatDay() {
        val a = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        val b = f.log(Seeded.BENCH, TODAY, 105.0, 5)
        val elsewhere = f.log(Seeded.BENCH, YESTERDAY, 90.0, 5)
        assertFailsWith<IllegalArgumentException> { f.ordering.reorderSets(Seeded.BENCH, TODAY, listOf(b)) }
        assertFailsWith<IllegalArgumentException> {
            f.ordering.reorderSets(Seeded.BENCH, TODAY, listOf(b, a, elsewhere))
        }
    }
}
