package app.liftmatrix.refdata

import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.prefs.PrefKeys
import java.io.File
import java.sql.Connection

/**
 * Writes `tools/refdata/fixtures/csv-edge-cases.liftmatrix`, the backup for checking Spreadsheet Export in spreadsheet
 * apps (T192, SC-009, contracts/csv-export.md). Restore it, export workout data, and open the file.
 *
 * ```
 * ./gradlew :tools:refdata:csvEdgeCases
 * ```
 *
 * Its names and comments hold `,`, `"`, line breaks, `é`, `ß`, `ü` and emoji, its weights and distances are
 * decimals, and its exercise types leave different cells empty. *Include comments* is on in its settings, so the
 * export has the Comment column without changing anything. The expected rows are in checklists/release-1.md.
 */
internal object CsvEdgeCases {
    @JvmStatic
    fun main(args: Array<String>) {
        val file = File(args.singleOrNull() ?: "fixtures/csv-edge-cases.liftmatrix")
        file.absoluteFile.parentFile.mkdirs()
        LiftMatrixBackupWriter.create(
            file = file,
            settings = LiftMatrixBackupWriter.defaultSettings + (PrefKeys.EXPORT_INCLUDE_COMMENTS.name to true),
            fill = ::insert,
            report = {},
        )
        println("Wrote ${file.absolutePath} (${sets.size} sets)")
    }

    /** A custom category with every awkward character in its name. */
    private const val CATEGORY = "Oberkörper, \"schwer\"\nÜbungen 💪"

    private class Exercise(
        val name: String,
        val type: ExerciseType,
        val weightUnit: WeightUnitChoice = WeightUnitChoice.METRIC,
        val builtIn: Boolean = false,
    )

    private val press = Exercise("Press, \"heavy\"", ExerciseType.WEIGHT_AND_REPS)
    private val curl = Exercise("Crème brûlée curl", ExerciseType.WEIGHT_AND_REPS, WeightUnitChoice.IMPERIAL)
    private val squat = Exercise("Kniebeuge\n(Pause, 2 s)", ExerciseType.WEIGHT_AND_REPS)
    private val walk = Exercise("Fußweg zur Straße 🏃", ExerciseType.DISTANCE_AND_TIME)
    private val farmer = Exercise("Farmer’s Walk", ExerciseType.WEIGHT_AND_DISTANCE)
    private val pushUp = Exercise("Liegestütz", ExerciseType.REPS)
    private val bench = Exercise("Barbell Flat Bench Press", ExerciseType.WEIGHT_AND_REPS, builtIn = true)

    private class FixtureSet(
        val date: String,
        val exercise: Exercise,
        val kg: Double = 0.0,
        val reps: Int = 0,
        val distance: Double = 0.0,
        val distanceUnit: DistanceUnit = DistanceUnit.METRES,
        val seconds: Int = 0,
        val comment: String? = null,
    )

    /** In export order: by date, then id. */
    private val sets = listOf(
        FixtureSet("2026-12-01", press, kg = 62.5, reps = 5, comment = "Grip \"wide\", then narrow"),
        FixtureSet("2026-12-01", press, kg = 60.0, reps = 8),
        FixtureSet("2026-12-01", curl, kg = Units.lbsToKg(27.5), reps = 10,
            comment = "Ellbogen ruhig halten\nnächstes Mal 30 lbs"),
        FixtureSet("2026-12-01", squat, kg = 102.25, reps = 3, comment = "Komma, \"Zitat\"\nZeile 2: é ß ü 👍"),
        FixtureSet("2026-12-02", walk, distance = 5.25, distanceUnit = DistanceUnit.KILOMETRES, seconds = 1650,
            comment = "Regen 🌧️, trotzdem gut"),
        FixtureSet("2026-12-02", walk, distance = 3.1, distanceUnit = DistanceUnit.MILES, seconds = 1800),
        FixtureSet("2026-12-02", farmer, kg = 32.5, distance = 40.5),
        FixtureSet("2026-12-03", bench, kg = 100.0, reps = 5),
        FixtureSet("2026-12-03", pushUp, reps = 20, comment = "Ohne Pause"),
    )

    private fun insert(connection: Connection) {
        val category = connection.insert(
            "INSERT INTO Category (name, colour, sort_order) VALUES (?, ?, 0)",
            CATEGORY,
            CATEGORY_COLOUR,
        )
        val ids = sets.map { it.exercise }.distinct().associateWith { exercise ->
            if (exercise.builtIn) {
                connection.single("SELECT _id FROM exercise WHERE name = ?", exercise.name)
            } else {
                connection.insert(
                    "INSERT INTO exercise (name, category_id, exercise_type_id, weight_unit_id) VALUES (?, ?, ?, ?)",
                    exercise.name,
                    category,
                    exercise.type.id,
                    exercise.weightUnit.id,
                )
            }
        }
        sets.forEach { set ->
            val id = connection.insert(
                "INSERT INTO training_log (exercise_id, date, metric_weight, reps, unit, distance, duration_seconds) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)",
                ids.getValue(set.exercise),
                set.date,
                set.kg,
                set.reps,
                set.distanceUnit.id,
                set.distance,
                set.seconds,
            )
            set.comment?.let {
                connection.insert("INSERT INTO Comment (date, owner_type_id, owner_id, comment) VALUES (?, 1, ?, ?)",
                    set.date, id, it)
            }
        }
    }

    private fun Connection.insert(sql: String, vararg values: Any?): Long {
        prepareStatement(sql).use { statement ->
            values.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeUpdate()
        }
        return single("SELECT last_insert_rowid()")
    }

    private fun Connection.single(sql: String, vararg values: Any?): Long = prepareStatement(sql).use { statement ->
        values.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
        statement.executeQuery().use { result ->
            check(result.next()) { "No row for $sql ${values.toList()}" }
            result.getLong(1)
        }
    }

    /** Teal, like a category colour picked in the app. */
    private const val CATEGORY_COLOUR = 0xFF16A085.toInt()
}
