package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.LAST_WEEK
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.TODAY
import app.liftmatrix.core.domain.logging.LoggingFixture.Companion.YESTERDAY
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Set lifecycle on the Track tab (Detail §4.2, data-model.md training_log "Save target", FR-042, US1). */
class SetLifecycleTest {
    private val f = LoggingFixture()
    private val wr = ExerciseType.WEIGHT_AND_REPS

    private fun benchToday() = f.trainingLog.exerciseDaySets(Seeded.BENCH, TODAY)

    // Validation

    @Test
    fun anAllZeroFormIsRefusedAndWritesNothing() {
        assertEquals(SaveResult.Refused, f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues()))
        assertTrue(benchToday().isEmpty())
    }

    @Test
    fun onlyFieldsTheTypeShowsCount() {
        val plank = f.lifecycle.save(Seeded.PLANK, ExerciseType.TIME, TODAY, SetValues(metricWeight = 20.0))
        assertEquals(SaveResult.Refused, plank)
        assertTrue(f.trainingLog.exerciseDaySets(Seeded.PLANK, TODAY).isEmpty())
    }

    // Save target order

    @Test
    fun insertsWhenTheDayHasNoSetsForTheExercise() {
        val result = f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(100.0, 5)) as SaveResult.Saved
        assertEquals(SaveKind.INSERTED, result.kind)
        val set = benchToday().single()
        assertEquals(result.setId, set.id)
        assertEquals(SetValues(100.0, 5), set.values)
        assertFalse(set.isPending)
    }

    @Test
    fun fillsTheSolePlaceholderInsteadOfInserting() {
        val placeholder = f.log(Seeded.BENCH, TODAY)
        val result = f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(100.0, 5)) as SaveResult.Saved
        assertEquals(SaveKind.FILLED_PLACEHOLDER, result.kind)
        assertEquals(placeholder, result.setId)
        assertEquals(listOf(SetValues(100.0, 5)), benchToday().map { it.values })
    }

    @Test
    fun aPlaceholderBesideOtherSetsIsNotFilled() {
        f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.log(Seeded.BENCH, TODAY)
        val result = f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(105.0, 5)) as SaveResult.Saved
        assertEquals(SaveKind.INSERTED, result.kind)
        assertEquals(3, benchToday().size)
    }

    @Test
    fun fillsTheFirstPendingSetByLowestIdThenTheNext() {
        val first = f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)
        val second = f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)

        val a = f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(102.5, 5)) as SaveResult.Saved
        assertEquals(SaveKind.FILLED_PENDING, a.kind)
        assertEquals(first, a.setId)
        assertFalse(f.trainingLog.setById(first)!!.isPending, "logging a pending set clears is_pending_update")
        assertTrue(f.trainingLog.setById(second)!!.isPending)

        val b = f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(102.5, 4)) as SaveResult.Saved
        assertEquals(second, b.setId)
        assertEquals(2, benchToday().size, "pending sets are filled, never added to")
    }

    @Test
    fun updatingASelectedSetClearsPendingAndReportsItsTimerFlag() {
        val pending = f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)
        val result = f.lifecycle.save(
            Seeded.BENCH, wr, TODAY, SetValues(110.0, 3), selectedSetId = pending,
        ) as SaveResult.Saved
        assertEquals(SaveKind.UPDATED_SELECTED, result.kind)
        assertTrue(result.timerAutoStart, "the row's timer_auto_start before the save")
        val set = f.trainingLog.setById(pending)!!
        assertEquals(SetValues(110.0, 3), set.values)
        assertFalse(set.isPending)
        assertFalse(set.timerAutoStart, "cleared when mark_sets_complete is off")
    }

    @Test
    fun updateKeepsTheTimerFlagWhenMarkSetsCompleteIsOn() {
        val pending = f.log(Seeded.BENCH, TODAY, 100.0, 5, pending = true)
        f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(110.0, 3), selectedSetId = pending, markSetsComplete = true)
        assertTrue(f.trainingLog.setById(pending)!!.timerAutoStart)
    }

    @Test
    fun everySaveReportsToThePersonalRecordHook() {
        f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(100.0, 5))
        assertEquals(listOf(SetValues(100.0, 5)), f.records.saved.map { it.values })
    }

    @Test
    fun aWeightTypedInPoundsReadsBackTheSame() {
        // US1 scenario 3: stored in kg, shown back in lbs with the same value.
        val typedLbs = 226.25
        f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(Units.lbsToKg(typedLbs), 5))
        val shownLbs = Units.roundForStorage(Units.kgToLbs(benchToday().single().values.metricWeight))
        assertEquals(typedLbs, shownLbs)
    }

    // Delete

    @Test
    fun deleteRemovesTheSetAndItsComment() {
        val id = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.comments.saveSetComment(id, "Paused reps")
        assertTrue(f.lifecycle.delete(id))
        assertTrue(benchToday().isEmpty())
        assertNull(f.comments.setComment(id))
        assertTrue(f.records.changed.isEmpty(), "not a record, so nothing to recompute")
        f.assertNoOrphans()
    }

    @Test
    fun deletingAPersonalRecordRecomputesTheExercise() {
        val id = f.log(Seeded.BENCH, TODAY, 100.0, 5)
        f.database.trainingLogQueries.updatePersonalRecord(true, id)
        assertTrue(f.lifecycle.delete(id))
        assertEquals(listOf(setOf(Seeded.BENCH)), f.records.changed)
    }

    // Prefill

    @Test
    fun noHistoryMeansEmptyFields() {
        assertNull(f.lifecycle.prefill(Seeded.BENCH, TODAY))
    }

    @Test
    fun anEmptyDayTakesTheFirstRealSetOfTheMostRecentDay() {
        f.log(Seeded.BENCH, LAST_WEEK) // placeholder: ignored
        f.log(Seeded.BENCH, LAST_WEEK, 100.0, 5)
        f.log(Seeded.BENCH, LAST_WEEK, 105.0, 5)
        f.log(Seeded.BENCH, YESTERDAY) // a later day with only a placeholder: not real
        f.log(Seeded.BENCH, YESTERDAY, 120.0, 1, pending = true) // planned, not real
        assertEquals(SetValues(100.0, 5), f.lifecycle.prefill(Seeded.BENCH, TODAY))
    }

    @Test
    fun aDayWithSetsTakesItsNewestSetNeverOlderHistory() {
        f.log(Seeded.BENCH, LAST_WEEK, 100.0, 5)
        f.log(Seeded.BENCH, TODAY, 80.0, 8)
        f.log(Seeded.BENCH, TODAY, 85.0, 6)
        assertEquals(SetValues(85.0, 6), f.lifecycle.prefill(Seeded.BENCH, TODAY))
    }

    @Test
    fun aNewestPlaceholderFallsBackToHistory() {
        f.log(Seeded.BENCH, LAST_WEEK, 100.0, 5)
        f.log(Seeded.BENCH, TODAY)
        assertEquals(SetValues(100.0, 5), f.lifecycle.prefill(Seeded.BENCH, TODAY))
    }

    @Test
    fun pendingSetsOnTheDayPrefillFirstThenTheNextAfterEachSave() {
        f.log(Seeded.BENCH, LAST_WEEK, 100.0, 5)
        f.log(Seeded.BENCH, TODAY, 90.0, 5, pending = true)
        f.log(Seeded.BENCH, TODAY, 95.0, 3, pending = true)
        assertEquals(SetValues(90.0, 5), f.lifecycle.prefill(Seeded.BENCH, TODAY))
        f.lifecycle.save(Seeded.BENCH, wr, TODAY, SetValues(90.0, 5))
        assertEquals(SetValues(95.0, 3), f.lifecycle.prefill(Seeded.BENCH, TODAY))
    }

    @Test
    fun distancePrefillKeepsItsUnit() {
        f.log(Seeded.TREADMILL, LAST_WEEK, distance = 5.0, unit = DistanceUnit.KILOMETRES, seconds = 1_500)
        assertEquals(
            SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES, durationSeconds = 1_500),
            f.lifecycle.prefill(Seeded.TREADMILL, TODAY),
        )
    }
}
