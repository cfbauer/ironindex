package app.ironindex.core.domain.logging

import app.ironindex.core.domain.units.Speed
import app.ironindex.core.domain.units.Units
import app.ironindex.core.model.LoggedSet

/**
 * One exercise's totals and bests for one date, as the History tab's day statistics show them (Detail §5, §9).
 * Only counted sets count (FR-061). Distances are in metres, durations in seconds, weights in kilograms; the screen
 * shows the ones the exercise type has.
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
) {
    companion object {
        fun of(sets: List<LoggedSet>): DayStatistics {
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
            )
        }
    }
}
