package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.domain.records.EstimatedOneRepMax
import app.liftmatrix.core.domain.units.Speed
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.LoggedSet

/**
 * One exercise's totals and bests for one date, as the History tab's day statistics show them (Detail §5, §9).
 * Only counted sets count (FR-061). Distances are in metres, durations in seconds, weights in kilograms; the screen
 * shows the ones the exercise type has. [bestEstimatedOneRepMaxKg] is the highest estimated 1RM of a set with weight
 * and reps (Detail §12), leaving out sets above the `estimated_1rm_max_reps_to_include` cap.
 */
data class DayStatistics(
    val sets: Int,
    val reps: Int,
    val volumeKg: Double,
    val maxWeightKg: Double?,
    val maxReps: Int?,
    val distanceMetres: Double,
    val durationSeconds: Long,
    val bestSpeedMetresPerSecond: Double?,
    val bestEstimatedOneRepMaxKg: Double?,
) {
    companion object {
        fun of(sets: List<LoggedSet>, maxRepsToInclude: Int = 0): DayStatistics {
            val counted = sets.filter { it.isCounted }.map { it.values }
            return DayStatistics(
                sets = counted.size,
                reps = counted.sumOf { it.reps },
                volumeKg = counted.sumOf { it.metricWeight * it.reps },
                maxWeightKg = counted.map { it.metricWeight }.filter { it > 0.0 }.maxOrNull(),
                maxReps = counted.map { it.reps }.filter { it > 0 }.maxOrNull(),
                distanceMetres = counted.sumOf { Units.toMetres(it.distance, it.distanceUnit) },
                durationSeconds = counted.sumOf { it.durationSeconds },
                bestSpeedMetresPerSecond = counted
                    .mapNotNull {
                        Speed.metresPerSecond(Units.toMetres(it.distance, it.distanceUnit), it.durationSeconds)
                    }
                    .maxOrNull(),
                bestEstimatedOneRepMaxKg = counted
                    .map { EstimatedOneRepMax.of(it.metricWeight, it.reps, maxRepsToInclude) }
                    .filter { it > 0.0 }
                    .maxOrNull(),
            )
        }
    }
}
