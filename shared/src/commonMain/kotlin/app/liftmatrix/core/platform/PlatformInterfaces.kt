package app.liftmatrix.core.platform

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// Platform-specific effects behind interfaces (contracts/platform-interfaces.md, Constitution: Technology & Platform
// Constraints). Android implements them in androidApp/.../platform; iOS will implement the same set. Signatures are
// indicative: names and responsibilities are the contract. Every interface has a fake in commonTest.

/** Current instant, local date and time zone. Domain code never reads the system clock directly (research R6). */
interface Clock {
    fun now(): Instant
    fun timeZone(): TimeZone
    fun today(): LocalDate = now().toLocalDateTime(timeZone()).date
}

/**
 * Display name for a seeded row. In v1 this is the stored English `name`; a later release may resolve `builtinKey`
 * to a translation, falling back to the stored name (FR-020b, research R11). User rows have no key.
 */
interface NameResolver {
    fun categoryName(name: String, builtinKey: String?): String
    fun exerciseName(name: String, builtinKey: String?): String
    fun measurementName(name: String, builtinKey: String?): String
}

/**
 * Locale-aware number entry and display (FR-092). Storage never uses it: it always uses `.`. The CSV export reads only
 * [decimalSeparator], to pick its cell separator and decimal mark (contracts/csv-export.md).
 */
interface NumberFormatter {
    /** The locale's decimal separator, accepted on entry alongside `.`. */
    val decimalSeparator: Char

    /** A non-negative decimal as typed, or null when it isn't one. */
    fun parse(text: String): Double?

    /**
     * Display text in the locale's format with no grouping separators: at least [minDecimals] and at most
     * [maxDecimals] decimals, trailing zeros beyond [minDecimals] dropped.
     */
    fun format(value: Double, maxDecimals: Int = 2, minDecimals: Int = 0): String
}

/** Rest-timer presence while it runs, and the finish alert (Detail §4.5, research R8). */
interface TimerHost {
    /** Starts the foreground countdown for [exerciseId]; tapping the notification opens that exercise. */
    fun start(exerciseId: Long, totalSeconds: Int)
    fun update(remainingSeconds: Int)
    fun stop()

    /** Finish alert: beep at [volume] (0..1) when [sound], vibration pattern 0/1500/1000/1500 ms when [vibrate]. */
    fun alert(sound: Boolean, volume: Float, vibrate: Boolean)
}

/** Ongoing workout chronometer notification (Detail §4.6). */
interface WorkoutTimerNotifier {
    fun show(startEpochMillis: Long)
    fun clear()
}

/** Automatic Drive backup scheduling: unique, network-constrained, replaces pending work (Detail §13.3). */
interface BackupScheduler {
    fun enqueue()
    fun cancel()
}

/** A file the app wrote to its private export folder. */
data class ExportFile(val path: String, val name: String, val mimeType: String)

/** Files that leave or enter the app (research R9). */
interface FileGateway {
    /** Empties the private export folder, then writes [bytes] there as [name]. Only the newest file is kept. */
    suspend fun writeExport(name: String, mimeType: String, bytes: ByteArray): ExportFile

    /** A URI other apps can read, for the share sheet. */
    fun shareUri(file: ExportFile): String

    /** Contents of a document the user picked (restore). */
    suspend fun readDocument(uri: String): ByteArray

    /** The name a picked document shows in the file picker, for the restore confirmation; null when unknown. */
    suspend fun documentName(uri: String): String?

    /** Writes [file] to a document the user picked (save backup, save export). */
    suspend fun saveDocument(uri: String, file: ExportFile)
}

/**
 * The live database file, for backup and restore (Detail §13, contracts/backup-file.md). The backup and restore steps
 * themselves are shared code (`core/backup`); only these effects are platform code.
 */
interface DatabaseFiles {
    /** Absolute path of the live database. SQLite keeps its side files next to it: `-wal`, `-shm`, `-journal`. */
    val databasePath: String

    /** `PRAGMA wal_checkpoint(TRUNCATE)` on the live database, so its main file holds every committed write. */
    fun checkpoint()

    /**
     * Runs [block] inside a transaction on the live database that holds its write lock: other writes wait until
     * [block] returns, and no checkpoint can change the main file meanwhile.
     */
    fun <T> withWritesBlocked(block: () -> T): T

    /** Closes the live database. Nothing may read or write it until [reopen]. */
    fun close()
    fun reopen()

    /**
     * Replaces the closed live database with [replacementPath] by one atomic rename on the same file system. The old
     * `-wal`, `-shm` and `-journal` files are deleted first, so none of them is ever applied to the new file.
     */
    fun swap(replacementPath: String)

    /**
     * Opens another database file (a backup copy) exactly as it is: nothing is created, migrated or seeded, and no
     * Android `android_metadata` table is added. The caller closes it.
     */
    fun open(path: String): SqlDriver

    /**
     * Creates a new database file at [path] (it must not exist) by running [schema] once, exactly as given: pass an
     * unseeded schema for empty tables. Foreign keys are off and the journal is a rollback journal until the caller
     * changes them. Used for the copy a FitNotes backup is converted into (Detail §13.5). The caller closes it.
     */
    fun create(path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver
}

/** Outcome of asking for Drive access. */
sealed interface Authorization {
    data class Granted(val email: String?) : Authorization
    data object Cancelled : Authorization
    data class Failed(val message: String) : Authorization
}

/** Google authorisation for the `drive.file` and `drive.appdata` scopes plus the email (research R10). */
interface GoogleAuthorizer {
    suspend fun authorize(forceAccountChooser: Boolean): Authorization
    suspend fun accountEmail(): String?
    suspend fun signOut()
}

/** A backup in the Drive app-data folder. */
data class DriveFile(val id: String, val name: String, val createdEpochMillis: Long, val sizeBytes: Long)

/** Drive REST v3 in the `appDataFolder` space (contracts/drive-backup.md). */
interface DriveStore {
    suspend fun list(): List<DriveFile>
    suspend fun upload(name: String, localPath: String): DriveFile
    suspend fun download(id: String, localPath: String)
    suspend fun delete(id: String)
}

/** Restarts the app after a restore or a theme change (Detail §13.2, §14.1). */
interface AppRestarter {
    fun restart()
}

/** Notification permission state, and the way to fix it (Detail §4.5). */
interface PermissionGate {
    fun notificationsAllowed(): Boolean
    fun openNotificationSettings()
}
