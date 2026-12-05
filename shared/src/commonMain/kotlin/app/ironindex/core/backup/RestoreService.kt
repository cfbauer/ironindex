package app.ironindex.core.backup

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.db.Transactions
import app.ironindex.core.domain.records.Recompute
import app.ironindex.core.platform.AppRestarter
import app.ironindex.core.platform.DatabaseFiles
import app.ironindex.core.platform.WorkoutTimerNotifier
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.WorkoutTimerStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath

/** What a restore did (contracts/backup-file.md, Restore). Only [Restored] changed anything. */
sealed interface RestoreResult {
    /** The backup replaced the live data and settings; the app is restarting. */
    data object Restored : RestoreResult

    /** Not SQLite, unreadable or damaged, or missing `Category`, `exercise` or `training_log`. */
    data object NotABackup : RestoreResult

    /** Made by a newer IronIndex: the user needs to update the app. */
    data class NewerVersion(val fileVersion: Long, val appVersion: Long) : RestoreResult

    /** Upgrading the older file failed with [message]. */
    data class MigrationFailed(val message: String) : RestoreResult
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
 * Restores a backup file (Detail §13.2, contracts/backup-file.md, data-model.md Restore states).
 *
 * 1. **Prepare a copy** next to the live database: check it is an IronIndex database, refuse a newer schema, migrate
 *    an older one, recalculate personal records when the backup tracks them, and rewrite its `settings` row with only
 *    usable values. A refusal deletes the copy and leaves the live database untouched.
 * 2. **Swap**: write a recovery marker, close the live database and rename the copy over it in one atomic step.
 * 3. **Finish**: restore the preferences, drop the `settings` table, stop a running workout timer without saving a
 *    `WorkoutTime` row (Detail §13.2, as *Cancel Timer*), delete the marker, reopen and restart the app.
 *
 * If the process dies between the marker and the end, [recover] at the next launch, before the database opens,
 * rolls back (the copy still exists, so the swap never happened) or finishes (the copy was renamed). Calls block on
 * file and database work, so run them off the main thread.
 */
class RestoreService(
    private val files: DatabaseFiles,
    private val preferences: PreferenceStore,
    private val timer: WorkoutTimerStore,
    private val timerNotifier: WorkoutTimerNotifier,
    private val restarter: AppRestarter,
    private val schema: SqlSchema<QueryResult.Value<Unit>> = DatabaseFactory.Schema,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) {
    private val staging = stagingPath(files.databasePath).toPath()
    private val marker = markerPath(files.databasePath).toPath()

    /** Restores the backup file [bytes]. The app restarts afterwards, and also if the swap itself fails. */
    suspend fun restore(bytes: ByteArray): RestoreResult {
        val settings = when (val prepared = prepare(bytes)) {
            is Prepared.Ready -> prepared.settings
            is Prepared.Refused -> {
                SqliteFiles.delete(fileSystem, staging)
                return prepared.result
            }
        }
        // Past this point the restore runs to the end even if its caller goes away.
        withContext(NonCancellable) {
            SqliteFiles.writeDurably(fileSystem, marker, MARKER_TEXT)
            try {
                files.close()
                files.swap(staging.toString())
                finish(settings)
                files.reopen()
            } finally {
                // On success the restored data and settings load fresh; on a failure the launch check settles it.
                restarter.restart()
            }
        }
        return RestoreResult.Restored
    }

    /**
     * Settles a restore the process didn't live through (SC-007). Call it at launch, before the database opens; it
     * only reads one file name when nothing was in progress.
     */
    suspend fun recover(): RestoreRecovery = when {
        !fileSystem.exists(marker) -> {
            SqliteFiles.delete(fileSystem, staging)
            RestoreRecovery.NONE
        }
        fileSystem.exists(staging) -> {
            // The copy wasn't renamed, so the live database is the old one. The marker goes first: a crash between
            // the two deletes then leaves only a stray copy, never a marker that claims a swap.
            fileSystem.delete(marker)
            SqliteFiles.delete(fileSystem, staging)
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

    private fun prepare(bytes: ByteArray): Prepared {
        SqliteFiles.delete(fileSystem, staging)
        val driver = if (SqliteFiles.hasSqliteHeader(bytes)) {
            fileSystem.write(staging) { write(bytes) }
            openStaging()
        } else {
            null
        }
        if (driver == null) return Prepared.Refused(RestoreResult.NotABackup)
        try {
            return prepare(driver)
        } finally {
            driver.close()
        }
    }

    private fun prepare(driver: SqlDriver): Prepared {
        val version = schemaVersionOf(driver)
        val refusal = when {
            version == null -> RestoreResult.NotABackup
            version > schema.version -> RestoreResult.NewerVersion(version, schema.version)
            version < schema.version -> migrate(driver, version)
            else -> null
        }
        return if (refusal != null) Prepared.Refused(refusal) else readyCopy(driver)
    }

    @Suppress("SwallowedException") // The file is untrusted input: any failure to open it means it isn't a backup.
    private fun openStaging(): SqlDriver? = try {
        files.open(staging.toString())
    } catch (ignored: Exception) {
        null
    }

    /** The file's schema version, or null when it isn't an IronIndex database. */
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
        RestoreResult.MigrationFailed(failure.message ?: failure::class.simpleName.orEmpty())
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
            Recompute(database, Transactions(database)).all()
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
        /** Every IronIndex database has these (Detail §13.2); table names compare lower-cased. */
        private val CORE_TABLES = listOf("category", "exercise", "training_log")

        private const val MARKER_TEXT = "An IronIndex restore is swapping in a backup. See RestoreService.recover.\n"

        /** The copy being prepared: next to the live database, so the swap is a rename on the same storage. */
        fun stagingPath(databasePath: String): String = "$databasePath.restore"

        /** Present only while a prepared copy is being swapped in and finished. */
        fun markerPath(databasePath: String): String = "$databasePath.restoring"
    }
}
