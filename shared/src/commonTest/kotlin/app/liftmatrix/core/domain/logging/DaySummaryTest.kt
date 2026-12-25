package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.TODAY
import app.liftmatrix.core.model.ExerciseType
import kotlin.test.Test
import kotlin.test.assertEquals

/** Home's summary row: exercises, counted sets, total weight (FR-061, Detail §9, design brief). */
class DaySummaryTest {
    private val f = LoggingFixture()
    private val types = mapOf(
        Seeded.SQUAT to ExerciseType.WEIGHT_AND_REPS,
        Seeded.PUSHDOWN to ExerciseType.WEIGHT_AND_REPS,
        Seeded.BENCH to ExerciseType.WEIGHT_AND_REPS,
        Seeded.TREADMILL to ExerciseType.DISTANCE_AND_TIME,
        Seeded.SLED_DRAG to ExerciseType.WEIGHT_AND_DISTANCE,
        Seeded.HANGING_LEG_RAISE to ExerciseType.REPS,
    )

    private fun summary() = DaySummary.of(f.trainingLog.daySets(TODAY)) { types.getValue(it) }

    @Test
    fun anEmptyDay() {
        assertEquals(DaySummary(0, 0, 0.0), summary())
    }

    @Test
    fun matchesTheHomeDesignExample() {
        // The Home artboard's day: Barbell Squat, Bench Press and Cable Rope Pushdown: 3 exercises, 15 sets, 4,560 kg.
        listOf(60.0 to 5, 80.0 to 3, 100.0 to 3, 120.0 to 3, 130.0 to 3, 150.0 to 2, 160.0 to 1, 140.0 to 5)
            .forEach { (w, r) -> f.log(Seeded.SQUAT, TODAY, w, r) }
        listOf(80.0 to 3, 90.0 to 3, 100.0 to 2, 100.0 to 2).forEach { (w, r) -> f.log(Seeded.BENCH, TODAY, w, r) }
        repeat(3) { f.log(Seeded.PUSHDOWN, TODAY, 25.0, 12) }
        assertEquals(DaySummary(3, 15, 4_560.0), summary())
    }

    @Test
    fun pendingAndPlaceholderRowsAreNotCounted() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)
        f.log(Seeded.BENCH, TODAY)
        f.log(Seeded.SQUAT, TODAY, 140.0, 3, pending = true)
        assertEquals(DaySummary(exerciseCount = 2, countedSets = 1, totalWeightKg = 500.0), summary())
    }

    @Test
    fun totalWeightIsWeightTimesRepsForWeightAndRepsOnly() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.log(Seeded.SLED_DRAG, TODAY, 80.0, distance = 20.0)
        f.log(Seeded.TREADMILL, TODAY, distance = 5_000.0, seconds = 1_500)
        assertEquals(DaySummary(3, 3, 500.0), summary())
    }

    @Test
    fun countedSetsMatchTheDatabaseQuery() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)
        f.log(Seeded.BENCH, TODAY)
        f.log(Seeded.TREADMILL, TODAY, distance = 5_000.0, seconds = 1_500)
        val query = f.database.trainingLogQueries.countCountedSetsOnDate(TODAY.toString()).executeAsOne()
        assertEquals(query, summary().countedSets.toLong())
    }
}
