package app.liftmatrix.core.export

import app.liftmatrix.core.domain.exercises.effectiveUnit
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.format.Durations
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.prefs.UnitSystem
import app.liftmatrix.db.LiftMatrixDb
import app.liftmatrix.db.SelectForExport

/** Spreadsheet Export's checkboxes (`export_include_comments`, `export_include_timestamp`; Detail §13.4). */
data class CsvOptions(val includeComments: Boolean = false, val includeTimestamp: Boolean = false)

/** An export ready to save or share: its file name and the bytes of the `.csv` file. */
class CsvFile(val name: String, val bytes: ByteArray) {
    companion object {
        const val MIME_TYPE: String = "text/csv"
    }
}

/**
 * Spreadsheet Export (Detail §13.4, contracts/csv-export.md, FR-084):
 * - UTF-8 with one byte-order mark first, so Excel detects the encoding; LF between rows, no trailing newline, and an
 *   unquoted header row.
 * - The cell separator and decimal mark a spreadsheet in the phone's language expects: `;` and `62,5` where the
 *   language writes decimals with a comma (German, French, …), otherwise `,` and `62.5` (owner, T192).
 * - Text cells (names, units, comments) always quoted, quotes doubled, line breaks turned into spaces, and an empty
 *   value written as `""`.
 * - Numbers to at most 2 decimals, unquoted; a field the exercise's type doesn't use is empty.
 *
 * Calls block on the database, so run them off the main thread.
 */
class CsvExporter(
    private val database: LiftMatrixDb,
    private val names: NameResolver,
    private val clock: Clock,
    private val numbers: NumberFormatter,
) {
    /**
     * Workout data: one row per counted set (pending sets and all-zero rows are not workouts done), by date then id.
     * Weight is in the exercise's display unit under [unitSystem]; distance is in its own stored unit.
     */
    fun workoutData(options: CsvOptions, unitSystem: UnitSystem): CsvFile {
        val header = if (options.includeComments) WORKOUT_HEADER + COMMENT else WORKOUT_HEADER
        val format = CsvFormat.forDecimalSeparator(numbers.decimalSeparator)
        val csv = buildString {
            append(BOM)
            append(header.joinToString(format.separator))
            database.trainingLogQueries.selectForExport().executeAsList().forEach { set ->
                append('\n')
                append(workoutCells(set, options, unitSystem, format).joinToString(format.separator))
            }
        }
        val timestamp = if (options.includeTimestamp) FileNames.timestamp(clock) else null
        return CsvFile(FileNames.workoutExport(timestamp), csv.encodeToByteArray())
    }

    private fun workoutCells(
        set: SelectForExport,
        options: CsvOptions,
        unitSystem: UnitSystem,
        format: CsvFormat,
    ): List<String> {
        val type = ExerciseType.fromId(set.exercise_type_id)
        val weightUnit = WeightUnitChoice.fromId(set.weight_unit_id).effectiveUnit(unitSystem)
        val weight = if (weightUnit == WeightUnit.LBS) Units.kgToLbs(set.metric_weight) else set.metric_weight
        val distanceUnit = DistanceUnit.fromId(set.unit)
        val cells = listOf(
            set.date,
            text(names.exerciseName(set.exercise_name, set.exercise_key)),
            text(names.categoryName(set.category_name, set.category_key)),
            if (type.hasWeight) format.number(weight) else "",
            text(if (type.hasWeight) weightUnit.symbol else ""),
            if (type.hasReps) set.reps.toString() else "",
            if (type.hasDistance) format.number(set.distance) else "",
            text(if (type.hasDistance) distanceUnit.symbol else ""),
            if (type.hasTime) Durations.clock(set.duration_seconds) else "",
        )
        return if (options.includeComments) cells + text(set.comment.orEmpty()) else cells
    }

    private companion object {
        const val BOM = "﻿"
        val WORKOUT_HEADER = listOf(
            "Date", "Exercise", "Category", "Weight", "Weight Unit", "Reps", "Distance", "Distance Unit", "Time",
        )
        const val COMMENT = "Comment"

        /** A quoted text cell: quotes doubled, each line break (CRLF, CR or LF) a single space. */
        fun text(value: String): String =
            "\"" + value.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace("\"", "\"\"") + "\""
    }
}

/**
 * The cell separator and decimal mark: `;` and `,` when the phone's language writes decimals with a comma, as
 * spreadsheets in that language read them, otherwise `,` and `.`. Numbers have no grouping separator either way.
 */
internal enum class CsvFormat(val separator: String, private val decimalMark: Char) {
    DOT_DECIMALS(",", '.'),
    COMMA_DECIMALS(";", ','),
    ;

    /** At most 2 decimals (`62.5` or `62,5`, `100`). */
    fun number(value: Double): String = Units.formatForStorage(value).replace('.', decimalMark)

    companion object {
        fun forDecimalSeparator(decimalSeparator: Char): CsvFormat =
            if (decimalSeparator == ',') COMMA_DECIMALS else DOT_DECIMALS
    }
}
