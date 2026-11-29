package app.ironindex.core.domain.logging

import app.ironindex.core.domain.logging.LoggingFixture.Companion.TODAY
import app.ironindex.core.domain.units.Speed
import app.ironindex.core.model.DistanceUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** History tab day statistics and set detail values (Detail §5, §8, §9): counted sets only. */
class DayStatisticsTest {
    private val f = LoggingFixture()

    private fun stats(exerciseId: Long) = DayStatistics.of(f.trainingLog.exerciseDaySets(exerciseId, TODAY))

    @Test
    fun weightAndRepsTotalsFromTheHistoryDesign() {
        // History design: Barbell Flat Bench Press on one day: 4 sets, 10 reps, 910 kg, max 100 kg, max 3 reps.
        listOf(80.0 to 3, 90.0 to 3, 100.0 to 2, 100.0 to 2).forEach { (w, r) -> f.log(Seeded.BENCH, TODAY, w, r) }
        f.log(Seeded.BENCH, TODAY, 120.0, 1, pending = true)
        f.log(Seeded.BENCH, TODAY)
        val stats = stats(Seeded.BENCH)
        assertEquals(4, stats.sets)
        assertEquals(10, stats.reps)
        assertEquals(910.0, stats.volumeKg)
        assertEquals(100.0, stats.maxWeightKg)
        assertEquals(3, stats.maxReps)
    }

    @Test
    fun distanceAndTimeTotalsInMetresAndSeconds() {
        f.log(Seeded.TREADMILL, TODAY, distance = 5.0, unit = DistanceUnit.KILOMETRES, seconds = 1_500)
        f.log(Seeded.TREADMILL, TODAY, distance = 800.0, unit = DistanceUnit.METRES, seconds = 300)
        val stats = stats(Seeded.TREADMILL)
        assertEquals(2, stats.sets)
        assertEquals(5_800.0, stats.distanceMetres, 1e-9)
        assertEquals(1_800L, stats.durationSeconds)
        assertEquals(Speed.metresPerSecond(5_000.0, 1_500), stats.bestSpeedMetresPerSecond)
    }

    @Test
    fun anEmptyDayHasNoMaxima() {
        val stats = stats(Seeded.BENCH)
        assertEquals(0, stats.sets)
        assertNull(stats.maxWeightKg)
        assertNull(stats.bestSpeedMetresPerSecond)
    }
}
