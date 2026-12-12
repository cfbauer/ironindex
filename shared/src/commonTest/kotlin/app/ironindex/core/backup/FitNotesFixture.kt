package app.ironindex.core.backup

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import app.ironindex.core.db.exec
import app.ironindex.core.db.openRawTestDriver
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random

/**
 * Builds a FitNotes backup at test time (contracts/fitnotes-import.md, Tests; SC-011). The tables come from the
 * version 22 DDL in the contract's appendix, unchanged; every row is synthetic. A real user's backup is never
 * committed.
 *
 * The rows plant every conversion rule, and [planted] names a row that breaks each `CHECK`, `UNIQUE` and foreign key
 * of the IronIndex schema, so the conversion must fix or drop it. Variants: [write] can leave out whole tables or
 * single columns (`"Goal"`, `"training_log.unit"`) and override `settings` columns.
 */
object FitNotesFixture {
    const val USER_VERSION: Long = 22

    /** A row that breaks one IronIndex constraint: the ids the conversion keeps (fixed) and the ids it leaves out. */
    data class Planted(val table: String, val kept: List<Long> = emptyList(), val removed: List<Long> = emptyList()) {
        val ids: List<Long> get() = kept + removed
    }

    /** `Table.column` names a FitNotes file must have (Detail §13.5), in the identification order. */
    val REQUIRED_COLUMNS: List<String> = listOf(
        "Category.name",
        "exercise.name", "exercise.category_id", "exercise.exercise_type_id",
        "training_log.exercise_id", "training_log.date", "training_log.metric_weight", "training_log.reps",
    )

    /** Tables the identification needs; every other table may be missing. */
    val CORE_TABLES: List<String> = listOf("Category", "exercise", "training_log")

    /** The settings row of the default fixture (FitNotes column → value), close to a real imperial install. */
    val SETTINGS: Map<String, Any?> = mapOf(
        "metric" to 0L,
        "first_day_of_week" to 2L,
        "selected_navigation_item_id" to -1L,
        "weight_increment" to 2.5,
        "body_weight_increment" to 0.1,
        "body_weight_goal" to 0L,
        "body_weight_goal_weight" to 0L,
        "body_weight_show_in_workout_log" to 0L,
        "estimated_1rm_max_reps_to_include" to 12L,
        "estimated_1rm_max_apply_to_graph" to 1L,
        "track_personal_records" to 1L,
        "mark_sets_complete" to 1L,
        "auto_select_next_set" to 1L,
        "keep_screen_on" to 1L,
        "graph_show_points" to 0L,
        "graph_show_trend_line" to 1L,
        "graph_start_at_zero" to 1L,
        "rest_timer_seconds" to 150L,
        "rest_timer_vibrate" to 1L,
        "rest_timer_sound" to 1L,
        "rest_timer_volume" to 0.7,
        "rest_timer_auto_start" to 1L,
        "calendar_detail_visible" to 1L,
        "calendar_category_dots_visible" to 0L,
        "calendar_navigation_bar_visible" to 0L,
        "calendar_history_category_dots_visible" to 0L,
        "calendar_history_category_names_visible" to 0L,
        "calendar_history_sets_visible" to 0L,
        "category_sort_order" to 0L,
        "category_show_colours" to 1L,
        "measurement_tracker_initial_load" to 0L,
        "measurement_show_in_workout_log" to 1L,
        "workout_graph_default_graph_type" to 7L,
        "workout_graph_default_time_period" to 7L,
        "analysis_breakdown_breakdown_type" to -1L,
        "analysis_breakdown_time_period" to -1L,
        "exercise_list_detail_type_id" to 3L,
        "workout_timer_auto_start_enabled" to 1L,
        "workout_timer_auto_stop_enabled" to 0L,
        "home_screen_limit_type_id" to 0L,
        "home_screen_limit_value" to 10L,
        "home_screen_category_visibility_id" to 0L,
        "home_screen_skip_empty_dates" to 1L,
        "app_theme_id" to 1L,
    )

    // Exercise ids used by the tests.
    const val BENCH = 1L
    const val DEADLIFT = 2L
    const val SQUAT = 3L
    const val RUNNING = 4L
    const val PLANK = 5L
    const val BENCH_DUPLICATE = 6L
    const val UNNAMED_EXERCISE = 7L
    const val PULL_UP = 8L
    const val ORPHAN_EXERCISE = 9L

    /** Sets that are records when recalculated (tracking on), and the ones FitNotes flagged (kept when it is off). */
    val RECOMPUTED_RECORDS: Set<Long> = setOf(4, 5, 6, 8, 15)
    val FITNOTES_RECORDS: Set<Long> = setOf(1, 16)

    /** What the conversion leaves out of the default fixture, by kind (the *Add workouts* summary). */
    val DROPPED: Map<DroppedKind, Int> = mapOf(
        DroppedKind.EXERCISES to 1,
        DroppedKind.SETS to 7,
        DroppedKind.COMMENTS_ON_DELETED_SETS to 1,
        DroppedKind.COMMENTS to 3,
        DroppedKind.WORKOUT_COMMENTS to 2,
        DroppedKind.WORKOUT_TIMES to 2,
        DroppedKind.ROUTINE_SECTIONS to 1,
        DroppedKind.ROUTINE_EXERCISES to 4,
        DroppedKind.ROUTINE_SETS to 5,
        DroppedKind.GOALS to 7,
        DroppedKind.MEASUREMENTS to 1,
        DroppedKind.MEASUREMENT_RECORDS to 5,
        DroppedKind.PLATES to 6,
        DroppedKind.BARS to 5,
        DroppedKind.GRAPH_FAVOURITES to 2,
        DroppedKind.REP_MAX_GRID_FAVOURITES to 1,
        DroppedKind.WORKOUT_GROUPS to 1,
    )

    /**
     * One planted case per IronIndex constraint, keyed as the constraint-coverage test names them:
     * `CHECK table.column`, `CHECK table` (a table constraint), `UNIQUE table(columns)` and `FK table.column`.
     */
    val planted: Map<String, Planted> = mapOf(
        "CHECK Barbell.weight" to Planted("Barbell", removed = listOf(5)),
        "CHECK Barbell.unit" to Planted("Barbell", removed = listOf(6)),
        "CHECK Barbell.exercise_id" to Planted("Barbell", removed = listOf(7)),
        "UNIQUE Barbell(exercise_id, unit)" to Planted("Barbell", kept = listOf(4), removed = listOf(3)),
        "CHECK Category.name" to Planted("Category", kept = listOf(3)),
        "CHECK Comment.owner_type_id" to Planted("Comment", removed = listOf(4)),
        "CHECK Comment.comment" to Planted("Comment", removed = listOf(6)),
        "CHECK exercise.name" to Planted("exercise", kept = listOf(PULL_UP)),
        "FK exercise.category_id" to Planted("exercise", removed = listOf(ORPHAN_EXERCISE)),
        "CHECK exercise.exercise_type_id" to Planted("exercise", kept = listOf(10)),
        "CHECK exercise.weight_increment" to Planted("exercise", kept = listOf(11)),
        "CHECK exercise.default_graph_id" to Planted("exercise", kept = listOf(12)),
        "CHECK exercise.default_rest_time" to Planted("exercise", kept = listOf(13)),
        "CHECK exercise.weight_unit_id" to Planted("exercise", kept = listOf(14)),
        "CHECK exercise.is_favourite" to Planted("exercise", kept = listOf(15)),
        "FK ExerciseGraphFavourite.exercise_id" to Planted("ExerciseGraphFavourite", removed = listOf(2)),
        "CHECK ExerciseGraphFavourite.graph_type_id" to Planted("ExerciseGraphFavourite", removed = listOf(3)),
        "CHECK ExerciseGraphFavourite.is_default" to Planted("ExerciseGraphFavourite", kept = listOf(6)),
        "CHECK ExerciseGraphFavourite.time_period" to Planted("ExerciseGraphFavourite", kept = listOf(4)),
        "CHECK Goal.type_id" to Planted("Goal", removed = listOf(3)),
        "FK Goal.exercise_id" to Planted("Goal", removed = listOf(4)),
        "CHECK Goal.metric_weight" to Planted("Goal", removed = listOf(5)),
        "CHECK Goal.reps" to Planted("Goal", removed = listOf(6)),
        "CHECK Goal.unit" to Planted("Goal", kept = listOf(1)),
        "CHECK Goal.distance" to Planted("Goal", removed = listOf(7)),
        "CHECK Goal.duration_seconds" to Planted("Goal", removed = listOf(8)),
        "CHECK Goal" to Planted("Goal", kept = listOf(2)),
        "CHECK MeasurementUnit.type" to Planted("MeasurementUnit", kept = listOf(7)),
        "CHECK Measurement.name" to Planted("Measurement", kept = listOf(6)),
        "FK Measurement.unit_id" to Planted("Measurement", removed = listOf(7)),
        "CHECK Measurement.goal_type" to Planted("Measurement", kept = listOf(8)),
        "CHECK Measurement.custom" to Planted("Measurement", kept = listOf(9)),
        "CHECK Measurement.enabled" to Planted("Measurement", kept = listOf(10)),
        "FK MeasurementRecord.measurement_id" to Planted("MeasurementRecord", removed = listOf(4)),
        "CHECK MeasurementRecord.date" to Planted("MeasurementRecord", removed = listOf(5)),
        "CHECK MeasurementRecord.value" to Planted("MeasurementRecord", removed = listOf(6)),
        "CHECK Plate.weight" to Planted("Plate", removed = listOf(3)),
        "CHECK Plate.unit" to Planted("Plate", removed = listOf(4)),
        "CHECK Plate.count" to Planted("Plate", removed = listOf(5)),
        "CHECK Plate.enabled" to Planted("Plate", kept = listOf(6)),
        "CHECK Plate.width_ratio" to Planted("Plate", removed = listOf(7)),
        "CHECK Plate.height_ratio" to Planted("Plate", removed = listOf(8)),
        "UNIQUE Plate(weight, unit)" to Planted("Plate", kept = listOf(2), removed = listOf(1)),
        "CHECK RepMaxGridFavourite.is_default" to Planted("RepMaxGridFavourite", kept = listOf(4)),
        "CHECK Routine.name" to Planted("Routine", kept = listOf(2)),
        "FK RoutineSection.routine_id" to Planted("RoutineSection", removed = listOf(3)),
        "FK RoutineSectionExercise.routine_section_id" to Planted("RoutineSectionExercise", removed = listOf(4)),
        "FK RoutineSectionExercise.exercise_id" to Planted("RoutineSectionExercise", removed = listOf(5)),
        "CHECK RoutineSectionExercise.populate_sets_type" to Planted("RoutineSectionExercise", kept = listOf(6)),
        "UNIQUE RoutineSectionExercise(routine_section_id, exercise_id)" to
            Planted("RoutineSectionExercise", kept = listOf(1), removed = listOf(3)),
        "FK RoutineSectionExerciseSet.routine_section_exercise_id" to
            Planted("RoutineSectionExerciseSet", removed = listOf(3)),
        "CHECK RoutineSectionExerciseSet.metric_weight" to Planted("RoutineSectionExerciseSet", removed = listOf(4)),
        "CHECK RoutineSectionExerciseSet.reps" to Planted("RoutineSectionExerciseSet", removed = listOf(5)),
        "CHECK RoutineSectionExerciseSet.distance" to Planted("RoutineSectionExerciseSet", removed = listOf(6)),
        "CHECK RoutineSectionExerciseSet.duration_seconds" to
            Planted("RoutineSectionExerciseSet", removed = listOf(7)),
        "CHECK RoutineSectionExerciseSet.unit" to Planted("RoutineSectionExerciseSet", kept = listOf(1)),
        "FK training_log.exercise_id" to Planted("training_log", removed = listOf(9)),
        "CHECK training_log.date" to Planted("training_log", removed = listOf(10)),
        "CHECK training_log.metric_weight" to Planted("training_log", removed = listOf(11)),
        "CHECK training_log.reps" to Planted("training_log", removed = listOf(12)),
        "CHECK training_log.unit" to Planted("training_log", kept = listOf(1)),
        "CHECK training_log.distance" to Planted("training_log", removed = listOf(13)),
        "CHECK training_log.duration_seconds" to Planted("training_log", removed = listOf(14)),
        "FK training_log.routine_section_exercise_set_id" to Planted("training_log", kept = listOf(2)),
        "CHECK training_log.timer_auto_start" to Planted("training_log", kept = listOf(15)),
        "CHECK training_log.is_personal_record" to Planted("training_log", kept = listOf(16)),
        "CHECK training_log.is_complete" to Planted("training_log", kept = listOf(17)),
        "CHECK training_log.is_pending_update" to Planted("training_log", kept = listOf(18)),
        "UNIQUE WorkoutComment(date)" to Planted("WorkoutComment", kept = listOf(1), removed = listOf(2)),
        "CHECK WorkoutComment.date" to Planted("WorkoutComment", removed = listOf(3)),
        "CHECK WorkoutComment.comment" to Planted("WorkoutComment", removed = listOf(4)),
        "UNIQUE WorkoutTime(workout_date)" to Planted("WorkoutTime", kept = listOf(2), removed = listOf(1)),
        "CHECK WorkoutTime.workout_date" to Planted("WorkoutTime", removed = listOf(3)),
    )

    private val TABLE_NAME = Regex("""CREATE TABLE (\w+)\s*\(""")

    /** The FitNotes version 22 schema, as in the appendix of contracts/fitnotes-import.md. */
    val DDL: List<String> = listOf(
        "CREATE TABLE android_metadata (locale TEXT)",
        "CREATE TABLE Category(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, colour INTEGER NOT NULL " +
            "DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE exercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, category_id INTEGER NOT " +
            "NULL, exercise_type_id INTEGER NOT NULL DEFAULT 0, notes TEXT, weight_increment INTEGER, " +
            "default_graph_id INTEGER, default_rest_time INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0, " +
            "is_favourite INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE training_log (_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_id INTEGER NOT NULL, date DATE " +
            "NOT NULL, metric_weight INTEGER NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, " +
            "routine_section_exercise_set_id INTEGER NOT NULL DEFAULT 0, timer_auto_start INTEGER NOT NULL DEFAULT " +
            "0, is_personal_record INTEGER NOT NULL DEFAULT 0, is_personal_record_first INTEGER NOT NULL DEFAULT 0, " +
            "is_complete INTEGER NOT NULL DEFAULT 0, is_pending_update INTEGER NOT NULL DEFAULT 0, distance INTEGER " +
            "NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE Routine(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, notes TEXT)",
        "CREATE TABLE RoutineSection(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_id INTEGER NOT NULL, name TEXT " +
            "NOT NULL, sort_order INTEGER NOT NULL DEFAULT '0')",
        "CREATE TABLE RoutineSectionExercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_section_id INTEGER NOT " +
            "NULL, exercise_id INTEGER NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0, populate_sets_type INTEGER " +
            "NOT NULL DEFAULT 0)",
        "CREATE TABLE RoutineSectionExerciseSet(_id INTEGER PRIMARY KEY AUTOINCREMENT, routine_section_exercise_id " +
            "INTEGER NOT NULL, metric_weight INTEGER NOT NULL, reps INTEGER NOT NULL, sort_order INTEGER NOT NULL " +
            "DEFAULT 0, distance INTEGER NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0, unit " +
            "INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE Comment (_id INTEGER PRIMARY KEY AUTOINCREMENT, date DATE NOT NULL, owner_type_id INTEGER NOT " +
            "NULL, owner_id INTEGER NOT NULL, comment TEXT NOT NULL)",
        "CREATE TABLE BodyWeight (_id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, body_weight_metric " +
            "REAL NOT NULL, body_fat REAL NOT NULL, comments TEXT)",
        "CREATE TABLE WorkoutGroup (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, date TEXT NOT NULL, " +
            "colour INTEGER NOT NULL, routine_section_id INTEGER, auto_jump_enabled INTEGER NOT NULL DEFAULT 1, " +
            "rest_timer_auto_start_enabled INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE WorkoutGroupExercise(_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_id INTEGER NOT NULL, " +
            "date TEXT NOT NULL, routine_section_id INTEGER NOT NULL, workout_group_id INTEGER NOT NULL)",
        "CREATE TABLE ExerciseGraphFavourite(_id INTEGER PRIMARY KEY AUTOINCREMENT, group_id INTEGER NOT NULL, " +
            "exercise_id INTEGER NOT NULL, graph_type_id INTEGER NOT NULL DEFAULT 0, time_period INTEGER NOT NULL " +
            "DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0, is_default INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE Goal (_id INTEGER PRIMARY KEY AUTOINCREMENT, type_id INTEGER NOT NULL, exercise_id INTEGER " +
            "NOT NULL, metric_weight INTEGER NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL, title TEXT, " +
            "target_date TEXT, sort_order INTEGER NOT NULL DEFAULT 0, distance INTEGER NOT NULL DEFAULT 0, " +
            "duration_seconds INTEGER NOT NULL DEFAULT 0, start_date TEXT)",
        "CREATE TABLE Barbell (_id INTEGER PRIMARY KEY AUTOINCREMENT, weight REAL NOT NULL, unit INTEGER NOT NULL " +
            "DEFAULT 0, exercise_id INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE Plate (_id INTEGER PRIMARY KEY AUTOINCREMENT, weight REAL NOT NULL, unit INTEGER NOT NULL " +
            "DEFAULT 0, count INTEGER NOT NULL DEFAULT 0, enabled INTEGER NOT NULL DEFAULT 0, " +
            "colour INTEGER NOT NULL DEFAULT 0, width_ratio REAL NOT NULL DEFAULT 1, " +
            "height_ratio REAL NOT NULL DEFAULT 1)",
        "CREATE TABLE WorkoutComment (_id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, comment TEXT NOT " +
            "NULL)",
        "CREATE TABLE MeasurementUnit (_id INTEGER PRIMARY KEY AUTOINCREMENT, type INTEGER NOT NULL DEFAULT 0, " +
            "long_name TEXT NOT NULL, short_name TEXT NOT NULL)",
        "CREATE TABLE Measurement (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, unit_id INTEGER NOT " +
            "NULL DEFAULT 0, goal_type INTEGER NOT NULL DEFAULT 0, goal_value REAL NOT NULL DEFAULT 0, custom " +
            "INTEGER NOT NULL DEFAULT 0, enabled INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY AUTOINCREMENT, measurement_id INTEGER NOT NULL, " +
            "date TEXT NOT NULL, time TEXT NOT NULL, value REAL NOT NULL, comment TEXT)",
        "CREATE TABLE RepMaxGridFavourite (_id INTEGER PRIMARY KEY AUTOINCREMENT, exercise_ids TEXT NOT NULL, " +
            "rep_counts TEXT NOT NULL, is_default INTEGER NOT NULL DEFAULT 0, sort_order INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE WorkoutTime (_id INTEGER PRIMARY KEY AUTOINCREMENT, workout_date TEXT NOT NULL, " +
            "start_date_time TEXT NOT NULL, end_date_time TEXT NOT NULL)",
        "CREATE TABLE settings (_id INTEGER PRIMARY KEY AUTOINCREMENT, metric INTEGER NOT NULL DEFAULT 0, " +
            "first_day_of_week INTEGER NOT NULL DEFAULT 0, selected_navigation_item_id INTEGER NOT NULL DEFAULT 0, " +
            "weight_increment INTEGER NOT NULL DEFAULT 0, body_weight_increment INTEGER, body_weight_goal INTEGER, " +
            "body_weight_goal_weight INTEGER, body_weight_show_in_workout_log INTEGER, " +
            "estimated_1rm_max_reps_to_include INTEGER, estimated_1rm_max_apply_to_graph INTEGER, " +
            "track_personal_records INTEGER, mark_sets_complete INTEGER, auto_select_next_set INTEGER, " +
            "keep_screen_on INTEGER, graph_show_points INTEGER, graph_show_trend_line INTEGER, graph_start_at_zero " +
            "INTEGER, rest_timer_seconds INTEGER, rest_timer_vibrate INTEGER, rest_timer_sound INTEGER, " +
            "rest_timer_volume INTEGER, rest_timer_auto_start INTEGER, calendar_detail_visible INTEGER, " +
            "calendar_category_dots_visible INTEGER, calendar_navigation_bar_visible INTEGER, " +
            "calendar_history_category_dots_visible INTEGER, calendar_history_category_names_visible INTEGER, " +
            "calendar_history_sets_visible INTEGER, category_sort_order INTEGER, category_show_colours INTEGER, " +
            "measurement_tracker_initial_load INTEGER, measurement_show_in_workout_log INTEGER, " +
            "workout_graph_default_graph_type INTEGER, workout_graph_default_time_period INTEGER, " +
            "analysis_breakdown_breakdown_type INTEGER, analysis_breakdown_time_period INTEGER, " +
            "exercise_list_detail_type_id INTEGER, workout_timer_auto_start_enabled INTEGER, " +
            "workout_timer_auto_stop_enabled INTEGER, home_screen_limit_type_id INTEGER, home_screen_limit_value " +
            "INTEGER, home_screen_category_visibility_id INTEGER, home_screen_skip_empty_dates INTEGER, " +
            "app_theme_id INTEGER)",
    )

    /** Table name → its column names, from [DDL]. */
    val columns: Map<String, List<String>> = DDL.associate { statement ->
        val table = TABLE_NAME.find(statement)!!.groupValues[1]
        table to definitions(statement).map { it.substringBefore(' ') }
    }

    /** Every table of the file. */
    val tables: List<String> get() = columns.keys.toList()

    /**
     * Writes the fixture to [path]. [without] leaves out tables (`"Goal"`) and columns (`"training_log.unit"`), as an
     * older FitNotes would; [settings] overrides `settings` columns (a null value stores NULL).
     */
    fun write(path: String, without: Set<String> = emptySet(), settings: Map<String, Any?> = emptyMap()) {
        FileSystem.SYSTEM.delete(path.toPath())
        val driver = openRawTestDriver(path)
        try {
            // One transaction: one connection and one write, instead of one per row.
            object : TransacterImpl(driver) {}.transaction {
                DDL.forEach { statement -> createTable(driver, statement, without) }
                rows(settings).forEach { (table, columns, values) -> insert(driver, table, columns, values, without) }
                driver.exec("PRAGMA user_version = $USER_VERSION")
            }
        } finally {
            driver.close()
        }
    }

    /** The fixture's bytes, written in [folder]. */
    fun bytes(
        folder: TempFolder,
        without: Set<String> = emptySet(),
        settings: Map<String, Any?> = emptyMap(),
    ): ByteArray {
        val path = folder.file("fixture-${Random.nextLong().toULong()}.fitnotes")
        write(path, without, settings)
        val file = path.toPath()
        return FileSystem.SYSTEM.read(file) { readByteArray() }.also { FileSystem.SYSTEM.delete(file) }
    }

    /** The fixture with some table and column names in other letter cases, which SQLite treats as the same names. */
    fun shouting(path: String) {
        write(path)
        val driver = openRawTestDriver(path)
        try {
            driver.exec("ALTER TABLE Category RENAME TO category_renamed")
            driver.exec("ALTER TABLE category_renamed RENAME TO CATEGORY")
            driver.exec("ALTER TABLE exercise RENAME COLUMN category_id TO CATEGORY_ID")
            driver.exec("ALTER TABLE training_log RENAME COLUMN metric_weight TO Metric_Weight")
            driver.exec("ALTER TABLE Measurement RENAME TO measurement_renamed")
            driver.exec("ALTER TABLE measurement_renamed RENAME TO MEASUREMENT")
        } finally {
            driver.close()
        }
    }

    private fun createTable(driver: SqlDriver, statement: String, without: Set<String>) {
        val table = TABLE_NAME.find(statement)!!.groupValues[1]
        if (table in without) return
        val kept = definitions(statement).filter { "$table.${it.substringBefore(' ')}" !in without }
        if (kept.isEmpty()) return // A table needs a column: leaving out its only one leaves out the table.
        driver.exec("CREATE TABLE $table (${kept.joinToString()})")
    }

    private fun insert(
        driver: SqlDriver,
        table: String,
        columns: List<String>,
        values: List<List<Any?>>,
        without: Set<String>,
    ) {
        if (table in without) return
        val kept = columns.indices.filter { "$table.${columns[it]}" !in without }
        if (kept.isEmpty()) return
        val names = kept.joinToString { columns[it] }
        val placeholders = kept.joinToString { "?" }
        values.forEach { row ->
            check(row.size == columns.size) { "$table row $row doesn't match $columns" }
            driver.execute(null, "INSERT INTO $table ($names) VALUES ($placeholders)", kept.size) {
                kept.forEachIndexed { index, column ->
                    when (val value = row[column]) {
                        null -> bindLong(index, null)
                        is Int -> bindLong(index, value.toLong())
                        is Long -> bindLong(index, value)
                        is Double -> bindDouble(index, value)
                        is String -> bindString(index, value)
                        else -> error("Unsupported value $value")
                    }
                }
            }
        }
    }

    private fun definitions(statement: String): List<String> =
        statement.substring(statement.indexOf('(') + 1, statement.lastIndexOf(')')).split(',').map { it.trim() }

    private data class TableRows(val table: String, val columns: List<String>, val values: List<List<Any?>>)

    private fun table(table: String, columns: String, vararg rows: List<Any?>) =
        TableRows(table, columns.split(',').map { it.trim() }, rows.toList())

    private fun r(vararg values: Any?): List<Any?> = values.toList()

    private const val RED = -1_754_827
    private const val BLUE = -14_575_885
    private const val GREEN = -11_751_600

    @Suppress("LongMethod") // The planted rows read best as one table each.
    private fun rows(settings: Map<String, Any?>): List<TableRows> = listOf(
        table("android_metadata", "locale", r("en_US")),
        table(
            "Category", "_id, name, colour, sort_order",
            r(1, "Chest", RED, 1),
            r(2, "Back", BLUE, 2),
            r(3, "  Legs  ", GREEN, 3), // trimmed
            r(4, "Chest", RED, 4), // taken: "Chest (2)"
            r(5, "", 0, 5), // empty: "Category (2)"
            r(6, "Cardio", 0, 6),
        ),
        table(
            "exercise",
            "_id, name, category_id, exercise_type_id, notes, weight_increment, default_graph_id, " +
                "default_rest_time, weight_unit_id, is_favourite",
            r(1, "Bench Press", 1, 0, "Pause at the bottom", 2.5, 0, 120, 0, 1),
            r(2, "Deadlift", 2, 0, null, null, null, null, 2, 0),
            r(3, "Squat", 3, 0, null, 5, 3, 180, 1, 0),
            r(4, "Running", 6, 1, null, null, null, null, 0, 0),
            r(5, "Plank", 6, 9, null, null, null, null, 0, 0),
            r(6, "Bench Press", 1, 0, null, null, null, null, 0, 0), // taken: "Bench Press (2)"
            r(7, "", 1, 7, null, null, null, null, 0, 0), // empty: "Exercise (2)"
            r(8, " Pull Up ", 2, 7, null, null, null, null, 0, 0), // trimmed
            r(9, "Orphan Curl", 99, 0, null, null, null, null, 0, 0), // missing category: dropped
            r(10, "Bad Type", 1, 12, null, null, null, null, 0, 0), // type → 0
            r(11, "Zero Increment", 1, 0, null, 0, null, null, 0, 0), // increment → NULL
            r(12, "Bad Graph", 1, 0, null, null, 20, null, 0, 0), // graph → NULL
            r(13, "Bad Rest", 1, 0, null, null, null, 0, 0, 0), // rest → NULL
            r(14, "Bad Unit", 1, 0, null, null, null, null, 5, 0), // unit → 0
            r(15, "Favourite Two", 1, 0, null, null, null, null, 0, 2), // favourite → 1
        ),
        table(
            "Routine", "_id, name, notes",
            r(1, "Push Day", "Heavy"),
            r(2, "   ", null), // blank: "Routine (2)"
            r(3, "Push Day", null), // taken: "Push Day (2)"
        ),
        table(
            "RoutineSection", "_id, routine_id, name, sort_order",
            r(1, 1, "Day A", 0),
            r(2, 1, "Day B", 1),
            r(3, 42, "Lost", 0), // missing routine: dropped
            r(4, 2, "Day 1", 0),
        ),
        table(
            "RoutineSectionExercise", "_id, routine_section_id, exercise_id, sort_order, populate_sets_type",
            r(1, 1, 1, 0, 1), // has predefined sets: stays 1
            r(2, 1, 2, 1, 1), // no predefined sets: → 0
            r(3, 1, 1, 2, 0), // second Bench Press in Day A: dropped
            r(4, 77, 1, 0, 0), // missing section: dropped
            r(5, 2, 88, 0, 0), // missing exercise: dropped
            r(6, 2, 3, 0, 7), // populate → 0
            r(7, 3, 1, 0, 0), // section dropped: dropped
        ),
        table(
            "RoutineSectionExerciseSet",
            "_id, routine_section_exercise_id, metric_weight, reps, sort_order, distance, duration_seconds, unit",
            r(1, 1, 100.0, 5, 0, 0, 0, 0), // unit → 2
            r(2, 1, 100.0, 5, 1, 0, 0, 2),
            r(3, 99, 100.0, 5, 0, 0, 0, 2), // missing routine exercise: dropped
            r(4, 1, -5.0, 5, 2, 0, 0, 2), // negative weight: dropped
            r(5, 1, 100.0, -1, 3, 0, 0, 2), // negative reps: dropped
            r(6, 1, 100.0, 5, 4, -1.0, 0, 2), // negative distance: dropped
            r(7, 1, 100.0, 5, 5, 0, -1, 2), // negative duration: dropped
        ),
        table(
            "training_log",
            "_id, exercise_id, date, metric_weight, reps, unit, routine_section_exercise_set_id, timer_auto_start, " +
                "is_personal_record, is_personal_record_first, is_complete, is_pending_update, distance, " +
                "duration_seconds",
            r(1, 1, "2026-01-05", 100.0, 5, 0, 1, 0, 1, 1, 1, 0, 0, 0), // unit 0 → 2
            r(2, 1, "2026-01-05", 100.0, 5, 2, 0, 0, 0, 0, 1, 0, 0, 0), // routine set 0 → NULL
            r(3, 1, "2026-01-05", 102.5, 3, 2, 2, 0, 0, 0, 1, 0, 0, 0),
            r(4, 1, "2026-01-12", 105.0, 5, 2, 0, 0, 0, 0, 0, 0, 0, 0),
            r(5, 2, "2026-01-05", 180, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            r(6, 3, "2026-01-07", 140.0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            r(7, 4, "2026-01-08", 0, 0, 3, 0, 0, 0, 0, 0, 0, 5.0, 1500),
            r(8, 5, "2026-01-08", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 90),
            r(9, 99, "2026-01-05", 50.0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0), // missing exercise: dropped
            r(10, 1, "05/01/2026", 50.0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0), // malformed date: dropped
            r(11, 1, "2026-01-05", -10.0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0), // negative weight: dropped
            r(12, 1, "2026-01-05", 50.0, -1, 0, 0, 0, 0, 0, 0, 0, 0, 0), // negative reps: dropped
            r(13, 4, "2026-01-08", 0, 0, 2, 0, 0, 0, 0, 0, 0, -1.0, 600), // negative distance: dropped
            r(14, 4, "2026-01-08", 0, 0, 2, 0, 0, 0, 0, 0, 0, 1.0, -1), // negative duration: dropped
            r(15, 1, "2026-01-12", 60.0, 10, 2, 0, 2, 0, 0, 0, 0, 0, 0), // timer flag 2 → 1
            r(16, 1, "2026-01-12", 60.0, 10, 2, 0, 0, 3, 0, 0, 0, 0, 0), // record flag 3 → 1
            r(17, 1, "2026-01-12", 60.0, 8, 2, 0, 0, 0, 0, 5, 0, 0, 0), // complete flag 5 → 1
            r(18, 1, "2026-01-12", 60.0, 8, 2, 0, 0, 0, 0, 0, 9, 0, 0), // pending flag 9 → 1
            r(19, 9, "2026-01-12", 20.0, 12, 0, 0, 0, 0, 0, 0, 0, 0, 0), // exercise dropped: dropped
        ),
        table(
            "Comment", "_id, date, owner_type_id, owner_id, comment",
            r(1, "2026-01-05", 1, 3, "Felt strong"),
            r(2, "2026-01-12", 1, 4, "First try"), // a newer comment on the same set wins: dropped
            r(3, "2026-01-12", 1, 4, "Moved up"),
            r(4, "2026-01-05", 2, 5, "Not a set comment"), // owner type 2: dropped
            r(5, "2026-01-05", 1, 999, "Lost comment"), // missing set: dropped
            r(6, "2026-01-05", 1, 5, "   "), // blank: dropped
            r(7, "2026-01-07", 1, 6, "Knees fine"),
        ),
        table(
            "WorkoutComment", "_id, date, comment",
            r(1, "2026-01-05", "Good session"),
            r(2, "2026-01-05", "Gym was busy"), // same date: joined onto 1
            r(3, "2026-1-7", "Malformed date"), // dropped
            r(4, "2026-01-08", "  "), // blank: dropped
            r(5, "2026-01-12", "Deload next week"),
        ),
        table(
            "WorkoutTime", "_id, workout_date, start_date_time, end_date_time",
            r(1, "2026-01-05", "2026-01-05 18:00:00", "2026-01-05 19:10:00"), // older on the same date: dropped
            r(2, "2026-01-05", "2026-01-05 18:05:00", "2026-01-05 19:15:00"),
            r(3, "20260107", "2026-01-07 07:00:00", "2026-01-07 08:00:00"), // malformed date: dropped
            r(4, "2026-01-08", "2026-01-08 07:00:00", ""), // empty end → NULL
        ),
        table(
            "Goal",
            "_id, type_id, exercise_id, metric_weight, reps, unit, title, target_date, sort_order, distance, " +
                "duration_seconds, start_date",
            r(1, 0, 1, 120.0, 0, 0, "Bench 120", "2026-06-01", 0, 0, 0, "2026-01-01"), // unit 0 → 2
            r(2, 1, 8, 0, 20, 2, null, "2025-12-01", 1, 0, 0, "2026-01-01"), // target before start → NULL
            r(3, 20, 1, 100.0, 0, 2, null, null, 2, 0, 0, null), // unknown type: dropped
            r(4, 0, 99, 100.0, 0, 2, null, null, 3, 0, 0, null), // missing exercise: dropped
            r(5, 1, 8, -1.0, 10, 2, null, null, 4, 0, 0, null), // negative weight: dropped
            r(6, 0, 1, 100.0, -1, 2, null, null, 5, 0, 0, null), // negative reps: dropped
            r(7, 5, 5, 0, 0, 2, null, null, 6, -1.0, 600, null), // negative distance: dropped
            r(8, 4, 4, 0, 0, 3, null, null, 7, 10.0, -1, null), // negative duration: dropped
            r(9, 0, 1, 0, 0, 2, null, null, 8, 0, 0, null), // max weight of 0: dropped
            r(10, 4, 4, 0, 0, 3, null, null, 9, 10.0, 0, "2026-01-01"),
        ),
        table(
            "MeasurementUnit", "_id, type, long_name, short_name",
            r(1, 0, "", ""),
            r(2, 1, "Kilograms", "kgs"),
            r(3, 1, "Pounds", "lbs"),
            r(4, 2, "Centimetres", "cm"),
            r(5, 2, "Inches", "in"),
            r(6, 3, "Percent", "%"),
            r(7, 9, "Scoops", "sc"), // type → 4
        ),
        table(
            "Measurement", "_id, name, unit_id, goal_type, goal_value, custom, enabled, sort_order",
            r(1, "Bodyweight", 3, 2, 170.0, 0, 1, 0), // built-in, in lbs
            r(2, "Body Fat", 6, 0, 0, 0, 1, 1),
            r(3, "Waist", 5, 0, 0, 0, 0, 2),
            r(4, "Biceps Peak", 5, 0, 0, 0, 1, 3), // custom 0 but not a built-in name: → custom
            r(5, "Protein", 7, 3, 150.0, 1, 1, 4),
            r(6, "  Neck ", 5, 0, 0, 0, 0, 5), // trimmed, then built-in
            r(7, "Hydration", 50, 0, 0, 1, 1, 6), // missing unit: dropped
            r(8, "Mood", 1, 7, 0, 1, 1, 7), // goal type → 0
            r(9, "Steps", 1, 0, 0, 3, 1, 8), // custom 3 → 1
            r(10, "Sleep", 1, 0, 0, 1, 4, 9), // enabled 4 → 1
            r(11, "Bodyweight", 2, 0, 0, 0, 1, 10), // taken: "Bodyweight (2)", custom
        ),
        table(
            "MeasurementRecord", "_id, measurement_id, date, time, value, comment",
            r(1, 1, "2026-01-05", "07:30:00", 180.4, "Morning"),
            r(2, 1, "2026-01-12", "07:30:00", 179.0, null),
            r(3, 2, "2026-01-05", "07:30:00", 18.5, null),
            r(4, 99, "2026-01-05", "07:30:00", 10.0, null), // missing measurement: dropped
            r(5, 1, "2026/01/06", "07:30:00", 180.0, null), // malformed date: dropped
            r(6, 1, "2026-01-07", "07:30:00", 0.0, null), // value 0: dropped
            r(7, 7, "2026-01-07", "07:30:00", 2.0, null), // measurement dropped: dropped
        ),
        table(
            "BodyWeight", "_id, date, body_weight_metric, body_fat, comments",
            r(1, "2026-01-05", 81.0, 17.0, "Already recorded"), // both dates taken: dropped
            r(2, "2026-01-19", 80.0, 0.0, "Legacy entry"), // Bodyweight only
            r(3, "2026-01-26", 79.5, 16.5, null), // Bodyweight and Body Fat
        ),
        table(
            "WorkoutGroup", "_id, name, date, colour, routine_section_id, auto_jump_enabled, " +
                "rest_timer_auto_start_enabled",
            r(1, "Superset A", "2026-01-05", RED, null, 1, 0),
        ),
        table(
            "WorkoutGroupExercise", "_id, exercise_id, date, routine_section_id, workout_group_id",
            r(1, 1, "2026-01-05", 0, 1),
            r(2, 2, "2026-01-05", 0, 1),
        ),
        table(
            "ExerciseGraphFavourite", "_id, group_id, exercise_id, graph_type_id, time_period, sort_order, is_default",
            r(1, 0, 1, 0, 2, 0, 1),
            r(2, 0, 99, 0, 0, 1, 0), // missing exercise: dropped
            r(3, 0, 1, 30, 0, 2, 0), // unknown graph: dropped
            r(4, 0, 1, 1, 9, 3, 0), // period 9 → 0
            r(5, 0, 1, 2, 5, 4, 0), // period 5 (IronIndex's custom range) → 0
            r(6, 0, 1, 3, 1, 5, 2), // default 2 → 1
        ),
        table(
            "RepMaxGridFavourite", "_id, exercise_ids, rep_counts, is_default, sort_order",
            r(1, "1,99,3", "1,3,5", 0, 0), // → "1,3"
            r(2, "99,98", "", 0, 1), // no exercise left: dropped
            r(3, "1", "", 0, 2), // all reps
            r(4, "1,2", "1,2,3", 3, 3), // default 3 → 1
        ),
        table(
            "Plate", "_id, weight, unit, count, enabled, colour, width_ratio, height_ratio",
            r(1, 20.0, 0, 6, 1, BLUE, 1.0, 1.0), // older plate of the same weight and unit: dropped
            r(2, 20.0, 0, 4, 1, BLUE, 1.0, 1.0),
            r(3, 150.0, 0, 2, 1, 0, 1.0, 1.0), // too heavy: dropped
            r(4, 10.0, 3, 2, 1, 0, 1.0, 1.0), // unknown unit: dropped
            r(5, 10.0, 0, 3, 1, 0, 1.0, 1.0), // odd count: dropped
            r(6, 5.0, 0, 2, 2, 0, 0.5, 0.5), // enabled 2 → 1
            r(7, 2.5, 0, 2, 1, 0, 3.0, 0.5), // too wide: dropped
            r(8, 1.25, 0, 2, 1, 0, 0.5, 1.5), // too tall: dropped
            r(9, 45.0, 1, 4, 1, RED, 1.5, 1.0),
        ),
        table(
            "Barbell", "_id, weight, unit, exercise_id",
            r(1, 20.0, 0, 0),
            r(2, 45.0, 1, 0),
            r(3, 15.0, 0, 1), // older bar for Bench Press in kg: dropped
            r(4, 17.5, 0, 1),
            r(5, 2000.0, 0, 0), // too heavy: dropped
            r(6, 20.0, 2, 0), // unknown unit: dropped
            r(7, 20.0, 0, -1), // negative exercise id: dropped
            r(8, 20.0, 0, 99), // missing exercise: dropped
        ),
        table(
            "settings",
            "_id, " + columns.getValue("settings").drop(1).joinToString(),
            listOf<Any?>(1L) + columns.getValue("settings").drop(1).map { column ->
                if (column in settings) settings[column] else SETTINGS[column]
            },
        ),
    )
}
