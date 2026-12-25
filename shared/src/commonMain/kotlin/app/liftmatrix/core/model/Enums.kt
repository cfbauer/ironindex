package app.liftmatrix.core.model

/** Field a set or goal can carry. Which ones an exercise shows depends on its [ExerciseType]. */
enum class SetField { WEIGHT, REPS, DISTANCE, TIME }

/** `exercise.exercise_type_id` (Detail §3.3). */
enum class ExerciseType(val id: Int, val fields: Set<SetField>) {
    WEIGHT_AND_REPS(0, setOf(SetField.WEIGHT, SetField.REPS)),
    DISTANCE_AND_TIME(1, setOf(SetField.DISTANCE, SetField.TIME)),
    WEIGHT_AND_DISTANCE(2, setOf(SetField.WEIGHT, SetField.DISTANCE)),
    WEIGHT_AND_TIME(3, setOf(SetField.WEIGHT, SetField.TIME)),
    REPS_AND_DISTANCE(4, setOf(SetField.REPS, SetField.DISTANCE)),
    REPS_AND_TIME(5, setOf(SetField.REPS, SetField.TIME)),
    WEIGHT(6, setOf(SetField.WEIGHT)),
    REPS(7, setOf(SetField.REPS)),
    DISTANCE(8, setOf(SetField.DISTANCE)),
    TIME(9, setOf(SetField.TIME)),
    ;

    val hasWeight: Boolean get() = SetField.WEIGHT in fields
    val hasReps: Boolean get() = SetField.REPS in fields
    val hasDistance: Boolean get() = SetField.DISTANCE in fields
    val hasTime: Boolean get() = SetField.TIME in fields

    fun supports(goal: GoalType): Boolean = fields.containsAll(goal.requires)

    fun supports(graph: GraphType): Boolean = fields.containsAll(graph.requires)

    companion object {
        fun fromId(id: Int): ExerciseType = entries.firstOrNull { it.id == id } ?: unknown("exercise_type_id", id)
    }
}

/** `exercise.weight_unit_id`: the exercise's display unit for weight (Detail §3.2). */
enum class WeightUnitChoice(val id: Int) {
    DEFAULT(0),
    METRIC(1),
    IMPERIAL(2),
    ;

    companion object {
        fun fromId(id: Int): WeightUnitChoice = entries.firstOrNull { it.id == id } ?: unknown("weight_unit_id", id)
    }
}

/** A resolved weight display unit (the app-wide unit, or the exercise's override). Unit strings are `kg`/`lbs`. */
enum class WeightUnit(val symbol: String) {
    KG("kg"),
    LBS("lbs"),
}

/** Distance unit stored with each distance (`training_log.unit` and others), 2 to 5. Never 0 (Detail §3.2). */
enum class DistanceUnit(val id: Int, val metres: Double, val symbol: String) {
    METRES(2, 1.0, "m"),
    KILOMETRES(3, 1000.0, "km"),
    FEET(4, 0.3048, "ft"),
    MILES(5, 1609.344, "mi"),
    ;

    companion object {
        val DEFAULT: DistanceUnit = METRES

        fun fromId(id: Int): DistanceUnit = entries.firstOrNull { it.id == id } ?: unknown("distance unit", id)
    }
}

/** `Plate.unit` and `Barbell.unit` (Detail §3.3). */
enum class PlateUnit(val id: Int) {
    KG(0),
    LBS(1),
    ;

    companion object {
        fun fromId(id: Int): PlateUnit = entries.firstOrNull { it.id == id } ?: unknown("plate unit", id)
    }
}

/** `RoutineSectionExercise.populate_sets_type` (Detail §3.3, §6). */
enum class PopulateSetsType(val id: Int) {
    NONE(0),
    PREDEFINED_SETS(1),
    COPY_PREVIOUS_WORKOUT(2),
    ;

    companion object {
        fun fromId(id: Int): PopulateSetsType = entries.firstOrNull { it.id == id } ?: unknown("populate_sets_type", id)
    }
}

/**
 * `graph_type_id` (Detail §3.3, §8). [requires] is what the exercise's type must have for the graph to apply: a type
 * change removes graph favourites and default graphs its new type no longer supports (Detail §5).
 */
enum class GraphType(val id: Int, val requires: Set<SetField>) {
    ESTIMATED_1RM(0, setOf(SetField.WEIGHT, SetField.REPS)),
    MAX_WEIGHT(1, setOf(SetField.WEIGHT)),
    VOLUME(2, setOf(SetField.WEIGHT, SetField.REPS)),
    TOTAL_REPS(3, setOf(SetField.REPS)),
    MAX_REPS(4, setOf(SetField.REPS)),
    MAX_DISTANCE(5, setOf(SetField.DISTANCE)),
    MAX_TIME(6, setOf(SetField.TIME)),
    MAX_SPEED(7, setOf(SetField.DISTANCE, SetField.TIME)),
    TOTAL_DISTANCE(8, setOf(SetField.DISTANCE)),
    TOTAL_TIME(9, setOf(SetField.TIME)),
    WEIGHT_AND_REPS(10, setOf(SetField.WEIGHT, SetField.REPS)),
    PERSONAL_RECORDS(11, setOf(SetField.WEIGHT, SetField.REPS)),
    MAX_PACE(12, setOf(SetField.DISTANCE, SetField.TIME)),
    MAX_VOLUME(13, setOf(SetField.WEIGHT, SetField.REPS)),
    ;

    companion object {
        fun fromId(id: Int): GraphType = entries.firstOrNull { it.id == id } ?: unknown("graph_type_id", id)
    }
}

/**
 * `Goal.type_id` (Detail §3.3, §9). [requires] is "the fields the exercise must have" (Max Volume asks for a weight
 * but needs weight and reps); a type change deletes goals its new type doesn't support (Detail §5).
 */
enum class GoalType(val id: Int, val requires: Set<SetField>) {
    MAX_WEIGHT(0, setOf(SetField.WEIGHT)),
    MAX_REPS(1, setOf(SetField.REPS)),
    TOTAL_VOLUME(2, setOf(SetField.WEIGHT, SetField.REPS)),
    TOTAL_REPS(3, setOf(SetField.REPS)),
    MAX_DISTANCE(4, setOf(SetField.DISTANCE)),
    MAX_DURATION(5, setOf(SetField.TIME)),
    TOTAL_DISTANCE(6, setOf(SetField.DISTANCE)),
    TOTAL_DURATION(7, setOf(SetField.TIME)),
    MAX_WEIGHT_AND_REPS(8, setOf(SetField.WEIGHT, SetField.REPS)),
    ESTIMATED_1RM(9, setOf(SetField.WEIGHT, SetField.REPS)),
    MAX_VOLUME(10, setOf(SetField.WEIGHT, SetField.REPS)),
    MAX_WORKOUT_VOLUME(11, setOf(SetField.WEIGHT, SetField.REPS)),
    MAX_WORKOUT_REPS(12, setOf(SetField.REPS)),
    MAX_WORKOUT_DISTANCE(13, setOf(SetField.DISTANCE)),
    MAX_WORKOUT_DURATION(14, setOf(SetField.TIME)),
    ;

    companion object {
        fun fromId(id: Int): GoalType = entries.firstOrNull { it.id == id } ?: unknown("Goal.type_id", id)
    }
}

/** `Measurement.goal_type` (Detail §3.3, §10). */
enum class MeasurementGoalType(val id: Int) {
    NONE(0),
    INCREASE(1),
    DECREASE(2),
    SPECIFIC(3),
    ;

    companion object {
        fun fromId(id: Int): MeasurementGoalType =
            entries.firstOrNull { it.id == id } ?: unknown("Measurement.goal_type", id)
    }
}

/** `MeasurementUnit.type` (Detail §3.3). Seeded units are 1 none, 2 kg, 3 lbs, 4 cm, 5 in, 6 %. */
enum class MeasurementUnitType(val id: Int) {
    NONE(0),
    WEIGHT(1),
    LENGTH(2),
    PERCENT(3),
    CUSTOM(4),
    ;

    companion object {
        fun fromId(id: Int): MeasurementUnitType =
            entries.firstOrNull { it.id == id } ?: unknown("MeasurementUnit.type", id)
    }
}

/** Graph favourite period (`ExerciseGraphFavourite.time_period`, Detail §3.1). */
enum class TimePeriod(val id: Int) {
    ONE_MONTH(0),
    THREE_MONTHS(1),
    SIX_MONTHS(2),
    ONE_YEAR(3),
    ALL(4),
    CUSTOM(5),
    ;

    companion object {
        fun fromId(id: Int): TimePeriod = entries.firstOrNull { it.id == id } ?: unknown("time_period", id)
    }
}

/** `Comment.owner_type_id`. */
object CommentOwnerType {
    const val SET: Int = 1
}

private fun unknown(what: String, id: Int): Nothing = throw IllegalArgumentException("Unknown $what: $id")
