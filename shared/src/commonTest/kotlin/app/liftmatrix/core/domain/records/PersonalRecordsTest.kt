package app.liftmatrix.core.domain.records

import app.liftmatrix.core.domain.records.RecordsFixture.Companion.BENCH
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.DUMBBELL_BENCH
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.HANGING_LEG_RAISE
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.OUTDOOR_RUNNING
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.PLANK
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.SLED_DRAG
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.TREADMILL
import app.liftmatrix.core.domain.records.RecordsFixture.Companion.day
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Personal-record detection as sets are saved, updated and deleted (Detail §12, FR-030, US3 scenarios 1–3 and 5).
 * Sets go through [app.liftmatrix.core.domain.logging.SetLifecycle] with the real tracker, as the Track tab saves them.
 */
class PersonalRecordsTest {
    private val f = RecordsFixture()

    // Which exercises and sets can be records

    @Test
    fun weightAndRepsAndTheSingleFieldTypesHaveRecords() {
        val withRecords = ExerciseType.entries.filter(PersonalRecords::hasRecords).toSet()
        assertEquals(
            setOf(
                ExerciseType.WEIGHT_AND_REPS,
                ExerciseType.WEIGHT,
                ExerciseType.REPS,
                ExerciseType.DISTANCE,
                ExerciseType.TIME,
            ),
            withRecords,
        )
    }

    @Test
    fun aSetIsEligibleOnlyWithItsTypesFieldsAboveZeroAndNotPending() {
        fun set(weight: Double = 0.0, reps: Int = 0, pending: Boolean = false) =
            LoggedSet(1, BENCH, day(11, 1), SetValues(weight, reps), isPending = pending)
        assertTrue(PersonalRecords.isEligible(set(100.0, 5), ExerciseType.WEIGHT_AND_REPS))
        assertFalse(PersonalRecords.isEligible(set(0.0, 5), ExerciseType.WEIGHT_AND_REPS), "needs weight")
        assertFalse(PersonalRecords.isEligible(set(100.0, 0), ExerciseType.WEIGHT_AND_REPS), "needs reps")
        assertFalse(PersonalRecords.isEligible(set(100.0, 5, pending = true), ExerciseType.WEIGHT_AND_REPS))
        assertTrue(PersonalRecords.isEligible(set(reps = 12), ExerciseType.REPS))
        assertFalse(PersonalRecords.isEligible(set(100.0, 5), ExerciseType.WEIGHT_AND_TIME), "no records")
    }

    // Weight and reps: the best weight at each rep count

    @Test
    fun theFirstSetAtOrAboveARepCountIsARecord() {
        // US3 scenario 1.
        val set = f.save(BENCH, day(11, 1), 100.0, 5)
        assertTrue(f.isRecord(set))
    }

    @Test
    fun aHeavierSetTakesTheRecordAndTheOlderOneLosesItsFlag() {
        // US3 scenario 2.
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        val second = f.save(BENCH, day(11, 3), 105.0, 5)
        assertEquals(setOf(second), f.flagged(BENCH))
        assertFalse(f.isRecord(first))
    }

    @Test
    fun aLighterSetAtTheSameRepsIsNotARecord() {
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        f.save(BENCH, day(11, 3), 95.0, 5)
        assertEquals(setOf(first), f.flagged(BENCH))
    }

    @Test
    fun moreRepsAtALowerWeightIsARecordAndKeepsTheHeavierOne() {
        val heavy = f.save(BENCH, day(11, 1), 100.0, 5)
        val moreReps = f.save(BENCH, day(11, 3), 90.0, 8)
        assertEquals(setOf(heavy, moreReps), f.flagged(BENCH))
    }

    @Test
    fun aHeavierSetAtFewerRepsIsARecordAndKeepsTheOther() {
        val five = f.save(BENCH, day(11, 1), 100.0, 5)
        val three = f.save(BENCH, day(11, 3), 110.0, 3)
        assertEquals(setOf(five, three), f.flagged(BENCH))
    }

    @Test
    fun theSameWeightForFewerRepsIsNotARecord() {
        val five = f.save(BENCH, day(11, 1), 100.0, 5)
        f.save(BENCH, day(11, 3), 100.0, 3)
        assertEquals(setOf(five), f.flagged(BENCH))
    }

    @Test
    fun theSameWeightForFewerRepsIsNotARecordEvenOnAnEarlierDate() {
        // The earlier-set tie break is only between sets with the same reps.
        val five = f.save(BENCH, day(11, 5), 100.0, 5)
        f.save(BENCH, day(11, 1), 100.0, 3)
        assertEquals(setOf(five), f.flagged(BENCH))
    }

    @Test
    fun theSameWeightForMoreRepsTakesTheRecord() {
        f.save(BENCH, day(11, 1), 100.0, 5)
        val six = f.save(BENCH, day(11, 3), 100.0, 6)
        assertEquals(setOf(six), f.flagged(BENCH))
    }

    @Test
    fun aNewRecordClearsEveryRecordItBeatsAtWeightAndReps() {
        val a = f.save(BENCH, day(11, 1), 100.0, 3)
        val b = f.save(BENCH, day(11, 2), 90.0, 5)
        val c = f.save(BENCH, day(11, 3), 80.0, 8)
        assertEquals(setOf(a, b, c), f.flagged(BENCH))
        val d = f.save(BENCH, day(11, 4), 100.0, 5)
        assertEquals(setOf(c, d), f.flagged(BENCH), "100 × 5 beats 100 × 3 and 90 × 5, not 80 × 8")
    }

    @Test
    fun aTieGoesToTheEarlierSet() {
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        f.save(BENCH, day(11, 1), 100.0, 5)
        f.save(BENCH, day(11, 4), 100.0, 5)
        assertEquals(setOf(first), f.flagged(BENCH), "same date: the lower id")
    }

    @Test
    fun anEqualSetLoggedOnAnEarlierDateTakesTheRecord() {
        val later = f.save(BENCH, day(11, 5), 100.0, 5)
        val earlier = f.save(BENCH, day(11, 1), 100.0, 5)
        assertEquals(setOf(earlier), f.flagged(BENCH))
        assertFalse(f.isRecord(later))
    }

    @Test
    fun weightsAreComparedToTwoDecimals() {
        val first = f.save(BENCH, day(11, 1), 100.004, 5)
        f.save(BENCH, day(11, 2), 100.001, 5)
        assertEquals(setOf(first), f.flagged(BENCH), "100.004 and 100.001 are both 100.00: a tie")
        val heavier = f.save(BENCH, day(11, 3), 100.01, 5)
        assertEquals(setOf(heavier), f.flagged(BENCH))
    }

    @Test
    fun aWeightTypedInPoundsComparesWithOneTypedInKilograms() {
        // 225 lbs is stored unrounded (102.0592… kg), which is 102.06 kg to 2 decimals.
        val pounds = f.save(BENCH, day(11, 1), 225 / 2.20462, 5)
        f.save(BENCH, day(11, 2), 102.06, 5)
        assertEquals(setOf(pounds), f.flagged(BENCH))
    }

    @Test
    fun setsMissingWeightOrRepsAreNeverRecordsAndDoNotCount() {
        val noWeight = f.save(BENCH, day(11, 1), 0.0, 20)
        val real = f.save(BENCH, day(11, 2), 60.0, 12)
        assertFalse(f.isRecord(noWeight))
        assertEquals(setOf(real), f.flagged(BENCH), "0 × 20 does not hide 60 × 12")
    }

    @Test
    fun pendingSetsAreNeverRecordsAndAreIgnoredWhenComparing() {
        val pending = f.insert(BENCH, day(11, 1), SetValues(200.0, 10), pending = true)
        val logged = f.save(BENCH, day(11, 2), 100.0, 5)
        assertEquals(setOf(logged), f.flagged(BENCH))
        assertFalse(f.isRecord(pending))
    }

    @Test
    fun aPendingSetIsEvaluatedWhenItIsLogged() {
        val pending = f.insert(BENCH, day(11, 1), SetValues(100.0, 5), pending = true)
        f.save(BENCH, day(11, 1), 100.0, 5) // fills the first pending set
        assertEquals(setOf(pending), f.flagged(BENCH))
    }

    @Test
    fun otherTwoFieldTypesHaveNoRecords() {
        val run = f.save(TREADMILL, day(11, 1), distance = 5.0, unit = DistanceUnit.KILOMETRES, seconds = 1800)
        val sled = f.save(SLED_DRAG, day(11, 1), weight = 100.0, distance = 20.0)
        assertFalse(f.isRecord(run))
        assertFalse(f.isRecord(sled))
    }

    // Single-field types: the best value ever, one flag per exercise

    @Test
    fun aLongerTimeTakesTheRecordAndAnEqualLaterTimeDoesNot() {
        // US3 scenario 5.
        val ninety = f.save(PLANK, day(11, 1), seconds = 90)
        assertEquals(setOf(ninety), f.flagged(PLANK))
        val ninetyFive = f.save(PLANK, day(11, 2), seconds = 95)
        assertEquals(setOf(ninetyFive), f.flagged(PLANK))
        f.save(PLANK, day(11, 3), seconds = 95)
        assertEquals(setOf(ninetyFive), f.flagged(PLANK))
    }

    @Test
    fun mostRepsIsTheRecord() {
        f.save(HANGING_LEG_RAISE, day(11, 1), reps = 12)
        val fifteen = f.save(HANGING_LEG_RAISE, day(11, 2), reps = 15)
        f.save(HANGING_LEG_RAISE, day(11, 3), reps = 10)
        assertEquals(setOf(fifteen), f.flagged(HANGING_LEG_RAISE))
    }

    @Test
    fun heaviestWeightIsTheRecordToTwoDecimals() {
        f.setType(DUMBBELL_BENCH, ExerciseType.WEIGHT)
        val first = f.save(DUMBBELL_BENCH, day(11, 1), weight = 45.0)
        f.save(DUMBBELL_BENCH, day(11, 2), weight = 44.999)
        assertEquals(setOf(first), f.flagged(DUMBBELL_BENCH), "44.999 is 45.00: a tie, so the earlier set keeps it")
        val heavier = f.save(DUMBBELL_BENCH, day(11, 3), weight = 45.01)
        assertEquals(setOf(heavier), f.flagged(DUMBBELL_BENCH))
    }

    @Test
    fun distancesInDifferentUnitsAreComparedInMetres() {
        f.setType(OUTDOOR_RUNNING, ExerciseType.DISTANCE)
        val fiveK = f.save(OUTDOOR_RUNNING, day(11, 1), distance = 5.0, unit = DistanceUnit.KILOMETRES)
        f.save(OUTDOOR_RUNNING, day(11, 2), distance = 3.0, unit = DistanceUnit.MILES) // 4,828 m
        assertEquals(setOf(fiveK), f.flagged(OUTDOOR_RUNNING))
        f.save(OUTDOOR_RUNNING, day(11, 3), distance = 5000.0, unit = DistanceUnit.METRES)
        assertEquals(setOf(fiveK), f.flagged(OUTDOOR_RUNNING), "5 km and 5,000 m tie: the earlier set keeps it")
        val miles = f.save(OUTDOOR_RUNNING, day(11, 4), distance = 3.2, unit = DistanceUnit.MILES) // 5,149.90 m
        f.save(OUTDOOR_RUNNING, day(11, 5), distance = 16896.0, unit = DistanceUnit.FEET) // also 5,149.90 m
        assertEquals(setOf(miles), f.flagged(OUTDOOR_RUNNING))
    }

    @Test
    fun aSingleFieldRecordLoggedOnAnEarlierDateTakesTheFlag() {
        val later = f.save(PLANK, day(11, 5), seconds = 95)
        val earlier = f.save(PLANK, day(11, 1), seconds = 95)
        assertEquals(setOf(earlier), f.flagged(PLANK))
        assertFalse(f.isRecord(later))
    }

    // Updates and deletes

    @Test
    fun raisingASetMakesItARecord() {
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        val second = f.save(BENCH, day(11, 2), 95.0, 5)
        f.save(BENCH, day(11, 2), SetValues(102.5, 5), selectedSetId = second)
        assertEquals(setOf(second), f.flagged(BENCH))
        assertFalse(f.isRecord(first))
    }

    @Test
    fun loweringARecordGivesTheFlagBack() {
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        val second = f.save(BENCH, day(11, 2), 105.0, 5)
        f.save(BENCH, day(11, 2), SetValues(95.0, 5), selectedSetId = second)
        assertEquals(setOf(first), f.flagged(BENCH))
    }

    @Test
    fun loweringASingleFieldRecordGivesTheFlagBack() {
        val ninety = f.save(PLANK, day(11, 1), seconds = 90)
        val hundred = f.save(PLANK, day(11, 2), seconds = 100)
        f.save(PLANK, day(11, 2), SetValues(durationSeconds = 60), selectedSetId = hundred)
        assertEquals(setOf(ninety), f.flagged(PLANK))
    }

    @Test
    fun deletingARecordRecalculatesTheExercise() {
        // US3 scenario 3.
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        val second = f.save(BENCH, day(11, 2), 105.0, 5)
        f.lifecycle.delete(second)
        assertEquals(setOf(first), f.flagged(BENCH))
    }

    @Test
    fun deletingASetThatIsNotARecordLeavesTheFlagsAlone() {
        val record = f.save(BENCH, day(11, 1), 100.0, 5)
        val other = f.save(BENCH, day(11, 2), 95.0, 5)
        // A stale flag elsewhere shows nothing was recomputed.
        val stale = f.insert(BENCH, day(11, 3), SetValues(50.0, 5))
        f.markRecord(stale)
        f.lifecycle.delete(other)
        assertEquals(setOf(record, stale), f.flagged(BENCH))
    }

    @Test
    fun deletingAnExerciseFromADayRecalculatesIt() {
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        f.save(BENCH, day(11, 2), 105.0, 5)
        f.dayActions.deleteExercisesFromDay(day(11, 2), setOf(BENCH))
        assertEquals(setOf(first), f.flagged(BENCH))
    }

    @Test
    fun aRecordAndTheFlagsItClearsCommitWithTheSave() {
        f.save(BENCH, day(11, 1), 100.0, 5)
        f.save(BENCH, day(11, 2), 90.0, 8)
        f.harness.assertAtomic {
            f.lifecycle.save(BENCH, ExerciseType.WEIGHT_AND_REPS, day(11, 3), SetValues(110.0, 10))
        }
        assertEquals(1, f.flagged(BENCH).size)
    }

    // Track Personal Records off

    @Test
    fun withTrackingOffNothingIsFlaggedOrRecalculated() {
        val first = f.save(BENCH, day(11, 1), 100.0, 5)
        f.tracking = false
        val second = f.save(BENCH, day(11, 2), 105.0, 5)
        assertEquals(setOf(first), f.flagged(BENCH))
        f.lifecycle.delete(first)
        assertFalse(f.isRecord(second))
    }
}
