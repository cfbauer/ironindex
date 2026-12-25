package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet

/**
 * Home's summary row (design brief, Detail §9): the exercises on the day, its counted sets, and the total weight
 * lifted. Only counted sets count (FR-061): planned (pending) and all-zero rows add nothing. Total weight is
 * Σ weight × reps over weight-and-reps exercises, in kilograms; the screen converts it to the display unit.
 */
data class DaySummary(val exerciseCount: Int, val countedSets: Int, val totalWeightKg: Double) {
    companion object {
        fun of(sets: List<LoggedSet>, typeOf: (exerciseId: Long) -> ExerciseType): DaySummary {
            val counted = sets.filter { it.isCounted }
            val totalWeight = counted
                .filter { typeOf(it.exerciseId) == ExerciseType.WEIGHT_AND_REPS }
                .sumOf { it.values.metricWeight * it.values.reps }
            return DaySummary(
                exerciseCount = sets.map { it.exerciseId }.distinct().size,
                countedSets = counted.size,
                totalWeightKg = totalWeight,
            )
        }
    }
}
