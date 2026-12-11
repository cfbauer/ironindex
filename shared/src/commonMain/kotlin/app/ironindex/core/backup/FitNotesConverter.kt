package app.ironindex.core.backup

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.ironindex.core.db.Seed
import app.ironindex.core.domain.units.Units
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.GoalType
import app.ironindex.core.model.GraphType
import app.ironindex.core.model.MeasurementGoalType
import app.ironindex.core.model.MeasurementUnitType
import app.ironindex.core.model.PlateUnit
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.model.SetField
import app.ironindex.core.model.TimePeriod
import app.ironindex.core.model.WeightUnitChoice

/**
 * Kinds of FitNotes rows a conversion leaves out, as the *Add workouts* summary counts them (Detail §13.2, §13.5).
 */
enum class DroppedKind {
    EXERCISES,
    SETS,
    COMMENTS_ON_DELETED_SETS,
    COMMENTS,
    WORKOUT_COMMENTS,
    WORKOUT_TIMES,
    ROUTINE_SECTIONS,
    ROUTINE_EXERCISES,
    ROUTINE_SETS,
    GOALS,
    MEASUREMENTS,
    MEASUREMENT_RECORDS,
    PLATES,
    BARS,
    GRAPH_FAVOURITES,
    REP_MAX_GRID_FAVOURITES,
    WORKOUT_GROUPS,
}

/** What a conversion produced besides the rows: the mapped settings and the non-zero counts of rows left out. */
data class FitNotesConversion(val settings: Map<String, Any?>, val dropped: Map<DroppedKind, Int>)

/**
 * Converts a FitNotes backup into an IronIndex database (Detail §13.5, contracts/fitnotes-import.md "Conversion").
 *
 * The target is a new database with the current schema and no seed rows (`DatabaseFiles.create` with the unseeded
 * schema), on one connection. The FitNotes file is attached and each table copied with `INSERT … SELECT`, keeping
 * `_id`, in `_id` order, with foreign keys on, in one transaction. **One row never fails the conversion:** every row
 * that would break a `CHECK`, `UNIQUE` or foreign key of the schema is fixed by a rule below or left out and counted.
 * A column missing from the file takes the IronIndex default.
 */
internal object FitNotesConverter {
    private const val SOURCE = "fitnotes"
    private const val NAMES = "temp.fitnotes_name"
    private const val DATE_PATTERN = "'[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'"
    private const val COMMENT_SEPARATOR = "\n\n"
    private const val MIDNIGHT = "00:00:00"

    /** The seeded Pounds unit (seed-data.md): a Bodyweight measurement in it takes legacy body weights in lbs. */
    private const val LBS_UNIT_ID = 3L

    // Enumerations by their stored ids (Detail §3.3). A value outside one resets to the column default.
    private val EXERCISE_TYPES = idRange(ExerciseType.entries.map { it.id })
    private val WEIGHT_UNIT_CHOICES = idRange(WeightUnitChoice.entries.map { it.id })
    private val GRAPH_TYPES = idRange(GraphType.entries.map { it.id })
    private val DISTANCE_UNITS = idRange(DistanceUnit.entries.map { it.id })
    private val POPULATE_TYPES = idRange(PopulateSetsType.entries.map { it.id })
    private val GOAL_TYPES = idRange(GoalType.entries.map { it.id })
    private val UNIT_TYPES = idRange(MeasurementUnitType.entries.map { it.id })
    private val MEASUREMENT_GOAL_TYPES = idRange(MeasurementGoalType.entries.map { it.id })
    private val PLATE_UNITS = idRange(PlateUnit.entries.map { it.id })

    /** FitNotes' periods: IronIndex's custom period needs dates FitNotes doesn't have. */
    private val GRAPH_PERIODS = idRange(TimePeriod.entries.filter { it != TimePeriod.CUSTOM }.map { it.id })

    private val DEFAULT_DISTANCE_UNIT = DistanceUnit.DEFAULT.id.toString()
    private val CUSTOM_UNIT_TYPE = MeasurementUnitType.CUSTOM.id.toString()
    private val REST_SECONDS = 1..3600

    // Plate and bar rules (Detail §11, data-model.md Plate / Barbell).
    private const val PLATE_WEIGHT = "BETWEEN 0.1 AND 100"
    private const val PLATE_WIDTH = "BETWEEN 0.1 AND 2"
    private const val PLATE_HEIGHT = "BETWEEN 0.1 AND 1"
    private const val BAR_WEIGHT = "BETWEEN 0 AND 1000"

    private fun idRange(ids: List<Int>): IntRange = ids.min()..ids.max()

    /** Converts the FitNotes file at [sourcePath] into the empty database [target] has open. */
    fun convert(target: SqlDriver, sourcePath: String): FitNotesConversion {
        target.execute(null, "PRAGMA foreign_keys = ON", 0)
        target.execute(null, "ATTACH DATABASE ? AS $SOURCE", 1) { bindString(0, sourcePath) }
        try {
            val source = Source.read(target)
            val conversion = object : TransacterImpl(target) {}.transactionWithResult {
                Conversion(target, source).run()
            }
            val broken = target.rows("PRAGMA main.foreign_key_check") { it.getString(0) }
            check(broken.isEmpty()) { "The converted copy has rows whose parent is missing in $broken" }
            return conversion
        } finally {
            target.execute(null, "DETACH DATABASE $SOURCE", 0)
        }
    }

    /** The FitNotes file's tables and columns, lower-cased (SQLite names compare without regard to case). */
    private class Source(private val columns: Map<String, Set<String>>) {
        fun has(table: String): Boolean = table.lowercase() in columns

        fun has(table: String, column: String): Boolean = column.lowercase() in columns[table.lowercase()].orEmpty()

        /** [column] of [table] as `alias.column`, or [default] (SQL) when the file has no such column. */
        fun column(table: String, alias: String, column: String, default: String): String =
            if (has(table, column)) "$alias.\"$column\"" else default

        companion object {
            fun read(driver: SqlDriver): Source {
                val tables = driver.strings("SELECT name FROM $SOURCE.sqlite_master WHERE type = 'table'")
                return Source(
                    tables.associate { table ->
                        table.lowercase() to driver.strings("PRAGMA $SOURCE.table_info(\"$table\")", column = 1)
                            .map { it.lowercase() }.toSet()
                    },
                )
            }
        }
    }

    /** A legacy `BodyWeight` row. */
    private class BodyWeightRow(
        val date: String?,
        val kilograms: Double?,
        val bodyFat: Double?,
        val comment: String?,
    )

    /** A `RepMaxGridFavourite` row as read, before its exercise ids are filtered. */
    private class RepMaxRow(
        val id: Long,
        val exerciseIds: String?,
        val repCounts: String,
        val isDefault: Long,
        val sortOrder: Long,
    )

    @Suppress("TooManyFunctions", "LargeClass") // One step per table, in dependency order, and their shared rules.
    private class Conversion(private val driver: SqlDriver, private val source: Source) {
        private val dropped = mutableMapOf<DroppedKind, Int>()

        fun run(): FitNotesConversion {
            driver.execute(
                null,
                "CREATE TEMP TABLE $NAMES (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, builtin_key TEXT)",
                0,
            )
            categories()
            exercises()
            routines()
            routineSections()
            routineExercises()
            routineSets()
            sets()
            comments()
            workoutComments()
            workoutTimes()
            goals()
            measurementUnits()
            measurements()
            measurementRecords()
            bodyWeight()
            plates()
            bars()
            graphFavourites()
            repMaxGridFavourites()
            count(DroppedKind.WORKOUT_GROUPS, sourceCount("WorkoutGroup"))
            val settings = settings()
            driver.execute(null, "DROP TABLE $NAMES", 0)
            return FitNotesConversion(settings, dropped.filterValues { it > 0 })
        }

        // --- Rules shared by every table -------------------------------------------------------------------------

        private fun col(table: String, column: String, default: String = "NULL", alias: String = "s"): String =
            source.column(table, alias, column, default)

        /** An integer in [range], else [default]. */
        private fun enum(value: String, range: IntRange, default: String): String =
            "CASE WHEN typeof($value) = 'integer' AND $value BETWEEN ${range.first} AND ${range.last} " +
                "THEN $value ELSE $default END"

        private fun isEnum(value: String, range: IntRange): String =
            "(typeof($value) = 'integer' AND $value BETWEEN ${range.first} AND ${range.last})"

        /** Any integer, else [default] (colours and sort orders). */
        private fun anyInteger(value: String, default: String = "0"): String =
            "CASE WHEN typeof($value) = 'integer' THEN $value ELSE $default END"

        /** Flags: 0 or NULL → 0, any other value → 1. */
        private fun flag(value: String): String = "CASE WHEN $value IS NULL OR $value = 0 THEN 0 ELSE 1 END"

        private fun isNumber(value: String): String = "typeof($value) IN ('integer', 'real')"

        /** A number ≥ 0: weights, reps, distances and durations below 0 drop the row. */
        private fun notNegative(value: String): String = "(${isNumber(value)} AND $value >= 0)"

        private fun isDate(value: String): String = "(typeof($value) = 'text' AND $value GLOB $DATE_PATTERN)"

        private fun notBlank(value: String): String = "(typeof($value) = 'text' AND trim($value) <> '')"

        /** Empty text becomes NULL. */
        private fun blankToNull(value: String): String = "CASE WHEN trim($value) = '' THEN NULL ELSE $value END"

        /**
         * `GROUP BY` terms. Wrapped, because a missing column's default such as `0` would otherwise be read as a
         * column position.
         */
        private fun groupBy(vararg terms: String): String = terms.joinToString { "COALESCE($it, NULL)" }

        private fun idsOf(table: String): String = "(SELECT _id FROM main.\"$table\")"

        private fun sourceCount(table: String): Int =
            if (source.has(table)) driver.long("SELECT count(*) FROM $SOURCE.\"$table\"").toInt() else 0

        private fun targetCount(table: String): Int = driver.long("SELECT count(*) FROM main.\"$table\"").toInt()

        private fun count(kind: DroppedKind, rows: Int) {
            if (rows > 0) dropped[kind] = (dropped[kind] ?: 0) + rows
        }

        /** Rows of [table] the copy didn't keep (the target table started empty). */
        private fun countDropped(kind: DroppedKind, table: String) {
            count(kind, sourceCount(table) - targetCount(table))
        }

        private fun copy(table: String, columns: String, select: String) {
            driver.execute(null, "INSERT INTO main.\"$table\" ($columns) $select", 0)
        }

        /**
         * Names are trimmed; an empty or already-taken name gets the first free "Name (2)", in `_id` order. The
         * names go into a temporary table the copy joins. [candidates] selects `_id`, the name and 0 for a row FitNotes
         * marks as built-in; [builtinKey] gives the key such a row keeps when its name is unchanged.
         */
        private fun stageNames(
            candidates: String,
            emptyName: String,
            builtinKey: (name: String, markedBuiltIn: Boolean) -> String? = { _, _ -> null },
        ) {
            driver.execute(null, "DELETE FROM $NAMES", 0)
            val taken = mutableSetOf<String>()
            driver.rows(candidates) { cursor ->
                Triple(cursor.getLong(0)!!, cursor.getString(1), cursor.getLong(2) == 0L)
            }.forEach { (id, raw, markedBuiltIn) ->
                val trimmed = raw.orEmpty().trim()
                val name = when {
                    trimmed.isEmpty() -> firstFree(emptyName, taken)
                    trimmed in taken -> firstFree(trimmed, taken)
                    else -> trimmed
                }
                taken += name
                val key = if (name == trimmed) builtinKey(name, markedBuiltIn) else null
                driver.insert(NAMES, mapOf("_id" to id, "name" to name, "builtin_key" to key))
            }
        }

        private fun firstFree(base: String, taken: Set<String>): String =
            generateSequence(2) { it + 1 }.map { "$base ($it)" }.first { it !in taken }

        // --- Tables, parents first -------------------------------------------------------------------------------

        private fun categories() {
            val t = "Category"
            stageNames("SELECT s._id, ${col(t, "name", "''")}, 1 FROM $SOURCE.$t s ORDER BY s._id", "Category")
            copy(
                t, "_id, name, builtin_key, colour, sort_order",
                "SELECT s._id, n.name, NULL, ${anyInteger(col(t, "colour"))}, ${anyInteger(col(t, "sort_order"))} " +
                    "FROM $SOURCE.$t s JOIN $NAMES n ON n._id = s._id ORDER BY s._id",
            )
        }

        private fun exercises() {
            val t = "exercise"
            stageNames(
                "SELECT s._id, s.name, 1 FROM $SOURCE.$t s WHERE s.category_id IN ${idsOf("Category")} ORDER BY s._id",
                "Exercise",
            )
            val increment = col(t, "weight_increment")
            copy(
                t,
                "_id, name, builtin_key, category_id, exercise_type_id, notes, weight_increment, default_graph_id, " +
                    "default_rest_time, weight_unit_id, is_favourite",
                "SELECT s._id, n.name, NULL, s.category_id, ${enum("s.exercise_type_id", EXERCISE_TYPES, "0")}, " +
                    "${col(t, "notes")}, " +
                    "CASE WHEN ${isNumber(increment)} AND $increment > 0 THEN CAST($increment AS REAL) END, " +
                    "${enum(col(t, "default_graph_id"), GRAPH_TYPES, "NULL")}, " +
                    "${enum(col(t, "default_rest_time"), REST_SECONDS, "NULL")}, " +
                    "${enum(col(t, "weight_unit_id", "0"), WEIGHT_UNIT_CHOICES, "0")}, " +
                    "${flag(col(t, "is_favourite", "0"))} " +
                    "FROM $SOURCE.$t s JOIN $NAMES n ON n._id = s._id ORDER BY s._id",
            )
            countDropped(DroppedKind.EXERCISES, t)
        }

        private fun routines() {
            val t = "Routine"
            if (!source.has(t)) return
            stageNames("SELECT s._id, ${col(t, "name", "''")}, 1 FROM $SOURCE.$t s ORDER BY s._id", "Routine")
            copy(
                t, "_id, name, notes",
                "SELECT s._id, n.name, ${col(t, "notes")} FROM $SOURCE.$t s JOIN $NAMES n ON n._id = s._id " +
                    "ORDER BY s._id",
            )
        }

        private fun routineSections() {
            val t = "RoutineSection"
            if (!source.has(t)) return
            val routine = col(t, "routine_id")
            copy(
                t, "_id, routine_id, name, sort_order",
                "SELECT s._id, $routine, COALESCE(${col(t, "name")}, ''), ${anyInteger(col(t, "sort_order"))} " +
                    "FROM $SOURCE.$t s WHERE $routine IN ${idsOf("Routine")} ORDER BY s._id",
            )
            countDropped(DroppedKind.ROUTINE_SECTIONS, t)
        }

        /** One entry per exercise and routine day: the first. */
        private fun routineExercises() {
            val t = "RoutineSectionExercise"
            if (!source.has(t)) return
            val section = col(t, "routine_section_id", alias = "g")
            val exercise = col(t, "exercise_id", alias = "g")
            copy(
                t, "_id, routine_section_id, exercise_id, sort_order, populate_sets_type",
                "SELECT s._id, ${col(t, "routine_section_id")}, ${col(t, "exercise_id")}, " +
                    "${anyInteger(col(t, "sort_order"))}, " +
                    "${enum(col(t, "populate_sets_type", "0"), POPULATE_TYPES, "0")} " +
                    "FROM $SOURCE.$t s WHERE s._id IN (" +
                    "SELECT min(g._id) FROM $SOURCE.$t g WHERE $section IN ${idsOf("RoutineSection")} " +
                    "AND $exercise IN ${idsOf("exercise")} GROUP BY ${groupBy(section, exercise)}) ORDER BY s._id",
            )
            countDropped(DroppedKind.ROUTINE_EXERCISES, t)
        }

        private fun routineSets() {
            val t = "RoutineSectionExerciseSet"
            if (source.has(t)) {
                val parent = col(t, "routine_section_exercise_id")
                val weight = col(t, "metric_weight", "0")
                val reps = col(t, "reps", "0")
                val distance = col(t, "distance", "0")
                val duration = col(t, "duration_seconds", "0")
                copy(
                    t,
                    "_id, routine_section_exercise_id, metric_weight, reps, sort_order, distance, duration_seconds, " +
                        "unit",
                    "SELECT s._id, $parent, CAST($weight AS REAL), CAST($reps AS INTEGER), " +
                        "${anyInteger(col(t, "sort_order"))}, CAST($distance AS REAL), CAST($duration AS INTEGER), " +
                        "${enum(col(t, "unit", DEFAULT_DISTANCE_UNIT), DISTANCE_UNITS, DEFAULT_DISTANCE_UNIT)} " +
                        "FROM $SOURCE.$t s WHERE $parent IN ${idsOf("RoutineSectionExercise")} " +
                        "AND ${notNegative(weight)} AND ${notNegative(reps)} AND ${notNegative(distance)} " +
                        "AND ${notNegative(duration)} ORDER BY s._id",
                )
                countDropped(DroppedKind.ROUTINE_SETS, t)
            }
            // Predefined sets with none to use: the routine exercise logs nothing (Detail §13.5).
            driver.execute(
                null,
                "UPDATE main.RoutineSectionExercise SET populate_sets_type = ${PopulateSetsType.NONE.id} " +
                    "WHERE populate_sets_type = ${PopulateSetsType.PREDEFINED_SETS.id} " +
                    "AND _id NOT IN (SELECT routine_section_exercise_id FROM main.RoutineSectionExerciseSet)",
                0,
            )
        }

        private fun sets() {
            val t = "training_log"
            val weight = col(t, "metric_weight")
            val reps = col(t, "reps")
            val distance = col(t, "distance", "0")
            val duration = col(t, "duration_seconds", "0")
            val routineSet = col(t, "routine_section_exercise_set_id")
            copy(
                t,
                "_id, exercise_id, date, metric_weight, reps, unit, distance, duration_seconds, " +
                    "routine_section_exercise_set_id, timer_auto_start, is_personal_record, is_complete, " +
                    "is_pending_update",
                "SELECT s._id, s.exercise_id, s.date, CAST($weight AS REAL), CAST($reps AS INTEGER), " +
                    "${enum(col(t, "unit", DEFAULT_DISTANCE_UNIT), DISTANCE_UNITS, DEFAULT_DISTANCE_UNIT)}, " +
                    "CAST($distance AS REAL), CAST($duration AS INTEGER), " +
                    "CASE WHEN $routineSet IN ${idsOf("RoutineSectionExerciseSet")} THEN $routineSet END, " +
                    "${flag(col(t, "timer_auto_start", "0"))}, ${flag(col(t, "is_personal_record", "0"))}, " +
                    "${flag(col(t, "is_complete", "0"))}, ${flag(col(t, "is_pending_update", "0"))} " +
                    "FROM $SOURCE.$t s WHERE s.exercise_id IN ${idsOf("exercise")} AND ${isDate("s.date")} " +
                    "AND ${notNegative(weight)} AND ${notNegative(reps)} AND ${notNegative(distance)} " +
                    "AND ${notNegative(duration)} ORDER BY s._id",
            )
            countDropped(DroppedKind.SETS, t)
        }

        /** Set comments on a kept set; a set with several keeps the newest (highest `_id`). */
        private fun comments() {
            val t = "Comment"
            if (!source.has(t)) return
            val owner = col(t, "owner_id", alias = "c")
            val ownerType = col(t, "owner_type_id", "1", alias = "c")
            val text = col(t, "comment", alias = "c")
            copy(
                t, "_id, date, owner_type_id, owner_id, comment",
                "SELECT s._id, COALESCE(${col(t, "date")}, l.date), 1, l._id, ${col(t, "comment")} " +
                    "FROM $SOURCE.$t s JOIN main.training_log l ON l._id = ${col(t, "owner_id")} WHERE s._id IN (" +
                    "SELECT max(c._id) FROM $SOURCE.$t c WHERE $ownerType = 1 AND ${notBlank(text)} " +
                    "AND $owner IN ${idsOf("training_log")} GROUP BY ${groupBy(owner)}) ORDER BY s._id",
            )
            val onDeletedSets = driver.long(
                "SELECT count(*) FROM $SOURCE.$t c WHERE $ownerType = 1 AND ($owner IS NULL OR " +
                    "$owner NOT IN ${idsOf("training_log")})",
            ).toInt()
            count(DroppedKind.COMMENTS_ON_DELETED_SETS, onDeletedSets)
            count(DroppedKind.COMMENTS, sourceCount(t) - targetCount(t) - onDeletedSets)
        }

        /** One workout comment per date: several on one date are joined in `_id` order, separated by a blank line. */
        private fun workoutComments() {
            val t = "WorkoutComment"
            if (!source.has(t)) return
            val date = col(t, "date")
            val text = col(t, "comment")
            val kept = driver.rows(
                "SELECT s._id, $date, $text FROM $SOURCE.$t s WHERE ${isDate(date)} AND ${notBlank(text)} " +
                    "ORDER BY s._id",
            ) { Triple(it.getLong(0)!!, it.getString(1)!!, it.getString(2)!!) }
            kept.groupBy { it.second }.forEach { (day, comments) ->
                driver.insert(
                    "main.WorkoutComment",
                    mapOf(
                        "_id" to comments.first().first,
                        "date" to day,
                        "comment" to comments.joinToString(COMMENT_SEPARATOR) { it.third },
                    ),
                )
            }
            count(DroppedKind.WORKOUT_COMMENTS, sourceCount(t) - kept.size)
        }

        /** One workout time per date, the newest; an empty start or end becomes NULL. */
        private fun workoutTimes() {
            val t = "WorkoutTime"
            if (!source.has(t)) return
            val date = col(t, "workout_date", alias = "w")
            copy(
                t, "_id, workout_date, start_date_time, end_date_time",
                "SELECT s._id, ${col(t, "workout_date")}, ${blankToNull(col(t, "start_date_time"))}, " +
                    "${blankToNull(col(t, "end_date_time"))} FROM $SOURCE.$t s WHERE s._id IN (" +
                    "SELECT max(w._id) FROM $SOURCE.$t w WHERE ${isDate(date)} GROUP BY ${groupBy(date)}) " +
                    "ORDER BY s._id",
            )
            countDropped(DroppedKind.WORKOUT_TIMES, t)
        }

        private fun goals() {
            val t = "Goal"
            if (!source.has(t)) return
            val type = col(t, "type_id")
            val exercise = col(t, "exercise_id")
            val values = mapOf(
                SetField.WEIGHT to col(t, "metric_weight", "0"),
                SetField.REPS to col(t, "reps", "0"),
                SetField.DISTANCE to col(t, "distance", "0"),
                SetField.TIME to col(t, "duration_seconds", "0"),
            )
            val start = blankToNull(col(t, "start_date"))
            val target = blankToNull(col(t, "target_date"))
            // Every field the goal type shows must be above 0 (data-model.md Goal validation).
            val shownFieldsSet = GoalType.entries.joinToString(" ", "CASE $type ", " ELSE 0 END") { goal ->
                "WHEN ${goal.id} THEN (${goal.requires.joinToString(" AND ") { "${values.getValue(it)} > 0" }})"
            }
            copy(
                t,
                "_id, type_id, exercise_id, metric_weight, reps, unit, target_date, sort_order, distance, " +
                    "duration_seconds, start_date",
                "SELECT s._id, $type, $exercise, CAST(${values[SetField.WEIGHT]} AS REAL), " +
                    "CAST(${values[SetField.REPS]} AS INTEGER), " +
                    "${enum(col(t, "unit", DEFAULT_DISTANCE_UNIT), DISTANCE_UNITS, DEFAULT_DISTANCE_UNIT)}, " +
                    "CASE WHEN $start IS NOT NULL AND $target IS NOT NULL AND $target < $start THEN NULL " +
                    "ELSE $target END, ${anyInteger(col(t, "sort_order"))}, " +
                    "CAST(${values[SetField.DISTANCE]} AS REAL), CAST(${values[SetField.TIME]} AS INTEGER), $start " +
                    "FROM $SOURCE.$t s WHERE ${isEnum(type, GOAL_TYPES)} AND $exercise IN ${idsOf("exercise")} " +
                    "AND ${values.values.joinToString(" AND ") { notNegative(it) }} AND $shownFieldsSet ORDER BY s._id",
            )
            countDropped(DroppedKind.GOALS, t)
        }

        private fun measurementUnits() {
            val t = "MeasurementUnit"
            if (!source.has(t)) return
            copy(
                t, "_id, type, long_name, short_name",
                "SELECT s._id, ${enum(col(t, "type", CUSTOM_UNIT_TYPE), UNIT_TYPES, CUSTOM_UNIT_TYPE)}, " +
                    "COALESCE(${col(t, "long_name")}, ''), COALESCE(${col(t, "short_name")}, '') " +
                    "FROM $SOURCE.$t s ORDER BY s._id",
            )
        }

        /** A `custom` 0 measurement named as a built-in becomes that built-in; every other one is custom. */
        private fun measurements() {
            val t = "Measurement"
            if (!source.has(t)) return
            val unit = col(t, "unit_id")
            val builtIns = Seed.measurementNames.toSet()
            stageNames(
                "SELECT s._id, ${col(t, "name", "''")}, ${col(t, "custom", "1")} FROM $SOURCE.$t s " +
                    "WHERE $unit IN ${idsOf("MeasurementUnit")} ORDER BY s._id",
                "Measurement",
            ) { name, markedBuiltIn -> if (markedBuiltIn && name in builtIns) Seed.builtinKey(name) else null }
            val goalValue = col(t, "goal_value", "0")
            copy(
                t, "_id, name, builtin_key, unit_id, goal_type, goal_value, custom, enabled, sort_order",
                "SELECT s._id, n.name, n.builtin_key, $unit, " +
                    "${enum(col(t, "goal_type", "0"), MEASUREMENT_GOAL_TYPES, "0")}, " +
                    "CASE WHEN ${isNumber(goalValue)} THEN CAST($goalValue AS REAL) ELSE 0 END, " +
                    "n.builtin_key IS NULL, ${flag(col(t, "enabled", "1"))}, ${anyInteger(col(t, "sort_order"))} " +
                    "FROM $SOURCE.$t s JOIN $NAMES n ON n._id = s._id ORDER BY s._id",
            )
            countDropped(DroppedKind.MEASUREMENTS, t)
        }

        private fun measurementRecords() {
            val t = "MeasurementRecord"
            if (!source.has(t)) return
            val measurement = col(t, "measurement_id")
            val date = col(t, "date")
            val value = col(t, "value")
            copy(
                t, "_id, measurement_id, date, time, value, comment",
                "SELECT s._id, $measurement, $date, COALESCE(${col(t, "time")}, '$MIDNIGHT'), " +
                    "CAST($value AS REAL), ${col(t, "comment")} FROM $SOURCE.$t s " +
                    "WHERE $measurement IN ${idsOf("Measurement")} AND ${isDate(date)} " +
                    "AND ${isNumber(value)} AND $value > 0 ORDER BY s._id",
            )
            countDropped(DroppedKind.MEASUREMENT_RECORDS, t)
        }

        /**
         * FitNotes' legacy `BodyWeight` rows become Bodyweight records (kg, converted to the measurement's unit) and
         * Body Fat records (when above 0) at 00:00:00, only on dates with no record for that measurement. A row that
         * adds neither is counted as left out.
         */
        private fun bodyWeight() {
            val t = "BodyWeight"
            if (!source.has(t)) return
            val date = col(t, "date")
            val weight = col(t, "body_weight_metric")
            val fat = col(t, "body_fat")
            val rows = driver.rows(
                "SELECT CASE WHEN ${isDate(date)} THEN $date END, " +
                    "CASE WHEN ${isNumber(weight)} THEN $weight END, CASE WHEN ${isNumber(fat)} THEN $fat END, " +
                    "${col(t, "comments")} FROM $SOURCE.$t s ORDER BY s._id",
            ) { cursor -> Columns(cursor).run { BodyWeightRow(string(), double(), double(), string()) } }
            val records = LegacyRecords(builtIn("bodyweight"), builtIn("body_fat"))
            count(DroppedKind.MEASUREMENT_RECORDS, rows.count { !records.add(it) })
        }

        /** Adds legacy records with ids after every FitNotes record id, so no left-out record's id is reused. */
        private inner class LegacyRecords(private val bodyweight: Long?, private val bodyFat: Long?) {
            private val inLbs = bodyweight != null &&
                driver.long("SELECT unit_id = $LBS_UNIT_ID FROM main.Measurement WHERE _id = $bodyweight") == 1L
            private var nextId = maxOf(
                driver.long("SELECT COALESCE(max(_id), 0) FROM main.MeasurementRecord"),
                if (source.has("MeasurementRecord")) {
                    driver.long("SELECT COALESCE(max(_id), 0) FROM $SOURCE.MeasurementRecord")
                } else {
                    0L
                },
            ) + 1

            /** Adds [row]'s records; false when it adds none. */
            fun add(row: BodyWeightRow): Boolean {
                val date = row.date ?: return false
                val kilograms = row.kilograms?.takeIf { it > 0 }
                val weightAdded = bodyweight != null && kilograms != null &&
                    addIfDateFree(bodyweight, date, if (inLbs) Units.kgToLbs(kilograms) else kilograms, row.comment)
                val fat = row.bodyFat?.takeIf { it > 0 }
                val fatAdded = bodyFat != null && fat != null && addIfDateFree(bodyFat, date, fat, null)
                return weightAdded || fatAdded
            }

            private fun addIfDateFree(measurement: Long, date: String, value: Double, comment: String?): Boolean {
                val taken = driver.long(
                    "SELECT count(*) FROM main.MeasurementRecord " +
                        "WHERE measurement_id = $measurement AND date = '$date'",
                )
                if (taken > 0) return false
                driver.insert(
                    "main.MeasurementRecord",
                    mapOf(
                        "_id" to nextId++,
                        "measurement_id" to measurement,
                        "date" to date,
                        "time" to MIDNIGHT,
                        "value" to Units.roundForStorage(value),
                        "comment" to comment,
                    ),
                )
                return true
            }
        }

        private fun builtIn(key: String): Long? =
            driver.rows("SELECT _id FROM main.Measurement WHERE builtin_key = '$key'") { it.getLong(0)!! }.firstOrNull()

        /** Plates within the plate rules (Detail §11); one per weight and unit, the newest. */
        private fun plates() {
            val t = "Plate"
            if (!source.has(t)) return
            val weight = col(t, "weight", alias = "p")
            val unit = col(t, "unit", alias = "p")
            val count = col(t, "count", alias = "p")
            val width = col(t, "width_ratio", "1", alias = "p")
            val height = col(t, "height_ratio", "1", alias = "p")
            copy(
                t, "_id, weight, unit, count, enabled, colour, width_ratio, height_ratio",
                "SELECT s._id, CAST(${col(t, "weight")} AS REAL), ${col(t, "unit")}, ${col(t, "count")}, " +
                    "${flag(col(t, "enabled", "1"))}, ${anyInteger(col(t, "colour"))}, " +
                    "CAST(${col(t, "width_ratio", "1")} AS REAL), CAST(${col(t, "height_ratio", "1")} AS REAL) " +
                    "FROM $SOURCE.$t s WHERE s._id IN (SELECT max(p._id) FROM $SOURCE.$t p " +
                    "WHERE ${isNumber(weight)} AND $weight $PLATE_WEIGHT AND ${isEnum(unit, PLATE_UNITS)} " +
                    "AND typeof($count) = 'integer' AND $count > 0 AND $count % 2 = 0 " +
                    "AND ${isNumber(width)} AND $width $PLATE_WIDTH " +
                    "AND ${isNumber(height)} AND $height $PLATE_HEIGHT " +
                    "GROUP BY ${groupBy(weight, unit)}) ORDER BY s._id",
            )
            countDropped(DroppedKind.PLATES, t)
        }

        /** Bars weighing 0–1000 of the default (0) or an existing exercise; one per exercise and unit, the newest. */
        private fun bars() {
            val t = "Barbell"
            if (!source.has(t)) return
            val weight = col(t, "weight", alias = "b")
            val unit = col(t, "unit", "0", alias = "b")
            val exercise = col(t, "exercise_id", "0", alias = "b")
            copy(
                t, "_id, weight, unit, exercise_id",
                "SELECT s._id, CAST(${col(t, "weight")} AS REAL), ${col(t, "unit", "0")}, " +
                    "${col(t, "exercise_id", "0")} FROM $SOURCE.$t s WHERE s._id IN (SELECT max(b._id) " +
                    "FROM $SOURCE.$t b WHERE ${isNumber(weight)} AND $weight $BAR_WEIGHT " +
                    "AND ${isEnum(unit, PLATE_UNITS)} " +
                    "AND typeof($exercise) = 'integer' AND ($exercise = 0 OR $exercise IN ${idsOf("exercise")}) " +
                    "GROUP BY ${groupBy(exercise, unit)}) ORDER BY s._id",
            )
            countDropped(DroppedKind.BARS, t)
        }

        private fun graphFavourites() {
            val t = "ExerciseGraphFavourite"
            if (!source.has(t)) return
            val graph = col(t, "graph_type_id", "0")
            val exercise = col(t, "exercise_id")
            copy(
                t,
                "_id, group_id, exercise_id, graph_type_id, sort_order, is_default, time_period, custom_start_date, " +
                    "custom_end_date",
                "SELECT s._id, ${anyInteger(col(t, "group_id"))}, $exercise, $graph, " +
                    "${anyInteger(col(t, "sort_order"))}, ${flag(col(t, "is_default", "0"))}, " +
                    "${enum(col(t, "time_period", "0"), GRAPH_PERIODS, "0")}, NULL, NULL " +
                    "FROM $SOURCE.$t s WHERE ${isEnum(graph, GRAPH_TYPES)} AND $exercise IN ${idsOf("exercise")} " +
                    "ORDER BY s._id",
            )
            countDropped(DroppedKind.GRAPH_FAVOURITES, t)
        }

        /** Rep-max grid favourites keep only existing exercises; one with none left is dropped. */
        private fun repMaxGridFavourites() {
            val t = "RepMaxGridFavourite"
            if (!source.has(t)) return
            val exercises = driver.rows("SELECT _id FROM main.exercise") { it.getLong(0)!! }.toSet()
            val rows = driver.rows(
                "SELECT s._id, ${col(t, "exercise_ids")}, COALESCE(${col(t, "rep_counts")}, ''), " +
                    "${flag(col(t, "is_default", "0"))}, ${anyInteger(col(t, "sort_order"))} " +
                    "FROM $SOURCE.$t s ORDER BY s._id",
            ) { cursor -> Columns(cursor).run { RepMaxRow(long()!!, string(), string()!!, long()!!, long()!!) } }
            rows.forEach { row ->
                val kept = row.exerciseIds.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
                    .filter { it in exercises }
                if (kept.isEmpty()) return@forEach
                driver.insert(
                    "main.RepMaxGridFavourite",
                    mapOf(
                        "_id" to row.id,
                        "exercise_ids" to kept.joinToString(","),
                        "rep_counts" to row.repCounts,
                        "is_default" to row.isDefault,
                        "sort_order" to row.sortOrder,
                    ),
                )
            }
            countDropped(DroppedKind.REP_MAX_GRID_FAVOURITES, t)
        }

        /** The first `settings` row, mapped (contracts/fitnotes-import.md "Settings mapping"), as the copy's row. */
        private fun settings(): Map<String, Any?> {
            val t = "settings"
            val mapped = if (source.has(t)) {
                val columns = driver.strings("PRAGMA $SOURCE.table_info(\"$t\")", column = 1)
                val select = columns.joinToString { "typeof(\"$it\"), \"$it\"" }
                driver.rows("SELECT $select FROM $SOURCE.$t ORDER BY rowid LIMIT 1") { rowValues(it, columns) }
                    .firstOrNull()?.let(FitNotesSettings::map).orEmpty()
            } else {
                emptyMap()
            }
            SettingsSnapshot.write(driver, mapped)
            return mapped
        }

        /** Each column's value as SQLite stored it: Long, Double, String or null. */
        private fun rowValues(cursor: SqlCursor, columns: List<String>): Map<String, Any?> =
            columns.withIndex().associate { (index, column) ->
                val value = when (cursor.getString(index * 2)) {
                    "integer" -> cursor.getLong(index * 2 + 1)
                    "real" -> cursor.getDouble(index * 2 + 1)
                    "text" -> cursor.getString(index * 2 + 1)
                    else -> null
                }
                column.lowercase() to value
            }
    }

    /** Reads a row's columns left to right. */
    private class Columns(private val cursor: SqlCursor) {
        private var index = 0

        fun long(): Long? = cursor.getLong(index++)

        fun double(): Double? = cursor.getDouble(index++)

        fun string(): String? = cursor.getString(index++)
    }

    /** Inserts one row into [table]: [values] by column, each a Long, Double, String or null. */
    private fun SqlDriver.insert(table: String, values: Map<String, Any?>) {
        val columns = values.keys.joinToString()
        val placeholders = values.keys.joinToString { "?" }
        execute(null, "INSERT INTO $table ($columns) VALUES ($placeholders)", values.size) {
            values.values.forEachIndexed { index, value -> bind(index, value) }
        }
    }

    private fun SqlPreparedStatement.bind(index: Int, value: Any?) {
        when (value) {
            null -> bindString(index, null)
            is Long -> bindLong(index, value)
            is Double -> bindDouble(index, value)
            is String -> bindString(index, value)
            else -> error("Can't bind $value")
        }
    }

    private fun <T> SqlDriver.rows(sql: String, map: (SqlCursor) -> T): List<T> =
        executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                val rows = mutableListOf<T>()
                while (cursor.next().value) rows += map(cursor)
                QueryResult.Value(rows)
            },
            parameters = 0,
        ).value

    private fun SqlDriver.strings(sql: String, column: Int = 0): List<String> =
        rows(sql) { it.getString(column).orEmpty() }

    private fun SqlDriver.long(sql: String): Long = rows(sql) { it.getLong(0) ?: 0L }.first()
}
