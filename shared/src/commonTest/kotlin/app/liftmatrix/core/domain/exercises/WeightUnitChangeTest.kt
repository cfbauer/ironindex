package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.BENCH
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.DAY
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.LATER
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.SQUAT
import app.liftmatrix.core.domain.exercises.ExerciseFixture.Companion.TREADMILL
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.GoalType
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.prefs.UnitSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Changing an exercise's weight unit (Detail §5, data-model.md exercise.weight_unit_id): Convert Existing Values
 * keeps the stored kilograms; Just Change Unit keeps the displayed number in training_log, RoutineSectionExerciseSet
 * and Goal.
 */
class WeightUnitChangeTest {
    private val f = ExerciseFixture()
    private val metric = UnitSystem.METRIC

    private fun weight(setId: Long) = f.database.trainingLogQueries.selectById(setId).executeAsOne().metric_weight

    private fun unitOf(exerciseId: Long) = f.exercises.byId(exerciseId)!!.weightUnit

    @Test
    fun previewUsesTheLatestLoggedWeight() {
        f.log(BENCH, DAY, 90.0, 5)
        f.log(BENCH, LATER, 100.0, 5)
        f.log(BENCH, LATER, 0.0, 8) // a set without weight is not an example

        val preview = assertNotNull(
            f.unitChange.preview(BENCH, WeightUnitChoice.IMPERIAL, ExerciseType.WEIGHT_AND_REPS, metric),
        )

        assertEquals(WeightUnit.KG, preview.from)
        assertEquals(WeightUnit.LBS, preview.to)
        assertEquals(100.0, preview.latestKg)
        assertEquals(WeightUnitChangePreview.Example(100.0, 220.46), preview.convertExample())
        assertEquals(WeightUnitChangePreview.Example(100.0, 100.0), preview.justChangeExample())
    }

    @Test
    fun noPromptWhenTheDisplayedUnitDoesNotChange() {
        f.log(BENCH, DAY, 100.0, 5)
        assertNull(f.unitChange.preview(BENCH, WeightUnitChoice.METRIC, ExerciseType.WEIGHT_AND_REPS, metric))
        assertNull(f.unitChange.preview(BENCH, WeightUnitChoice.DEFAULT, ExerciseType.WEIGHT_AND_REPS, metric))
    }

    @Test
    fun noPromptWhenTheNewTypeHasNoWeightOrNoSetHasWeight() {
        f.log(BENCH, DAY, 100.0, 5)
        assertNull(f.unitChange.preview(BENCH, WeightUnitChoice.IMPERIAL, ExerciseType.REPS, metric))
        f.log(SQUAT, DAY, 0.0, 10)
        assertNull(f.unitChange.preview(SQUAT, WeightUnitChoice.IMPERIAL, ExerciseType.WEIGHT_AND_REPS, metric))
        assertNull(f.unitChange.preview(TREADMILL, WeightUnitChoice.IMPERIAL, ExerciseType.WEIGHT_AND_REPS, metric))
    }

    @Test
    fun convertExistingValuesKeepsTheStoredKilograms() {
        val set = f.log(BENCH, DAY, 100.0, 5)
        val routineSet = f.routineSet(BENCH, weight = 100.0, reps = 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)

        f.unitChange.apply(BENCH, WeightUnitChoice.IMPERIAL, metric, WeightUnitChangeMode.CONVERT_EXISTING_VALUES)

        assertEquals(WeightUnitChoice.IMPERIAL, unitOf(BENCH))
        assertEquals(100.0, weight(set))
        assertEquals(100.0, f.routineSetRow(routineSet).first().toDouble())
        assertEquals(120.0, f.goalWeight(BENCH))
    }

    @Test
    fun justChangeUnitToPoundsKeepsTheDisplayedNumber() {
        val set = f.log(BENCH, DAY, 100.0, 5)
        val other = f.log(SQUAT, DAY, 100.0, 5)
        val routineSet = f.routineSet(BENCH, weight = 100.0, reps = 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)

        f.unitChange.apply(BENCH, WeightUnitChoice.IMPERIAL, metric, WeightUnitChangeMode.JUST_CHANGE_UNIT)

        assertEquals(100.0 * Units.KEEP_NUMBER_TO_LBS_FACTOR, weight(set))
        assertEquals(100.0, Units.kgToLbs(weight(set)), 1e-9, "shows 100 lbs")
        assertEquals(100.0 * Units.KEEP_NUMBER_TO_LBS_FACTOR, f.routineSetRow(routineSet).first().toDouble(), 1e-9)
        assertEquals(120.0, Units.kgToLbs(f.goalWeight(BENCH)), 1e-9)
        assertEquals(100.0, weight(other), "other exercises are untouched")
    }

    @Test
    fun justChangeUnitToKilogramsKeepsTheDisplayedNumber() {
        f.database.exerciseQueries.updateWeightUnit(WeightUnitChoice.IMPERIAL.id, BENCH)
        val set = f.log(BENCH, DAY, Units.lbsToKg(225.0), 5)

        f.unitChange.apply(BENCH, WeightUnitChoice.DEFAULT, metric, WeightUnitChangeMode.JUST_CHANGE_UNIT)

        assertEquals(WeightUnitChoice.DEFAULT, unitOf(BENCH))
        assertEquals(225.0, weight(set), "kilograms are kept to two decimals")
    }

    @Test
    fun theAppUnitSystemDecidesWhatDefaultMeans() {
        val set = f.log(BENCH, DAY, 100.0, 5)
        f.unitChange.apply(BENCH, WeightUnitChoice.METRIC, UnitSystem.IMPERIAL, WeightUnitChangeMode.JUST_CHANGE_UNIT)
        assertEquals(Units.roundForStorage(100.0 * Units.KEEP_NUMBER_TO_KG_FACTOR), weight(set), "Default was lbs")
    }

    @Test
    fun justChangeUnitIsAtomic() {
        f.log(BENCH, DAY, 100.0, 5)
        f.log(BENCH, LATER, 105.0, 5)
        f.routineSet(BENCH, weight = 100.0, reps = 5)
        f.goal(BENCH, GoalType.MAX_WEIGHT, weight = 120.0)
        f.harness.assertAtomic {
            f.unitChange.apply(BENCH, WeightUnitChoice.IMPERIAL, metric, WeightUnitChangeMode.JUST_CHANGE_UNIT)
        }
        assertEquals(WeightUnitChoice.IMPERIAL, unitOf(BENCH))
        f.assertNoOrphans()
    }
}
