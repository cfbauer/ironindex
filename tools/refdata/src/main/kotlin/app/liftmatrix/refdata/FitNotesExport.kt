package app.liftmatrix.refdata

import app.liftmatrix.core.backup.FitNotesFixture
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Writes the reference history again as a FitNotes version 22 backup, from the Lift Matrix backup's rows, for SC-003b's
 * import timings (*Replace all data* from FitNotes). The tables come from the version 22 schema the shared tests use
 * ([FitNotesFixture.DDL], from contracts/fitnotes-import.md), and every row is one the conversion keeps, so the
 * import does the full work with nothing dropped: ids, names and values are the Lift Matrix ones, `unit` stays 2–5,
 * no routine link is 0 and every comment sits on a set. The `settings` row keeps metric units and record tracking on,
 * so the import also recalculates records.
 */
internal object FitNotesExport {
    const val USER_VERSION: Long = FitNotesFixture.USER_VERSION

    fun write(from: File, to: File) {
        listOf("", "-journal", "-wal", "-shm").forEach { File(to.path + it).delete() }
        DriverManager.getConnection("jdbc:sqlite:${to.path}").use { connection ->
            connection.execute("ATTACH DATABASE '${from.path.replace("'", "''")}' AS liftmatrix")
            connection.autoCommit = false
            FitNotesFixture.DDL.forEach { connection.execute(it) }
            COPIES.forEach { connection.execute(it) }
            connection.execute("PRAGMA user_version = $USER_VERSION")
            connection.commit()
            connection.autoCommit = true
            connection.execute("DETACH DATABASE liftmatrix")
            connection.execute("VACUUM")
        }
    }

    private fun Connection.execute(sql: String) {
        createStatement().use { it.execute(sql) }
    }

    /** One statement per FitNotes table, from the attached Lift Matrix backup. */
    private val COPIES = listOf(
        "INSERT INTO android_metadata (locale) VALUES ('en_US')",
        copy("Category", "_id, name, colour, sort_order"),
        copy(
            "exercise",
            "_id, name, category_id, exercise_type_id, notes, weight_increment, default_graph_id, default_rest_time, " +
                "weight_unit_id, is_favourite",
        ),
        copy(
            "training_log",
            "_id, exercise_id, date, metric_weight, reps, unit, routine_section_exercise_set_id, timer_auto_start, " +
                "is_personal_record, is_personal_record_first, is_complete, is_pending_update, distance, " +
                "duration_seconds",
            "_id, exercise_id, date, metric_weight, reps, unit, ifnull(routine_section_exercise_set_id, 0), " +
                "timer_auto_start, is_personal_record, 0, is_complete, is_pending_update, distance, duration_seconds",
        ),
        copy("Comment", "_id, date, owner_type_id, owner_id, comment"),
        copy("WorkoutComment", "_id, date, comment"),
        copy(
            "WorkoutTime",
            "_id, workout_date, start_date_time, end_date_time",
            "_id, workout_date, ifnull(start_date_time, ''), ifnull(end_date_time, '')",
        ),
        copy("Routine", "_id, name, notes"),
        copy("RoutineSection", "_id, routine_id, name, sort_order"),
        copy("RoutineSectionExercise", "_id, routine_section_id, exercise_id, sort_order, populate_sets_type"),
        copy(
            "RoutineSectionExerciseSet",
            "_id, routine_section_exercise_id, metric_weight, reps, sort_order, distance, duration_seconds, unit",
        ),
        copy("MeasurementUnit", "_id, type, long_name, short_name"),
        // A seeded measurement is `custom` 0 in FitNotes, which the import matches back to its built-in by name.
        copy(
            "Measurement",
            "_id, name, unit_id, goal_type, goal_value, custom, enabled, sort_order",
            "_id, name, unit_id, goal_type, goal_value, builtin_key IS NULL, enabled, sort_order",
        ),
        copy("MeasurementRecord", "_id, measurement_id, date, time, value, comment"),
        copy("Plate", "_id, weight, unit, count, enabled, colour, width_ratio, height_ratio"),
        copy("Barbell", "_id, weight, unit, exercise_id"),
        "INSERT INTO settings (_id, metric, track_personal_records) VALUES (1, 1, 1)",
    )

    /** Copies [table]'s [columns] from the attached backup, each from the matching expression of [from]. */
    private fun copy(table: String, columns: String, from: String = columns): String =
        "INSERT INTO $table ($columns) SELECT $from FROM liftmatrix.$table"
}
