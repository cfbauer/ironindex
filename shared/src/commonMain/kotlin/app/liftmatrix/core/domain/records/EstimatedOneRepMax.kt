package app.liftmatrix.core.domain.records

import kotlin.math.floor

/** One row of the 1RM calculator's table: [weight] for [reps], rounded down to 0.5, and its percent of the 1RM. */
data class RepTableRow(val reps: Int, val weight: Double, val percent: Double)

/**
 * Estimated one-rep max (Detail §12, FR-031). Up to 10 reps uses Brzycki, `w / (1.0278 − 0.0278 · reps)`; above 10,
 * Epley, `w · (1 + reps / 30)`. Weights are in any one unit; the result is in the same unit.
 */
object EstimatedOneRepMax {
    const val TABLE_MAX_REPS = 15
    private const val BRZYCKI_MAX_REPS = 10
    private const val BRZYCKI_A = 1.0278
    private const val BRZYCKI_B = 0.0278
    private const val EPLEY_REPS = 30.0
    private const val PERCENT = 100.0
    private const val STEPS_PER_UNIT = 2.0

    /** Guards rounding down against float noise, so 99.99999999 reads as the 100 it is. */
    private const val NOISE = 1e-9

    /**
     * The estimated 1RM of [weight] × [reps]; 0 when either is not positive, or when [maxRepsToInclude] (the
     * `estimated_1rm_max_reps_to_include` preference, 0 for no cap) is set and [reps] is above it.
     */
    fun of(weight: Double, reps: Int, maxRepsToInclude: Int = 0): Double = when {
        weight <= 0.0 || reps <= 0 -> 0.0
        maxRepsToInclude > 0 && reps > maxRepsToInclude -> 0.0
        reps == 1 -> weight
        else -> weight / fraction(reps)
    }

    /** The weight that [reps] reps at an estimated 1RM of [oneRepMax] would take: the inverse of [of]. */
    fun weightForReps(oneRepMax: Double, reps: Int): Double =
        if (oneRepMax <= 0.0 || reps <= 0) 0.0 else oneRepMax * fraction(reps)

    /**
     * The 1RM calculator's table for [weight] × [reps] (Detail §4.7): 1 to [TABLE_MAX_REPS] reps, each weight rounded
     * down to a multiple of 0.5, with the percent of the 1RM the formula gives for that many reps. Empty without a
     * weight and reps. The reps cap does not apply.
     */
    fun repTable(weight: Double, reps: Int): List<RepTableRow> {
        val oneRepMax = of(weight, reps)
        if (oneRepMax <= 0.0) return emptyList()
        return (1..TABLE_MAX_REPS).map { n ->
            RepTableRow(
                reps = n,
                weight = floor(weightForReps(oneRepMax, n) * STEPS_PER_UNIT + NOISE) / STEPS_PER_UNIT,
                percent = fraction(n) * PERCENT,
            )
        }
    }

    /** The share of the 1RM that [reps] reps take. */
    private fun fraction(reps: Int): Double = when {
        reps == 1 -> 1.0
        reps <= BRZYCKI_MAX_REPS -> BRZYCKI_A - BRZYCKI_B * reps
        else -> 1.0 / (1.0 + reps / EPLEY_REPS)
    }
}
