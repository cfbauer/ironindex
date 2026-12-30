package app.liftmatrix.core.domain.records

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Estimated 1RM, its inverse and the rep table (Detail §12, §4.7, FR-031, US3 scenario 4). */
class EstimatedOneRepMaxTest {
    @Test
    fun upToTenRepsUsesBrzycki() {
        // US3 scenario 4: 100 kg × 5 = 100 / (1.0278 − 0.0278 × 5).
        assertEquals(100.0 / 0.8888, EstimatedOneRepMax.of(100.0, 5), TOLERANCE)
        assertEquals(100.0 / (1.0278 - 0.0278 * 10), EstimatedOneRepMax.of(100.0, 10), TOLERANCE)
    }

    @Test
    fun oneRepIsTheWeightItself() {
        assertEquals(142.5, EstimatedOneRepMax.of(142.5, 1), TOLERANCE)
    }

    @Test
    fun aboveTenRepsUsesEpley() {
        assertEquals(100.0 * (1 + 11 / 30.0), EstimatedOneRepMax.of(100.0, 11), TOLERANCE)
        assertEquals(60.0 * (1 + 20 / 30.0), EstimatedOneRepMax.of(60.0, 20), TOLERANCE)
    }

    @Test
    fun nonPositiveInputIsZero() {
        assertEquals(0.0, EstimatedOneRepMax.of(0.0, 5))
        assertEquals(0.0, EstimatedOneRepMax.of(100.0, 0))
        assertEquals(0.0, EstimatedOneRepMax.of(-5.0, 5))
        assertEquals(0.0, EstimatedOneRepMax.of(100.0, -1))
    }

    @Test
    fun theRepsCapLeavesOutSetsAboveIt() {
        // estimated_1rm_max_reps_to_include: 0 is no cap.
        assertEquals(EstimatedOneRepMax.of(100.0, 12), EstimatedOneRepMax.of(100.0, 12, maxRepsToInclude = 0))
        assertEquals(EstimatedOneRepMax.of(100.0, 12), EstimatedOneRepMax.of(100.0, 12, maxRepsToInclude = 12))
        assertEquals(0.0, EstimatedOneRepMax.of(100.0, 13, maxRepsToInclude = 12))
    }

    @Test
    fun weightForRepsIsTheInverse() {
        for (reps in 1..30) {
            val oneRepMax = EstimatedOneRepMax.of(100.0, reps)
            assertEquals(100.0, EstimatedOneRepMax.weightForReps(oneRepMax, reps), TOLERANCE, "$reps reps")
        }
        assertEquals(0.0, EstimatedOneRepMax.weightForReps(120.0, 0))
        assertEquals(0.0, EstimatedOneRepMax.weightForReps(0.0, 5))
    }

    @Test
    fun theRepTableListsOneToFifteenRepsRoundedDownToHalves() {
        // 100 × 5 → 1RM 112.5112…; 5 reps → 100 exactly; 15 reps → 112.51 / 1.5 = 75.0075 → 75.
        val table = EstimatedOneRepMax.repTable(100.0, 5)
        assertEquals((1..15).toList(), table.map { it.reps })
        assertEquals(112.5, table[0].weight)
        assertEquals(100.0, table[4].weight)
        assertEquals(75.0, table[14].weight)
        table.forEach { row -> assertEquals(0.0, row.weight % 0.5, TOLERANCE, "${row.reps} reps on a 0.5 step") }
        assertTrue(table.zipWithNext().all { (a, b) -> a.weight >= b.weight }, "never heavier for more reps")
    }

    @Test
    fun theRepTableRoundsDownNotToNearest() {
        // 1RM 100 (100 × 1): 2 reps = 100 × (1.0278 − 0.0556) = 97.22 → 97.0, not 97.5.
        assertEquals(97.0, EstimatedOneRepMax.repTable(100.0, 1)[1].weight)
    }

    @Test
    fun theRepTableShowsThePercentOfTheOneRepMax() {
        val table = EstimatedOneRepMax.repTable(100.0, 5)
        assertEquals(100.0, table[0].percent, TOLERANCE)
        assertEquals(88.88, table[4].percent, TOLERANCE)
        assertEquals(100.0 / 1.5, table[14].percent, TOLERANCE)
    }

    @Test
    fun theRepTableIsEmptyWithoutAWeightAndReps() {
        assertTrue(EstimatedOneRepMax.repTable(0.0, 5).isEmpty())
        assertTrue(EstimatedOneRepMax.repTable(100.0, 0).isEmpty())
    }

    @Test
    fun theRepTableIgnoresTheRepsCap() {
        // The 1RM calculator works from any reps (Detail §4.7).
        assertEquals(15, EstimatedOneRepMax.repTable(60.0, 20).size)
        assertEquals(EstimatedOneRepMax.of(60.0, 20), EstimatedOneRepMax.repTable(60.0, 20)[0].weight, 0.5)
    }

    private companion object {
        const val TOLERANCE = 1e-9
    }
}
