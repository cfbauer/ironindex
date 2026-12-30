package app.liftmatrix.core.export

import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.format.Durations
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** The Share Workout options (Detail §4.7). All off by default. */
data class ShareOptions(
    val personalRecords: Boolean = false,
    val workoutComments: Boolean = false,
    val workoutTime: Boolean = false,
    val bodyWeight: Boolean = false,
    val totalWorkoutVolume: Boolean = false,
    val totalWorkoutSets: Boolean = false,
    val totalWorkoutReps: Boolean = false,
    val totalExerciseVolume: Boolean = false,
    val totalExerciseSets: Boolean = false,
    val totalExerciseReps: Boolean = false,
) {
    companion object {
        val ALL = ShareOptions(true, true, true, true, true, true, true, true, true, true)
    }
}

/** One ticked set and its set comment. */
data class ShareSet(val set: LoggedSet, val comment: String? = null)

/** One exercise, its display unit, and its ticked sets in day order. */
data class ShareExercise(
    val name: String,
    val type: ExerciseType,
    val weightUnit: WeightUnit,
    val sets: List<ShareSet>,
)

data class WorkoutTimeRange(val start: LocalDateTime?, val end: LocalDateTime?)

/** The day's body weight in its own unit, for example 82.5 and "kg". */
data class BodyWeight(val value: Double, val unit: String)

/** Everything a share can include. [workoutUnit] is the app-wide unit, used for the workout volume. */
data class ShareWorkout(
    val date: LocalDate,
    val exercises: List<ShareExercise>,
    val workoutUnit: WeightUnit,
    val workoutComment: String? = null,
    val workoutTime: WorkoutTimeRange? = null,
    val bodyWeight: BodyWeight? = null,
)

/** Words and locale formats for the share text, from the platform's string resources (FR-005). */
interface ShareTextLabels {
    /** First line, with the locale-formatted date. */
    fun title(date: LocalDate): String

    /** A time in the device's 12- or 24-hour pattern, with ` MMM d` when [includeDate]. */
    fun time(dateTime: LocalDateTime, includeDate: Boolean): String

    /** "5 reps", "1 rep". */
    fun reps(count: Int): String

    /** "Body weight: 82.5 kg", given "82.5 kg". */
    fun bodyWeight(value: String): String

    /** "Volume: 2750.0 kg", given "2750.0 kg". */
    fun volume(value: String): String

    /** "Sets: 12". */
    fun sets(count: Int): String

    /** "Reps: 60". */
    fun totalReps(count: Int): String

    /** The PR tag's text, shown in brackets. */
    val personalRecord: String
}

/**
 * Share Workout text (contracts/share-text.md, Detail §4.7). Lines, top to bottom:
 * - the title, then the optional workout lines: time range, body weight, totals, workout comment;
 * - a blank line, then per exercise `** Name **`, its optional totals line, and one `- ` line per set.
 *
 * Only counted sets appear (FR-061): placeholders and planned (pending) sets are left out, and an exercise with
 * none is left out entirely. Totals use the same sets. Workout volume is in the app-wide unit; each exercise's
 * weights and volume are in its own display unit. Volume is Σ weight × reps over weight-and-reps exercises.
 */
class ShareTextFormatter(private val labels: ShareTextLabels, private val numbers: NumberFormatter) {
    fun format(workout: ShareWorkout, options: ShareOptions): String {
        val exercises = workout.exercises
            .map { exercise -> exercise to exercise.sets.filter { it.set.isCounted } }
            .filter { (_, sets) -> sets.isNotEmpty() }

        val header = buildList {
            add(labels.title(workout.date))
            if (options.workoutTime) workout.workoutTime?.let { timeLine(it) }?.let(::add)
            if (options.bodyWeight) {
                workout.bodyWeight?.let { add(labels.bodyWeight("${decimal(it.value)} ${it.unit}")) }
            }
            totalsLine(
                volume = if (options.totalWorkoutVolume) workoutVolume(exercises, workout.workoutUnit) else null,
                sets = if (options.totalWorkoutSets) exercises.sumOf { (_, sets) -> sets.size } else null,
                reps = if (options.totalWorkoutReps) exercises.sumOf { (_, sets) -> repsOf(sets) } else null,
            )?.let(::add)
            if (options.workoutComments) workout.workoutComment?.takeIf { it.isNotBlank() }?.let(::add)
        }

        val blocks = exercises.map { (exercise, sets) -> exerciseBlock(exercise, sets, options) }
        return (listOf(header.joinToString("\n")) + blocks).joinToString("\n\n")
    }

    private fun exerciseBlock(exercise: ShareExercise, sets: List<ShareSet>, options: ShareOptions): String =
        buildList {
            add("** ${exercise.name} **")
            val isWeightAndReps = exercise.type == ExerciseType.WEIGHT_AND_REPS
            totalsLine(
                volume = if (options.totalExerciseVolume && isWeightAndReps) {
                    volume(sets.sumOf { it.set.values.metricWeight * it.set.values.reps }, exercise.weightUnit)
                } else {
                    null
                },
                sets = if (options.totalExerciseSets) sets.size else null,
                reps = if (options.totalExerciseReps && exercise.type.hasReps) repsOf(sets) else null,
            )?.let(::add)
            sets.forEach { add(setLine(exercise, it, options)) }
        }.joinToString("\n")

    private fun setLine(exercise: ShareExercise, share: ShareSet, options: ShareOptions): String {
        val values = share.set.values
        val type = exercise.type
        val parts = buildList {
            if (type.hasWeight) add(volume(values.metricWeight, exercise.weightUnit))
            if (type.hasReps) add(labels.reps(values.reps))
            if (type.hasDistance) add("${decimal(values.distance)} ${values.distanceUnit.symbol}")
            if (type.hasTime) add(Durations.format(values.durationSeconds))
        }
        val tags = buildList {
            if (options.personalRecords && share.set.isPersonalRecord) add("[${labels.personalRecord}]")
            if (options.workoutComments) share.comment?.takeIf { it.isNotBlank() }?.let { add("[$it]") }
        }
        return (listOf("- " + parts.joinToString(" x ")) + tags).joinToString(" ")
    }

    /** `<start> - <end> (<duration>)`; just `<start> -` while the timer runs; nothing without a start. */
    private fun timeLine(range: WorkoutTimeRange): String? = range.start?.let { start ->
        val startText = labels.time(start, includeDate = false)
        val end = range.end
        if (end == null) {
            "$startText -"
        } else {
            val endText = labels.time(end, includeDate = end.date != start.date)
            val seconds = (end.toInstant(TimeZone.UTC) - start.toInstant(TimeZone.UTC)).inWholeSeconds
            "$startText - $endText (${Durations.format(seconds.coerceAtLeast(0))})"
        }
    }

    private fun repsOf(sets: List<ShareSet>): Int = sets.sumOf { it.set.values.reps }

    private fun totalsLine(volume: String?, sets: Int?, reps: Int?): String? =
        listOfNotNull(
            volume?.let(labels::volume),
            sets?.let(labels::sets),
            reps?.let(labels::totalReps),
        ).takeIf { it.isNotEmpty() }?.joinToString(", ")

    private fun workoutVolume(exercises: List<Pair<ShareExercise, List<ShareSet>>>, unit: WeightUnit): String =
        volume(
            exercises
                .filter { (exercise, _) -> exercise.type == ExerciseType.WEIGHT_AND_REPS }
                .sumOf { (_, sets) -> sets.sumOf { it.set.values.metricWeight * it.set.values.reps } },
            unit,
        )

    /** A weight (or volume) in [unit] with its unit string: `100.0 kg`, `225.0 lbs`. */
    private fun volume(kg: Double, unit: WeightUnit): String = "${decimal(weightIn(kg, unit))} ${unit.symbol}"

    private fun weightIn(kg: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> kg
        WeightUnit.LBS -> Units.kgToLbs(kg)
    }

    /** Weights, distances and body weight: one to two decimals, as `100.0` and `102.25` (Detail §4.7). */
    private fun decimal(value: Double): String = numbers.format(value, maxDecimals = 2, minDecimals = 1)
}
