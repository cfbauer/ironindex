package app.liftmatrix.core.backup

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver

/** What a picked file holds (Detail §13.2 *Identify*). */
enum class BackupKind { LIFT_MATRIX, FITNOTES }

/** The outcome of [RestoreService.identify]: the kind and file name for the choice dialog, or why it was refused. */
sealed interface Identification {
    data class Identified(val kind: BackupKind, val fileName: String) : Identification

    data class Refused(val result: RestoreResult) : Identification
}

/**
 * Decides by contents, never by name or MIME type, whether a staged file is a Lift Matrix or a FitNotes backup
 * (contracts/fitnotes-import.md "Identification"). Table and column names compare without regard to letter case.
 */
internal object BackupIdentifier {
    /** Every Lift Matrix and FitNotes database has these. */
    private val CORE_TABLES = listOf("category", "exercise", "training_log")

    /** The columns a FitNotes file must have, in the order they are checked (Detail §13.5). */
    val FITNOTES_REQUIRED_COLUMNS: List<Pair<String, String>> = listOf(
        "Category" to "name",
        "exercise" to "name",
        "exercise" to "category_id",
        "exercise" to "exercise_type_id",
        "training_log" to "exercise_id",
        "training_log" to "date",
        "training_log" to "metric_weight",
        "training_log" to "reps",
    )

    sealed interface Outcome {
        data class Kind(val kind: BackupKind) : Outcome

        data class Refused(val result: RestoreResult) : Outcome
    }

    /**
     * Identifies the database [driver] has open. A Lift Matrix backup newer than [appVersion], or with no schema
     * version, is refused here, before the choice.
     */
    @Suppress("SwallowedException") // The file is untrusted input: any failure to read it means it isn't a backup.
    fun identify(driver: SqlDriver, appVersion: Long): Outcome = try {
        when {
            !SqliteFiles.passesQuickCheck(driver) -> notABackup()
            !SqliteFiles.tableNames(driver).containsAll(CORE_TABLES) -> notABackup()
            "builtin_key" in columnNames(driver, "Category") -> liftMatrix(SqliteFiles.userVersion(driver), appVersion)
            else -> fitNotes(driver)
        }
    } catch (ignored: Exception) {
        notABackup()
    }

    /** The lower-cased column names of [table], or none when it doesn't exist. */
    fun columnNames(driver: SqlDriver, table: String): Set<String> =
        driver.executeQuery(
            identifier = null,
            sql = "SELECT lower(name) FROM pragma_table_info(?)",
            mapper = { cursor ->
                val names = mutableSetOf<String>()
                while (cursor.next().value) cursor.getString(0)?.let(names::add)
                QueryResult.Value(names)
            },
            parameters = 1,
        ) { bindString(0, table) }.value

    private fun liftMatrix(version: Long, appVersion: Long): Outcome = when {
        version < 1 -> notABackup()
        version > appVersion -> Outcome.Refused(RestoreResult.NewerVersion(version, appVersion))
        else -> Outcome.Kind(BackupKind.LIFT_MATRIX)
    }

    private fun fitNotes(driver: SqlDriver): Outcome {
        val columns = FITNOTES_REQUIRED_COLUMNS.map { it.first }.distinct().associateWith { columnNames(driver, it) }
        val missing = FITNOTES_REQUIRED_COLUMNS.firstOrNull { (table, column) -> column !in columns.getValue(table) }
        return if (missing == null) {
            Outcome.Kind(BackupKind.FITNOTES)
        } else {
            Outcome.Refused(RestoreResult.FitNotesMissingColumn("${missing.first}.${missing.second}"))
        }
    }

    private fun notABackup(): Outcome = Outcome.Refused(RestoreResult.NotABackup)
}
