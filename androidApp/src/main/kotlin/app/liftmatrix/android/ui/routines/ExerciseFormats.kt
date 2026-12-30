package app.liftmatrix.android.ui.routines

import app.liftmatrix.android.ui.format.resolve
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * How each exercise's sets are typed and shown in the routine screens: its type, display weight unit (its own, else
 * the app's unit system) and weight step (its own, else Settings › weight increment, else the unit's default).
 */
fun exerciseFormats(exercises: ExerciseRepository, preferences: PreferenceStore): Flow<Map<Long, ExerciseFormat>> =
    combine(
        exercises.observeAll(),
        preferences.observe(PrefKeys.UNIT_SYSTEM),
        preferences.observe(PrefKeys.WEIGHT_INCREMENT),
    ) { exerciseList, units, increment ->
        val unitSystem = UnitSystem.valueOf(units)
        exerciseList.associate { info ->
            val unit = info.weightUnit.resolve(unitSystem)
            val step = info.weightIncrement ?: increment ?: PrefKeys.defaultWeightIncrement(
                if (unit == WeightUnit.LBS) UnitSystem.IMPERIAL else UnitSystem.METRIC,
            )
            info.id to ExerciseFormat(info.type, unit, step)
        }
    }
