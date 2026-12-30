package app.liftmatrix.core.model

import kotlinx.datetime.LocalDate

/**
 * The values of one set (Detail §3.2): weight in kilograms, reps, distance in its own unit, duration in seconds.
 * Which ones an exercise uses depends on its [ExerciseType]; the others are 0.
 */
data class SetValues(
    val metricWeight: Double = 0.0,
    val reps: Int = 0,
    val distance: Double = 0.0,
    val distanceUnit: DistanceUnit = DistanceUnit.DEFAULT,
    val durationSeconds: Long = 0,
) {
    /** Every value is 0: a placeholder row, never counted (FR-061). */
    val isAllZero: Boolean
        get() = metricWeight <= 0.0 && reps <= 0 && distance <= 0.0 && durationSeconds <= 0

    /** A form is valid when any field the exercise type shows is > 0 (Detail §4.2). */
    fun isValidFor(type: ExerciseType): Boolean =
        (type.hasWeight && metricWeight > 0.0) ||
            (type.hasReps && reps > 0) ||
            (type.hasDistance && distance > 0.0) ||
            (type.hasTime && durationSeconds > 0)

    /** The fields [type] has, with the others set to 0 (replace exercise, exercise type change). */
    fun keepingFieldsOf(type: ExerciseType): SetValues = copy(
        metricWeight = if (type.hasWeight) metricWeight else 0.0,
        reps = if (type.hasReps) reps else 0,
        distance = if (type.hasDistance) distance else 0.0,
        durationSeconds = if (type.hasTime) durationSeconds else 0,
    )
}

/** A `training_log` row (data-model.md). Position within a date is the row id order (Detail §4.3). */
data class LoggedSet(
    val id: Long,
    val exerciseId: Long,
    val date: LocalDate,
    val values: SetValues,
    val routineSetId: Long? = null,
    val timerAutoStart: Boolean = false,
    val isPersonalRecord: Boolean = false,
    val isComplete: Boolean = false,
    val isPending: Boolean = false,
) {
    /** An all-zero row. */
    val isPlaceholder: Boolean get() = values.isAllZero

    /** Counted in every set count and total: not all-zero and not pending (FR-061, Detail §9). */
    val isCounted: Boolean get() = !isPlaceholder && !isPending
}
