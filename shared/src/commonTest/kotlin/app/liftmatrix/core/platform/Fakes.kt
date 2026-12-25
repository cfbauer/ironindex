package app.liftmatrix.core.platform

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.createNewTestDriver
import app.liftmatrix.core.db.openLiveTestDriver
import app.liftmatrix.core.db.openRawTestDriver
import app.liftmatrix.core.domain.units.Units
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.time.Duration
import kotlin.time.Instant

// One fake per platform interface (contracts/platform-interfaces.md, Rules), so domain tests never need a device.
// Each fake records what it was asked to do and lets the test steer the answers.

class FakeClock(
    var instant: Instant = LocalDateTime(2026, 11, 28, 9, 0).toInstant(TimeZone.UTC),
    var zone: TimeZone = TimeZone.UTC,
) : Clock {
    override fun now(): Instant = instant
    override fun timeZone(): TimeZone = zone

    fun advance(by: Duration) {
        instant += by
    }
}

/** v1 behaviour: always the stored name. */
class FakeNameResolver : NameResolver {
    override fun categoryName(name: String, builtinKey: String?): String = name
    override fun exerciseName(name: String, builtinKey: String?): String = name
    override fun measurementName(name: String, builtinKey: String?): String = name
}

class FakeNumberFormatter(override val decimalSeparator: Char = '.') : NumberFormatter {
    override fun parse(text: String): Double? = Units.parseDecimal(text, decimalSeparator)

    override fun format(value: Double, maxDecimals: Int, minDecimals: Int): String {
        val plain = Units.formatForStorage(value)
        val decimals = plain.substringAfter('.', "").length
        val padded = when {
            decimals >= minDecimals -> plain
            decimals == 0 -> plain + "." + "0".repeat(minDecimals)
            else -> plain + "0".repeat(minDecimals - decimals)
        }
        return padded.replace('.', decimalSeparator)
    }
}

class FakeTimerHost : TimerHost {
    var runningExerciseId: Long? = null
    val updates = mutableListOf<Int>()
    val alerts = mutableListOf<Triple<Boolean, Float, Boolean>>()
    var stops = 0

    override fun start(exerciseId: Long, totalSeconds: Int) {
        runningExerciseId = exerciseId
        updates += totalSeconds
    }

    override fun update(remainingSeconds: Int) {
        updates += remainingSeconds
    }

    override fun stop() {
        runningExerciseId = null
        stops++
    }

    override fun alert(sound: Boolean, volume: Float, vibrate: Boolean) {
        alerts += Triple(sound, volume, vibrate)
    }
}

class FakeWorkoutTimerNotifier : WorkoutTimerNotifier {
    var shownSince: Long? = null

    override fun show(startEpochMillis: Long) {
        shownSince = startEpochMillis
    }

    override fun clear() {
        shownSince = null
    }
}

class FakeBackupScheduler : BackupScheduler {
    var enqueued = 0
    var cancelled = 0

    override fun enqueue() {
        enqueued++
    }

    override fun cancel() {
        cancelled++
    }
}

class FakeFileGateway : FileGateway {
    val exports = mutableMapOf<String, ByteArray>()
    val documents = mutableMapOf<String, ByteArray>()

    override suspend fun writeExport(name: String, mimeType: String, bytes: ByteArray): ExportFile {
        exports.clear()
        exports[name] = bytes
        return ExportFile("export/$name", name, mimeType)
    }

    override fun shareUri(file: ExportFile): String = "content://fake/${file.name}"

    override suspend fun readDocument(uri: String): ByteArray =
        documents[uri] ?: throw IllegalArgumentException("No document at $uri")

    override suspend fun documentName(uri: String): String? = uri.substringAfterLast('/').takeIf { uri in documents }

    override suspend fun saveDocument(uri: String, file: ExportFile) {
        documents[uri] = exports.getValue(file.name)
    }
}

/** Where [FakeDatabaseFiles.swap] stops, as if the process died there. */
enum class SwapCrash { BEFORE_RENAME, AFTER_RENAME }

/** Thrown by [FakeDatabaseFiles.swap] to stand in for the process dying mid-restore. */
class SimulatedCrash(at: SwapCrash) : RuntimeException("Simulated crash $at")

/**
 * A live database in a real file (sqlite-jdbc, WAL journaling), so backup and restore run against real SQLite files.
 * Set [crashAt] to make [swap] stop just before or just after the rename.
 */
class FakeDatabaseFiles(
    override val databasePath: String,
    private val schema: SqlSchema<QueryResult.Value<Unit>> = DatabaseFactory.Schema,
) : DatabaseFiles {
    var driver: SqlDriver = openLiveTestDriver(databasePath, schema)
        private set
    var isOpen: Boolean = true
        private set
    var crashAt: SwapCrash? = null

    /** When set, the next [create] fails with this message (a full disk, say). */
    var createFailure: String? = null
    val calls = mutableListOf<String>()

    override fun checkpoint() {
        check(isOpen) { "The live database is closed" }
        calls += "checkpoint"
        driver.executeQuery(null, "PRAGMA wal_checkpoint(TRUNCATE)", { QueryResult.Value(it.next().value) }, 0)
    }

    override fun <T> withWritesBlocked(block: () -> T): T {
        check(isOpen) { "The live database is closed" }
        calls += "withWritesBlocked"
        return object : TransacterImpl(driver) {}.transactionWithResult {
            // sqlite-jdbc begins DEFERRED, so this read starts the snapshot; while it lasts no checkpoint can change
            // the main file. The Android driver begins IMMEDIATE, which also makes other writers wait.
            driver.executeQuery(null, "SELECT count(*) FROM sqlite_master", { QueryResult.Value(it.next().value) }, 0)
            block()
        }
    }

    override fun close() {
        calls += "close"
        driver.close()
        isOpen = false
    }

    override fun reopen() {
        calls += "reopen"
        driver = openLiveTestDriver(databasePath, schema)
        isOpen = true
    }

    override fun swap(replacementPath: String) {
        check(!isOpen) { "Swap needs the live database closed" }
        calls += "swap"
        if (crashAt == SwapCrash.BEFORE_RENAME) throw SimulatedCrash(SwapCrash.BEFORE_RENAME)
        listOf("-wal", "-shm", "-journal").forEach { FileSystem.SYSTEM.delete("$databasePath$it".toPath()) }
        FileSystem.SYSTEM.atomicMove(replacementPath.toPath(), databasePath.toPath())
        if (crashAt == SwapCrash.AFTER_RENAME) throw SimulatedCrash(SwapCrash.AFTER_RENAME)
    }

    override fun open(path: String): SqlDriver = openRawTestDriver(path)

    override fun create(path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver {
        calls += "create"
        createFailure?.let { message ->
            createFailure = null
            FileSystem.SYSTEM.write(path.toPath()) { writeUtf8("half-written") }
            throw okio.IOException(message)
        }
        return createNewTestDriver(path, schema)
    }
}

class FakeGoogleAuthorizer(var result: Authorization = Authorization.Granted("lifter@example.com")) : GoogleAuthorizer {
    var signedOut = false

    override suspend fun authorize(forceAccountChooser: Boolean): Authorization = result

    override suspend fun accountEmail(): String? = (result as? Authorization.Granted)?.email?.takeUnless { signedOut }

    override suspend fun signOut() {
        signedOut = true
    }
}

class FakeDriveStore : DriveStore {
    val files = mutableListOf<DriveFile>()
    private var nextId = 1

    override suspend fun list(): List<DriveFile> = files.sortedByDescending { it.createdEpochMillis }

    override suspend fun upload(name: String, localPath: String): DriveFile =
        DriveFile("drive-${nextId++}", name, createdEpochMillis = nextId.toLong(), sizeBytes = 0).also { files += it }

    override suspend fun download(id: String, localPath: String) {
        require(files.any { it.id == id }) { "No Drive file $id" }
    }

    override suspend fun delete(id: String) {
        files.removeAll { it.id == id }
    }
}

class FakeAppRestarter : AppRestarter {
    var restarts = 0

    override fun restart() {
        restarts++
    }
}

class FakePermissionGate(var allowed: Boolean = true) : PermissionGate {
    var settingsOpened = 0

    override fun notificationsAllowed(): Boolean = allowed

    override fun openNotificationSettings() {
        settingsOpened++
    }
}
