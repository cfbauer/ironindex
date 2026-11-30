package app.ironindex.core.domain.records

import app.ironindex.core.domain.units.Units
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.LoggedSet
import kotlin.math.roundToLong

/** A saved set's outcome: whether it is a record, and which flagged sets it beats and so clear. */
data class Detection(val isRecord: Boolean, val cleared: Set<Long> = emptySet())

/**
 * Personal-record rules (Detail §12, FR-030). Weight-and-reps exercises keep the best weight at each rep count; the
 * single-field types (weight, reps, distance, time) keep one record, the best value ever. Weights compare in kg to 2
 * decimals, distances in metres to 2 decimals. Ties go to the earlier set: the earlier date, then the lower id.
 * Pending sets are never records and never compared against. Comparing on [Units.roundForStorage] keeps a weight typed
 * in lbs (stored unrounded) equal to the same weight typed in kg.
 */
object PersonalRecords {
    private val SINGLE_FIELD = setOf(ExerciseType.WEIGHT, ExerciseType.REPS, ExerciseType.DISTANCE, ExerciseType.TIME)

    fun hasRecords(type: ExerciseType): Boolean = type == ExerciseType.WEIGHT_AND_REPS || type in SINGLE_FIELD

    /** Not pending, of a type with records, and the type's record fields above 0. */
    fun isEligible(set: LoggedSet, type: ExerciseType): Boolean {
        val values = set.values
        return !set.isPending && when (type) {
            ExerciseType.WEIGHT_AND_REPS -> values.metricWeight > 0.0 && values.reps > 0
            ExerciseType.WEIGHT -> values.metricWeight > 0.0
            ExerciseType.REPS -> values.reps > 0
            ExerciseType.DISTANCE -> values.distance > 0.0
            ExerciseType.TIME -> values.durationSeconds > 0
            else -> false
        }
    }

    /**
     * Whether [candidate], just saved, is a record against the exercise's [others] (its other sets, with their current
     * flags), and which of their flags it clears. A weight-and-reps record clears flagged sets with weight ≤ and
     * reps ≤ its own; a single-field record clears every other flag.
     */
    fun detect(candidate: LoggedSet, others: List<LoggedSet>, type: ExerciseType): Detection {
        val rivals = others.filter { it.id != candidate.id && isEligible(it, type) }
        val isRecord = isEligible(candidate, type) && rivals.none { keepsFromRecord(it, candidate, type) }
        if (!isRecord) return Detection(isRecord = false)

        val flagged = others.filter { it.id != candidate.id && it.isPersonalRecord }
        val cleared = if (type == ExerciseType.WEIGHT_AND_REPS) {
            val weight = weightKey(candidate)
            flagged.filter { weightKey(it) <= weight && it.values.reps <= candidate.values.reps }
        } else {
            flagged
        }
        return Detection(isRecord = true, cleared = cleared.map { it.id }.toSet())
    }

    /** [rival] keeps [candidate] from being a record: it is better, or as good and earlier (Detail §12). */
    private fun keepsFromRecord(rival: LoggedSet, candidate: LoggedSet, type: ExerciseType): Boolean {
        val rivalFirst = isEarlier(rival, candidate)
        return if (type == ExerciseType.WEIGHT_AND_REPS) {
            val reps = rival.values.reps.compareTo(candidate.values.reps)
            val weight = weightKey(rival).compareTo(weightKey(candidate))
            reps >= 0 && (weight > 0 || (weight == 0 && (reps > 0 || rivalFirst)))
        } else {
            val score = singleFieldKey(rival, type).compareTo(singleFieldKey(candidate, type))
            score > 0 || (score == 0 && rivalFirst)
        }
    }

    internal fun isEarlier(a: LoggedSet, b: LoggedSet): Boolean = a.date < b.date || (a.date == b.date && a.id < b.id)

    /** Weight in hundredths of a kg. */
    internal fun weightKey(set: LoggedSet): Long = hundredths(set.values.metricWeight)

    /** The single-field record value: hundredths of a kg, reps, hundredths of a metre, or seconds. */
    internal fun singleFieldKey(set: LoggedSet, type: ExerciseType): Long = when (type) {
        ExerciseType.WEIGHT -> weightKey(set)
        ExerciseType.REPS -> set.values.reps.toLong()
        ExerciseType.DISTANCE -> hundredths(Units.toMetres(set.values.distance, set.values.distanceUnit))
        ExerciseType.TIME -> set.values.durationSeconds
        else -> 0
    }

    private fun hundredths(value: Double): Long = (Units.roundForStorage(value) * HUNDRED).roundToLong()

    private const val HUNDRED = 100.0
}
