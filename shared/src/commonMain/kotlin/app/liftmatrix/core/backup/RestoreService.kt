package app.liftmatrix.core.backup

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.platform.AppRestarter
import app.liftmatrix.core.platform.DatabaseFiles
import app.liftmatrix.core.platform.WorkoutTimerNotifier
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.WorkoutTimerStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.math.floor

/** What a restore or import did (contracts/backup-file.md, Restore). Only [Restored] and [Added] changed anything. */
sealed interface RestoreResult {
    /** The backup replaced the live data and settings; the app is restarting. */
    data object Restored : RestoreResult

    /** *Add workouts* added what [summary] counts; settings were left alone and the app keeps running. */
    data class Added(val summary: MergeSummary) : RestoreResult

    /** Not SQLite, unreadable or damaged, or missing `Category`, `exercise` or `training_log`. */
    data object NotABackup : RestoreResult

    /** Made by a newer Lift Matrix: the user needs to update the app. */
    data class NewerVersion(val fileVersion: Long, val appVersion: Long) : RestoreResult

    /** Upgrading the older file failed with [message]. */
    data class MigrationFailed(val message: String) : RestoreResult

    /** A FitNotes backup without [column] (`Table.column`), which the import needs (Detail §13.5). */
    data class FitNotesMissingColumn(val column: String) : RestoreResult

    /** Converting the FitNotes backup failed with [message] (contracts/fitnotes-import.md, Guarantees). */
    data class ConversionFailed(val message: String) : RestoreResult

    /** *Add workouts* failed with [message] and was rolled back: nothing was added (Detail §13.2 *Add*). */
    data class MergeFailed(val message: String) : RestoreResult
}

/** What the launch check found (see [RestoreService.recover]). */
enum class RestoreRecovery {
    /** No restore was in progress. */
    NONE,

    /** A restore stopped before the swap: the old database stays and the copy is deleted. */
    ROLLED_BACK,

    /** A restore stopped after the swap: its preferences, timer stop and clean-up were finished. */
    FINISHED,
}

/**
 * Restores a Lift Matrix backup or imports a FitNotes one (Detail §13.2, contracts/backup-file.md,
 * contracts/fitnotes-import.md, data-model.md "Restore and import").
 *
 * 0. **Identify** ([identify]): copy the file next to the live database (the staging copy) and decide by its contents
 *    whether it is a Lift Matrix or a FitNotes backup. Nothing else changes; [cancel] deletes the copy.
 * 1. **Prepare the copy** ([replace] or [add]): convert a FitNotes backup into a new Lift Matrix copy, refuse a newer
 *    schema and migrate an older one. A refusal deletes the copy and leaves the live database untouched.
 *
 * *Replace all data* ([replace]) then readies the copy (personal records recalculated when the copy's settings track
 * them, the `settings` row rewritten with only usable values) and:
 * 2. **Swap**: write a recovery marker, close the live database and rename the copy over it in one atomic step.
 * 3. **Finish**: restore the preferences, drop the `settings` table, stop a running workout timer without saving a
 *    `WorkoutTime` row (Detail §13.2, as *Cancel Timer*), delete the marker, reopen and restart the app.
 *
 * *Add workouts* ([add]) instead merges the copy into the live database in one transaction ([MergeImporter]) and
 * deletes it: no marker, no restart.
 *
 * [progress] follows either from 0 to 1 for the progress dialog. If the process dies between the marker and the end
 * of a swap, [recover] at the next launch, before the database opens, rolls back (the copy still exists, so the swap
 * never happened) or finishes (the copy was renamed); a copy without a marker is deleted. Calls block on file and
 * database work, so run them off the main thread.
 */
@Suppress("TooManyFunctions") // One function per restore step (data-model.md "Restore and import").
class RestoreService(
    private val files: DatabaseFiles,
    private val preferences: PreferenceStore,
    private val timer: WorkoutTimerStore,
    private val timerNotifier: WorkoutTimerNotifier,
    private val restarter: AppRestarter,
    private val merger: MergeImporter,
    private val schema: SqlSchema<QueryResult.Value<Unit>> = DatabaseFactory.Schema,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) {
    private val staging = stagingPath(files.databasePath).toPath()
    private val marker = markerPath(files.databasePath).toPath()
    private val conversion = conversionPath(files.databasePath).toPath()

    /** The kind of the staged file, between [identify] and [replace], [add] or [cancel]. */
    private var staged: BackupKind? = null

    /** FitNotes rows the last conversion left out, for the *Add workouts* summary. */
    private var notImported: Map<DroppedKind, Int> = emptyMap()

    private val fraction = MutableStateFlow(0f)

    /**
     * How far the running *Replace all data* or *Add workouts* is, from 0 to 1 (Detail §13.2: the progress dialog). It
     * never goes backwards during a run and reaches 1 only when the run succeeded. [identify] sets it back to 0.
     */
    val progress: StateFlow<Float> = fraction.asStateFlow()

    /**
     * Copies the picked file [bytes] next to the database and identifies it by its contents (Detail §13.2 *Identify*).
     * The live database is not touched. A refusal deletes the copy; an identified file waits for [replace] or
     * [cancel]. A file staged earlier is replaced.
     */
    fun identify(bytes: ByteArray, fileName: String): Identification {
        discardStaging()
        fraction.value = 0f
        if (!SqliteFiles.hasSqliteHeader(bytes)) return Identification.Refused(RestoreResult.NotABackup)
        fileSystem.write(staging) { write(bytes) }
        val outcome = openStaging()?.let { driver ->
            try {
                BackupIdentifier.identify(driver, schema.version)
            } finally {
                driver.close()
            }
        } ?: BackupIdentifier.Outcome.Refused(RestoreResult.NotABackup)
        return when (outcome) {
            is BackupIdentifier.Outcome.Kind -> {
                staged = outcome.kind
                Identification.Identified(outcome.kind, fileName)
            }
            is BackupIdentifier.Outcome.Refused -> {
                discardStaging()
                Identification.Refused(outcome.result)
            }
        }
    }

    /** *Cancel* at the choice: deletes the staging copy. Nothing else was changed. */
    fun cancel() {
        discardStaging()
        fraction.value = 0f
    }

    /** Identifies [bytes] and, unless refused, replaces all data with it: the restore flow before the choice dialog. */
    suspend fun restore(bytes: ByteArray): RestoreResult = when (val identified = identify(bytes, fileName = "")) {
        is Identification.Identified -> replace()
        is Identification.Refused -> identified.result
    }

    /**
     * *Replace all data* with the file [identify] staged. The app restarts afterwards, and also if the swap itself
     * fails.
     */
    suspend fun replace(): RestoreResult {
        val kind = takeStaged()
        val settings = when (val prepared = prepareForReplace(kind)) {
            is Prepared.Ready -> prepared.settings
            is Prepared.Refused -> {
                discardStaging()
                return prepared.result
            }
        }
        // Past this point the restore runs to the end even if its caller goes away.
        withContext(NonCancellable) {
            SqliteFiles.writeDurably(fileSystem, marker, MARKER_TEXT)
            try {
                files.close()
                files.swap(staging.toString())
                report(SWAPPED)
                finish(settings)
                files.reopen()
                report(DONE)
            } finally {
                // On success the restored data and settings load fresh; on a failure the launch check settles it.
                restarter.restart()
            }
        }
        return RestoreResult.Restored
    }

    /**
     * *Add workouts* with the file [identify] staged (Detail §13.2 *Add*): its workouts and body measurements are
     * added to the live data in one transaction, and the staging copy is deleted. Settings, the running workout timer
     * and everything else are left alone, and the app doesn't restart. A failure adds nothing
     * ([RestoreResult.MergeFailed]).
     */
    @Suppress("TooGenericExceptionCaught") // The merge can fail in any way; it rolls back and the user is shown why.
    suspend fun add(): RestoreResult {
        val kind = takeStaged()
        val refusal = prepareCopy(kind)
        if (refusal != null) {
            discardStaging()
            return refusal
        }
        report(PREPARED)
        val tracksRecords = preferences.get(PrefKeys.TRACK_PERSONAL_RECORDS)
        val dropped = notImported
        val result = try {
            withStaging(RestoreResult.NotABackup) { driver ->
                val summary = merger.merge(driver, tracksRecords) { done, total ->
                    report(PREPARED + (MERGED - PREPARED) * done / total)
                }
                RestoreResult.Added(summary.copy(notImported = dropped))
            }
        } catch (failure: Exception) {
            RestoreResult.MergeFailed(reasonFor(failure))
        } finally {
            discardStaging()
        }
        if (result is RestoreResult.Added) report(DONE)
        return result
    }

    private fun takeStaged(): BackupKind {
        val kind = checkNotNull(staged) { "No file is staged: identify one first" }
        staged = null
        fraction.value = 0f
        return kind
    }

    /** Raises [progress] to [value], in whole percents, never lowering it. */
    private fun report(value: Float) {
        val percent = floor(value.coerceIn(0f, 1f) * PERCENT) / PERCENT
        if (percent > fraction.value) fraction.value = percent
    }

    /**
     * Settles a restore the process didn't live through (SC-007). Call it at launch, before the database opens; it
     * only reads one file name when nothing was in progress.
     */
    suspend fun recover(): RestoreRecovery = when {
        !fileSystem.exists(marker) -> {
            // A copy left at the choice, during a conversion or by an interrupted *Add workouts* (Detail §13.2).
            discardStaging()
            RestoreRecovery.NONE
        }
        fileSystem.exists(staging) -> {
            // The copy wasn't renamed, so the live database is the old one. The marker goes first: a crash between
            // the two deletes then leaves only a stray copy, never a marker that claims a swap.
            fileSystem.delete(marker)
            discardStaging()
            RestoreRecovery.ROLLED_BACK
        }
        else -> {
            finish(settingsLeftInLiveDatabase())
            RestoreRecovery.FINISHED
        }
    }

    /** After a swap, the copy's `settings` row until [finish] drops it; null once dropped (preferences restored). */
    private fun settingsLeftInLiveDatabase(): Map<String, Any?>? {
        val driver = files.open(files.databasePath)
        try {
            return if (SettingsSnapshot.exists(driver)) SettingsSnapshot.read(driver) else null
        } finally {
            driver.close()
        }
    }

    private fun discardStaging() {
        staged = null
        notImported = emptyMap()
        SqliteFiles.delete(fileSystem, staging)
        SqliteFiles.delete(fileSystem, conversion)
    }

    /**
     * Brings the staged copy to the current schema (Detail §13.2 *Prepare*): a FitNotes backup is converted, an older
     * Lift Matrix backup migrated. Null when it worked, else the refusal.
     */
    private fun prepareCopy(kind: BackupKind): RestoreResult? {
        val refusal = if (kind == BackupKind.FITNOTES) convertStaged() else null
        return refusal ?: withStaging(RestoreResult.NotABackup, ::upgrade)
    }

    /** [prepareCopy], then readies the copy for the swap. */
    private fun prepareForReplace(kind: BackupKind): Prepared {
        val refusal = prepareCopy(kind)
        if (refusal != null) return Prepared.Refused(refusal)
        report(PREPARED)
        return withStaging(Prepared.Refused(RestoreResult.NotABackup), ::readyCopy)
    }

    /** Runs [block] on the opened staging copy, then closes it; [unreadable] when it can't be opened. */
    private fun <T> withStaging(unreadable: T, block: (SqlDriver) -> T): T {
        val driver = openStaging() ?: return unreadable
        try {
            return block(driver)
        } finally {
            driver.close()
        }
    }

    /**
     * Converts the staged FitNotes file into a new, unseeded Lift Matrix database, which then takes the staging copy's
     * place. Returns the refusal when the conversion fails; the half-made copy is deleted.
     */
    @Suppress("TooGenericExceptionCaught") // The conversion can fail in any way; the user is shown its message.
    private fun convertStaged(): RestoreResult? {
        SqliteFiles.delete(fileSystem, conversion)
        try {
            val driver = files.create(conversion.toString(), DatabaseFactory.UnseededSchema)
            try {
                val converted = FitNotesConverter.convert(driver, staging.toString())
                notImported = converted.dropped.filterValues { it > 0 }
                SqliteFiles.useRollbackJournal(driver)
            } finally {
                driver.close()
            }
        } catch (failure: Exception) {
            SqliteFiles.delete(fileSystem, conversion)
            return RestoreResult.ConversionFailed(reasonFor(failure))
        }
        SqliteFiles.delete(fileSystem, staging)
        fileSystem.atomicMove(conversion, staging)
        SqliteFiles.delete(fileSystem, conversion)
        return null
    }

    /** Refuses a newer or unknown schema and migrates an older one; null when the copy is current. */
    private fun upgrade(driver: SqlDriver): RestoreResult? {
        val version = schemaVersionOf(driver)
        return when {
            version == null -> RestoreResult.NotABackup
            version > schema.version -> RestoreResult.NewerVersion(version, schema.version)
            version < schema.version -> migrate(driver, version)
            else -> null
        }
    }

    @Suppress("SwallowedException") // The file is untrusted input: any failure to open it means it isn't a backup.
    private fun openStaging(): SqlDriver? = try {
        files.open(staging.toString())
    } catch (ignored: Exception) {
        null
    }

    /** The file's schema version, or null when it isn't a Lift Matrix database. */
    @Suppress("SwallowedException") // As openStaging: a file SQLite can't read is not a backup.
    private fun schemaVersionOf(driver: SqlDriver): Long? = try {
        val tables = SqliteFiles.tableNames(driver)
        val valid = SqliteFiles.passesQuickCheck(driver) && CORE_TABLES.all { it in tables }
        SqliteFiles.userVersion(driver).takeIf { valid && it >= 1 }
    } catch (ignored: Exception) {
        null
    }

    /** Upgrades the copy to the app's schema in one transaction; null when it worked. */
    @Suppress("TooGenericExceptionCaught") // A migration can fail in any way; the user is shown its message.
    private fun migrate(driver: SqlDriver, from: Long): RestoreResult? = try {
        object : TransacterImpl(driver) {}.transaction {
            schema.migrate(driver, from, schema.version)
            SqliteFiles.setUserVersion(driver, schema.version)
        }
        null
    } catch (failure: Exception) {
        RestoreResult.MigrationFailed(reasonFor(failure))
    }

    /**
     * Readies a valid copy for the swap: personal records are recalculated when the backup tracks them (so a restore
     * never adds flags the user turned off), and the `settings` row is rewritten with only usable values, so the
     * launch check can rely on it.
     */
    @Suppress("SwallowedException") // A file whose rows the app can't read is not a usable backup.
    private fun readyCopy(driver: SqlDriver): Prepared = try {
        SqliteFiles.useRollbackJournal(driver)
        val settings = SettingsSnapshot.read(driver)
        SettingsSnapshot.write(driver, settings)
        val tracksRecords = settings[PrefKeys.TRACK_PERSONAL_RECORDS.name] as? Boolean
            ?: PrefKeys.TRACK_PERSONAL_RECORDS.default
        if (tracksRecords) {
            val database = DatabaseFactory.open(driver)
            Recompute(database, Transactions(database)).all { done, total ->
                report(PREPARED + (RECOMPUTED - PREPARED) * done / total)
            }
        }
        Prepared.Ready(settings)
    } catch (ignored: Exception) {
        Prepared.Refused(RestoreResult.NotABackup)
    }

    /**
     * Everything after the swap. Each step is safe to run twice, and the marker goes last, so a crash part-way is
     * finished by [recover]. [settings] is null when they were already restored and their table dropped.
     */
    private suspend fun finish(settings: Map<String, Any?>?) {
        SqliteFiles.delete(fileSystem, staging)
        if (settings != null) preferences.restore(settings)
        val driver = files.open(files.databasePath)
        try {
            SettingsSnapshot.drop(driver)
        } finally {
            driver.close()
        }
        timer.clear()
        timerNotifier.clear()
        fileSystem.delete(marker)
    }

    private sealed interface Prepared {
        class Ready(val settings: Map<String, Any?>) : Prepared
        class Refused(val result: RestoreResult) : Prepared
    }

    companion object {
        // Progress marks (Detail §13.2): preparing the copy, then recalculating records or merging, then the swap.
        private const val PREPARED = 0.2f
        private const val RECOMPUTED = 0.9f
        private const val SWAPPED = 0.95f
        private const val MERGED = 0.99f
        private const val DONE = 1f
        private const val PERCENT = 100f

        private fun reasonFor(failure: Exception): String = failure.message ?: failure::class.simpleName.orEmpty()

        /** Every Lift Matrix database has these (Detail §13.2); table names compare lower-cased. */
        private val CORE_TABLES = listOf("category", "exercise", "training_log")

        private const val MARKER_TEXT = "A Lift Matrix restore is swapping in a backup. See RestoreService.recover.\n"

        /** The copy being prepared: next to the live database, so the swap is a rename on the same storage. */
        fun stagingPath(databasePath: String): String = "$databasePath.restore"

        /** Present only while a prepared copy is being swapped in and finished. */
        fun markerPath(databasePath: String): String = "$databasePath.restoring"

        /** The new Lift Matrix copy a FitNotes backup is converted into, before it replaces the staging copy. */
        fun conversionPath(databasePath: String): String = "$databasePath.restore-converting"
    }
}
