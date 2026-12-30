package app.liftmatrix.core.backup

import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.core.model.CommentOwnerType

internal data class StagedCategory(val id: Long, val name: String, val builtinKey: String?, val colour: Int)

internal data class StagedExercise(
    val id: Long,
    val name: String,
    val builtinKey: String?,
    val categoryId: Long,
    val type: Int,
    val notes: String?,
    val weightIncrement: Double?,
    val defaultGraph: Int?,
    val defaultRestTime: Int?,
    val weightUnit: Int,
    val favourite: Boolean,
)

internal data class StagedSet(
    val id: Long,
    val exerciseId: Long,
    val date: String,
    val weight: Double,
    val reps: Int,
    val unit: Int,
    val distance: Double,
    val duration: Long,
    val timerAutoStart: Boolean,
    val complete: Boolean,
    val pending: Boolean,
) {
    /** Every value is zero: *Add workouts* skips the set (Detail §13.2 *Add*). */
    val isEmpty: Boolean get() = weight == 0.0 && reps == 0 && distance == 0.0 && duration == 0L
}

internal data class StagedComment(val date: String, val text: String)

internal data class StagedWorkoutComment(val date: String, val text: String)

internal data class StagedWorkoutTime(val date: String, val start: String?, val end: String?)

internal data class StagedUnit(val id: Long, val type: Int, val longName: String, val shortName: String)

internal data class StagedMeasurement(
    val id: Long,
    val name: String,
    val builtinKey: String?,
    val unitId: Long,
    val goalType: Int,
    val goalValue: Double,
    val custom: Boolean,
    val enabled: Boolean,
)

internal data class StagedRecord(
    val measurementId: Long,
    val date: String,
    val time: String,
    val value: Double,
    val comment: String?,
)

/**
 * The staging copy as *Add workouts* reads it (Detail §13.2 *Add*): a current-version Lift Matrix database, whatever
 * the backup's kind. Rows come in `_id` order. Sets and measurement records, the only tables that grow with years of
 * use, are read one row at a time; everything else is read when this is made.
 */
internal class MergeSource(private val driver: SqlDriver) {
    val categories: List<StagedCategory> =
        driver.readRows("SELECT _id, name, builtin_key, colour FROM Category ORDER BY _id") {
            StagedCategory(long()!!, string()!!, string(), int()!!)
        }

    val exercises: List<StagedExercise> = driver.readRows(
        "SELECT _id, name, builtin_key, category_id, exercise_type_id, notes, weight_increment, default_graph_id, " +
            "default_rest_time, weight_unit_id, is_favourite FROM exercise ORDER BY _id",
    ) {
        StagedExercise(
            id = long()!!,
            name = string()!!,
            builtinKey = string(),
            categoryId = long()!!,
            type = int()!!,
            notes = string(),
            weightIncrement = double(),
            defaultGraph = int(),
            defaultRestTime = int(),
            weightUnit = int()!!,
            favourite = boolean(),
        )
    }

    /** Set comments by set id. The schema allows one per set; were there several, the newest would win. */
    val setComments: Map<Long, StagedComment> = driver.readRows(
        "SELECT owner_id, date, comment FROM Comment WHERE owner_type_id = ${CommentOwnerType.SET} ORDER BY _id",
    ) { long()!! to StagedComment(string()!!, string()!!) }.toMap()

    val workoutComments: List<StagedWorkoutComment> =
        driver.readRows("SELECT date, comment FROM WorkoutComment ORDER BY _id") {
            StagedWorkoutComment(string()!!, string()!!)
        }

    val workoutTimes: List<StagedWorkoutTime> =
        driver.readRows("SELECT workout_date, start_date_time, end_date_time FROM WorkoutTime ORDER BY _id") {
            StagedWorkoutTime(string()!!, string(), string())
        }

    val units: Map<Long, StagedUnit> =
        driver.readRows("SELECT _id, type, long_name, short_name FROM MeasurementUnit ORDER BY _id") {
            StagedUnit(long()!!, int()!!, string()!!, string()!!)
        }.associateBy { it.id }

    val measurements: List<StagedMeasurement> = driver.readRows(
        "SELECT _id, name, builtin_key, unit_id, goal_type, goal_value, custom, enabled FROM Measurement ORDER BY _id",
    ) { StagedMeasurement(long()!!, string()!!, string(), long()!!, int()!!, double()!!, boolean(), boolean()) }

    private val setCount = count("SELECT count(*) FROM training_log")
    private val recordCount = count("SELECT count(*) FROM MeasurementRecord")
    private val exercisesWithSets = count("SELECT count(DISTINCT exercise_id) FROM training_log")

    /** Rows the merge steps through, for its progress: recalculating records counts one step per exercise. */
    fun steps(tracksRecords: Boolean): Int =
        categories.size + exercises.size + setCount + workoutComments.size + workoutTimes.size + measurements.size +
            recordCount + if (tracksRecords) exercisesWithSets else 0

    fun forEachSet(block: (StagedSet) -> Unit) = driver.forEachRow(
        "SELECT _id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds, timer_auto_start, " +
            "is_complete, is_pending_update FROM training_log ORDER BY _id",
    ) {
        block(
            StagedSet(
                id = long()!!,
                exerciseId = long()!!,
                date = string()!!,
                weight = double()!!,
                reps = int()!!,
                unit = int()!!,
                distance = double()!!,
                duration = long()!!,
                timerAutoStart = boolean(),
                complete = boolean(),
                pending = boolean(),
            ),
        )
    }

    fun forEachRecord(block: (StagedRecord) -> Unit) = driver.forEachRow(
        "SELECT measurement_id, date, time, value, comment FROM MeasurementRecord ORDER BY _id",
    ) { block(StagedRecord(long()!!, string()!!, string()!!, double()!!, string())) }

    private fun count(sql: String): Int = driver.readRows(sql) { int()!! }.first()
}
