package app.ironindex.android.platform

import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.db.openDatabaseFile
import app.ironindex.core.platform.AppRestarter
import app.ironindex.core.platform.DatabaseFiles
import app.ironindex.core.platform.ExportFile
import app.ironindex.core.platform.FileGateway
import app.ironindex.core.platform.TimerHost
import app.ironindex.core.platform.WorkoutTimerNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.system.exitProcess

/**
 * The app's one SQLDelight driver for the live database, which a restore can close and reopen (Detail §13.2).
 *
 * While it is closed, every call waits for [reopen] instead of failing, so a screen that reads during the swap simply
 * reads the restored data a moment later. Query listeners are kept here rather than in the platform driver, so they
 * survive the reopen; after it, every listener is told its data changed.
 */
@Suppress("TooManyFunctions") // SqlDriver's members, plus closing and reopening the live database.
class ReopenableDriver(private val open: () -> SqlDriver) : SqlDriver {
    private val lock = ReentrantLock()
    private val reopened = lock.newCondition()
    private var current: SqlDriver? = open()
    private val listeners = linkedMapOf<String, MutableSet<Query.Listener>>()

    /** Closes the live database; calls wait until [reopen]. */
    fun closeLive() {
        lock.withLock {
            current?.close()
            current = null
        }
    }

    fun reopen() {
        lock.withLock {
            if (current != null) return
            current = open()
            reopened.signalAll()
        }
        val everyone = synchronized(listeners) { listeners.values.flatten().toSet() }
        everyone.forEach(Query.Listener::queryResultsChanged)
    }

    private fun driver(): SqlDriver = lock.withLock {
        var waitNanos = TimeUnit.MILLISECONDS.toNanos(MAX_WAIT_MS)
        while (current == null) {
            check(waitNanos > 0) { "The database stayed closed" }
            waitNanos = reopened.awaitNanos(waitNanos)
        }
        checkNotNull(current)
    }

    override fun <R> executeQuery(
        identifier: Int?,
        sql: String,
        mapper: (SqlCursor) -> QueryResult<R>,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = driver().executeQuery(identifier, sql, mapper, parameters, binders)

    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> = driver().execute(identifier, sql, parameters, binders)

    override fun newTransaction(): QueryResult<Transacter.Transaction> = driver().newTransaction()

    override fun currentTransaction(): Transacter.Transaction? = driver().currentTransaction()

    override fun addListener(vararg queryKeys: String, listener: Query.Listener) {
        synchronized(listeners) { queryKeys.forEach { listeners.getOrPut(it) { linkedSetOf() }.add(listener) } }
    }

    override fun removeListener(vararg queryKeys: String, listener: Query.Listener) {
        synchronized(listeners) { queryKeys.forEach { listeners[it]?.remove(listener) } }
    }

    override fun notifyListeners(vararg queryKeys: String) {
        val notify = synchronized(listeners) { queryKeys.flatMap { listeners[it].orEmpty() }.toSet() }
        notify.forEach(Query.Listener::queryResultsChanged)
    }

    override fun close() = closeLive()

    private companion object {
        /** Far longer than any restore swap; past it a call fails rather than hanging the app. */
        const val MAX_WAIT_MS = 60_000L
    }
}

/**
 * The live database file on Android (contracts/platform-interfaces.md): `databases/ironindex.db`, which Android
 * backup includes (research R14). [name] is only ever changed by tests.
 */
class AndroidDatabaseFiles(
    private val context: Context,
    private val live: ReopenableDriver,
    name: String = DatabaseFactory.DATABASE_NAME,
) : DatabaseFiles {
    override val databasePath: String = context.getDatabasePath(name).absolutePath

    override fun checkpoint() {
        // The row is read because Android only runs a query when its cursor first moves.
        live.executeQuery(null, "PRAGMA wal_checkpoint(TRUNCATE)", { QueryResult.Value(it.next().value) }, 0)
    }

    /** The Android driver begins transactions IMMEDIATE, so this holds the write lock: other writes wait. */
    override fun <T> withWritesBlocked(block: () -> T): T =
        object : TransacterImpl(live) {}.transactionWithResult { block() }

    override fun close() = live.closeLive()

    override fun reopen() = live.reopen()

    override fun swap(replacementPath: String) {
        SIDE_FILE_SUFFIXES.forEach { File("$databasePath$it").delete() }
        Files.move(File(replacementPath).toPath(), File(databasePath).toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    override fun open(path: String): SqlDriver = openDatabaseFile(context, path)

    private companion object {
        val SIDE_FILE_SUFFIXES = listOf("-wal", "-shm", "-journal")
    }
}

/**
 * Files in and out (research R9): exports and shares are written to the private `IronIndex/` folder in the cache
 * directory, which no Android backup includes (research R14), and handed out through the file provider; save and
 * restore go through Storage Access Framework documents the user picks.
 */
class AndroidFileGateway(private val context: Context) : FileGateway {
    private val folder = File(context.cacheDir, FOLDER)

    override suspend fun writeExport(name: String, mimeType: String, bytes: ByteArray): ExportFile =
        withContext(Dispatchers.IO) {
            folder.listFiles()?.forEach(File::deleteRecursively)
            folder.mkdirs()
            val file = File(folder, name)
            file.writeBytes(bytes)
            ExportFile(file.absolutePath, name, mimeType)
        }

    override fun shareUri(file: ExportFile): String =
        FileProvider.getUriForFile(context, authority(context), File(file.path)).toString()

    override suspend fun readDocument(uri: String): ByteArray = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri.toUri()) ?: throw IOException("Can't open $uri")
        stream.use { it.readCapped(MAX_DOCUMENT_BYTES) }
    }

    override suspend fun documentName(uri: String): String? = withContext(Dispatchers.IO) {
        val parsed = uri.toUri()
        val shown = context.contentResolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        shown ?: parsed.lastPathSegment
    }

    override suspend fun saveDocument(uri: String, file: ExportFile) {
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(uri.toUri(), "w")
                ?: throw IOException("Can't open $uri")
            out.use { stream -> File(file.path).inputStream().use { it.copyTo(stream) } }
        }
    }

    companion object {
        /** The private export and share folder in the cache directory (res/xml/file_paths.xml). */
        const val FOLDER = "IronIndex"

        /**
         * Larger than any real backup (ten years of training is about 15 MB) with room to spare, but small enough to
         * hold in memory; a bigger file is refused as unreadable rather than risking the app running out of memory.
         */
        const val MAX_DOCUMENT_BYTES = 64 * 1024 * 1024

        /** Matches the provider's authority in AndroidManifest.xml. */
        fun authority(context: Context): String = "${context.packageName}.fileprovider"
    }
}

/** Reads the whole stream, refusing one longer than [limit] bytes. */
private fun InputStream.readCapped(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var read = read(buffer)
    while (read >= 0) {
        if (out.size() + read > limit) throw IOException("The file is larger than $limit bytes")
        out.write(buffer, 0, read)
        read = read(buffer)
    }
    return out.toByteArray()
}

/**
 * Restarts the app after a restore (Detail §13.2): the launcher activity starts in a fresh task, then this process
 * ends, so the next process opens the restored database and settings from scratch.
 */
class TaskRestarter(private val context: Context) : AppRestarter {
    override fun restart() {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch?.component != null) context.startActivity(Intent.makeRestartActivityTask(launch.component))
        exitProcess(0)
    }
}

/** The workout timer notification arrives with the workout timer (T139); until then there is nothing to show. */
object NoWorkoutTimerNotifier : WorkoutTimerNotifier {
    override fun show(startEpochMillis: Long) = Unit

    override fun clear() = Unit
}

/** The rest timer's foreground service arrives with T138; until then the countdown has no notification or alert. */
object NoTimerHost : TimerHost {
    override fun start(exerciseId: Long, totalSeconds: Int) = Unit

    override fun update(remainingSeconds: Int) = Unit

    override fun stop() = Unit

    override fun alert(sound: Boolean, volume: Float, vibrate: Boolean) = Unit
}
