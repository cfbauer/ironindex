package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.prefs.UnitSystem
import app.liftmatrix.db.LiftMatrixDb

/** The two answers to *Change Weight Unit* (Detail §5); one must be picked. */
enum class WeightUnitChangeMode {
    /** Stored kilograms are unchanged, so the displayed numbers convert. */
    CONVERT_EXISTING_VALUES,

    /** The displayed numbers are kept, so stored kilograms are rescaled. */
    JUST_CHANGE_UNIT,
}

/** What the *Change Weight Unit* dialog shows: "X will become Y" for the latest logged weight (Detail §5). */
data class WeightUnitChangePreview(val latestKg: Double, val from: WeightUnit, val to: WeightUnit) {
    /** A weight as shown before and after, each rounded to two decimals. */
    data class Example(val before: Double, val after: Double)

    fun convertExample(): Example = Example(shown(latestKg, from), shown(latestKg, to))

    fun justChangeExample(): Example = shown(latestKg, from).let { Example(it, it) }

    private fun shown(kg: Double, unit: WeightUnit) =
        Units.roundForStorage(if (unit == WeightUnit.LBS) Units.kgToLbs(kg) else kg)
}

/**
 * Changing an exercise's weight unit (Detail §5, data-model.md exercise.weight_unit_id). The choice resolves against
 * the app's unit system, so Default can mean either unit. *Just Change Unit* rescales `training_log`,
 * `RoutineSectionExerciseSet` and `Goal` in one transaction: switching to kg multiplies stored kg by 2.20462 and keeps
 * two decimals; switching to lbs multiplies by 0.45359… and keeps the exact value, as typed pounds are stored.
 */
class WeightUnitChange(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val records: PersonalRecordHook,
) {
    /**
     * The dialog to show, or null when no question is needed: the new type has no weight, the displayed unit stays
     * the same, or no logged set has a weight above 0.
     */
    fun preview(
        exerciseId: Long,
        newChoice: WeightUnitChoice,
        newType: ExerciseType,
        unitSystem: UnitSystem,
    ): WeightUnitChangePreview? {
        val from = currentChoice(exerciseId).effectiveUnit(unitSystem)
        val to = newChoice.effectiveUnit(unitSystem)
        val latest = if (newType.hasWeight && from != to) {
            database.trainingLogQueries.selectLatestWeight(exerciseId).executeAsOneOrNull()
        } else {
            null
        }
        return latest?.let { WeightUnitChangePreview(it, from, to) }
    }

    /** Can run inside a caller's transaction, such as the edit screen's save. */
    fun apply(exerciseId: Long, newChoice: WeightUnitChoice, unitSystem: UnitSystem, mode: WeightUnitChangeMode) =
        transactions.write {
            val from = currentChoice(exerciseId).effectiveUnit(unitSystem)
            val to = newChoice.effectiveUnit(unitSystem)
            database.exerciseQueries.updateWeightUnit(newChoice.id, exerciseId)
            if (mode == WeightUnitChangeMode.JUST_CHANGE_UNIT && from != to) {
                rescale(exerciseId, to)
                records.afterExercisesChanged(setOf(exerciseId))
            }
        }

    private fun rescale(exerciseId: Long, to: WeightUnit) {
        val keepNumber: (Double) -> Double = when (to) {
            WeightUnit.KG -> { kg -> Units.roundForStorage(kg * Units.KEEP_NUMBER_TO_KG_FACTOR) }
            WeightUnit.LBS -> { kg -> kg * Units.KEEP_NUMBER_TO_LBS_FACTOR }
        }
        val log = database.trainingLogQueries
        log.selectWeightsForExercise(exerciseId).executeAsList()
            .forEach { log.updateWeight(keepNumber(it.metric_weight), it._id) }
        val routines = database.routineQueries
        routines.selectSetWeightsForExercise(exerciseId).executeAsList()
            .forEach { routines.updateSetWeight(keepNumber(it.metric_weight), it._id) }
        val goals = database.goalQueries
        goals.selectForExercise(exerciseId).executeAsList()
            .filter { it.metric_weight > 0 }
            .forEach { goals.updateWeight(keepNumber(it.metric_weight), it._id) }
    }

    private fun currentChoice(exerciseId: Long): WeightUnitChoice =
        WeightUnitChoice.fromId(database.exerciseQueries.selectById(exerciseId).executeAsOne().weight_unit_id)
}

/** The unit a choice displays in: Default follows the app's unit system (Detail §3.2). */
fun WeightUnitChoice.effectiveUnit(unitSystem: UnitSystem): WeightUnit = when (this) {
    WeightUnitChoice.METRIC -> WeightUnit.KG
    WeightUnitChoice.IMPERIAL -> WeightUnit.LBS
    WeightUnitChoice.DEFAULT -> if (unitSystem == UnitSystem.IMPERIAL) WeightUnit.LBS else WeightUnit.KG
}
