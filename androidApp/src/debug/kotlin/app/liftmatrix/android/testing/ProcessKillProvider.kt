package app.liftmatrix.android.testing

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.Identification
import app.liftmatrix.core.backup.MergeImporter
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.di.DataStores
import app.liftmatrix.core.platform.AppRestarter
import app.liftmatrix.core.platform.DatabaseFiles
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.FileHandle
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.ForwardingSink
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import okio.Source
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Debug builds only (T191, SC-007): ProcessKillTest runs restore, backup and *Add workouts* here, in the `:processkill`
 * process, and this process kills itself with SIGKILL at a named [Step], as the system would kill the app: no
 * `finally` block, no clean-up. The next call starts a new process, whose launch runs the app's real check for an
 * interrupted restore ([app.liftmatrix.android.LiftMatrixApplication]); [REPORT] then says what the app holds.
 *
 * Methods ([call]): [RESTORE], [ADD] and [BACKUP] take the step to die at in [KILL_AT] and, for the first two, the
 * file's path as the argument; one returns normally only when it never reached that step. [REPORT] returns every
 * table's rows ([ProcessKillState.rows]), the settings ([ProcessKillState.settings]) and the database folder's file
 * names. [EXIT] ends the process, so the next call starts fresh.
 */
class ProcessKillProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        awaitApplicationOnCreate()
        val koin = GlobalContext.get()
        val kill = KillSwitch(extras?.getString(KILL_AT)?.let(Step::valueOf))
        when (method) {
            RESTORE -> runBlocking {
                val service = restoreService(koin, kill)
                val file = File(checkNotNull(arg))
                check(service.identify(file.readBytes(), file.name) is Identification.Identified)
                service.replace()
            }
            ADD -> runBlocking {
                val service = restoreService(koin, kill, mergeKilledAfterWrites = MERGE_WRITES_BEFORE_KILL)
                val file = File(checkNotNull(arg))
                check(service.identify(file.readBytes(), file.name) is Identification.Identified)
                service.add()
            }
            BACKUP -> runBlocking {
                BackupCreator(koin.get(), koin.get(), koin.get(), KillingFileSystem(koin, kill)).create(false)
            }
            REPORT -> return report(koin)
            EXIT -> kill.now()
            else -> error("Unknown method $method")
        }
        return Bundle()
    }

    private fun restoreService(koin: Koin, kill: KillSwitch, mergeKilledAfterWrites: Int? = null): RestoreService {
        val merger = mergeKilledAfterWrites?.let { writes ->
            val database = DatabaseFactory.open(KillingDriver(koin.get(), kill, writes))
            MergeImporter(database, Transactions(database))
        } ?: koin.get()
        return RestoreService(
            files = KillingDatabaseFiles(koin.get(), kill),
            preferences = PreferenceStore(KillingDataStore(koin.get(DataStores.SETTINGS), kill)),
            timer = koin.get(),
            timerNotifier = koin.get(),
            restarter = NoRestart,
            merger = merger,
            fileSystem = KillingFileSystem(koin, kill),
        )
    }

    private fun report(koin: Koin): Bundle = runBlocking {
        val folder = File(koin.get<DatabaseFiles>().databasePath).parentFile
        Bundle().apply {
            putStringArrayList(ROWS, ArrayList(ProcessKillState.rows(koin.get())))
            putStringArrayList(SETTINGS, ArrayList(ProcessKillState.settings(koin.get<PreferenceStore>().snapshot())))
            putStringArrayList(FILES, ArrayList(folder?.list().orEmpty().sorted()))
        }
    }

    /**
     * A provider is installed, and its calls can arrive on a binder thread, before `Application.onCreate` has run on
     * the main thread. Both are one main-thread message, so a message posted now runs once launch has finished.
     */
    private fun awaitApplicationOnCreate() {
        val launched = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post { launched.countDown() }
        check(launched.await(LAUNCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "The app didn't finish launching" }
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?): Int = 0

    /** Where a restore, backup or *Add workouts* dies: one step each (ProcessKillTest names what each tests). */
    enum class Step {
        /** Restore: the copy is prepared and validated; the recovery marker isn't written yet. */
        BEFORE_MARKER,

        /** Restore: the marker is written; the live database is about to close and be swapped. */
        BEFORE_SWAP,

        /** Restore: the copy has been renamed over the live database. */
        AFTER_SWAP,

        /** Restore: the backup's preferences are written. */
        AFTER_PREFERENCES,

        /** Restore: everything is done but deleting the marker. */
        BEFORE_MARKER_DELETE,

        /** Backup: the working copy is part-written. */
        MID_COPY,

        /** Backup: the working copy is complete, with its settings, and about to be read. */
        AFTER_COPY,

        /** *Add workouts*: part-way through the merge transaction on the live database. */
        MID_MERGE,

        /** *Add workouts* of a FitNotes file: the staging copy is deleted, the converted copy not yet moved in. */
        CONVERSION_HANDOVER,
    }

    private class KillSwitch(private val at: Step?) {
        fun step(step: Step) {
            if (step == at) now()
        }

        fun now(): Nothing {
            Process.killProcess(Process.myPid())
            Thread.sleep(Long.MAX_VALUE) // SIGKILL ends the process before this returns.
            error("Not killed")
        }
    }

    /** The restore, conversion and backup files, with a kill on the step each change is. */
    private class KillingFileSystem(
        koin: Koin,
        private val kill: KillSwitch,
    ) : ForwardingFileSystem(FileSystem.SYSTEM) {
        private val database = koin.get<DatabaseFiles>().databasePath
        private val marker = RestoreService.markerPath(database).toPath()
        private val conversion = RestoreService.conversionPath(database).toPath()
        private val backupCopy = BackupCreator.workingCopyPath(database).toPath()

        override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
            if (file == marker) kill.step(Step.BEFORE_MARKER)
            return super.openReadWrite(file, mustCreate, mustExist)
        }

        override fun delete(path: Path, mustExist: Boolean) {
            if (path == marker) kill.step(Step.BEFORE_MARKER_DELETE)
            super.delete(path, mustExist)
        }

        override fun atomicMove(source: Path, target: Path) {
            if (source == conversion) kill.step(Step.CONVERSION_HANDOVER)
            super.atomicMove(source, target)
        }

        override fun source(file: Path): Source {
            if (file == backupCopy) kill.step(Step.AFTER_COPY)
            return super.source(file)
        }

        override fun sink(file: Path, mustCreate: Boolean): Sink {
            val sink = super.sink(file, mustCreate)
            if (file != backupCopy) return sink
            return object : ForwardingSink(sink) {
                override fun write(source: Buffer, byteCount: Long) {
                    super.write(source, byteCount) // The first bytes are in the file: it is part-written.
                    kill.step(Step.MID_COPY)
                }
            }
        }
    }

    private class KillingDatabaseFiles(
        private val files: DatabaseFiles,
        private val kill: KillSwitch,
    ) : DatabaseFiles by files {
        override fun close() {
            kill.step(Step.BEFORE_SWAP)
            files.close()
        }

        override fun swap(replacementPath: String) {
            files.swap(replacementPath)
            kill.step(Step.AFTER_SWAP)
        }
    }

    private class KillingDataStore(
        private val store: DataStore<Preferences>,
        private val kill: KillSwitch,
    ) : DataStore<Preferences> by store {
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            store.updateData(transform).also { kill.step(Step.AFTER_PREFERENCES) }
    }

    /** The live database, killed after [writes] statements inside a transaction: the middle of the merge. */
    private class KillingDriver(
        private val driver: SqlDriver,
        private val kill: KillSwitch,
        private val writes: Int,
    ) : SqlDriver by driver {
        private var written = 0

        override fun execute(
            identifier: Int?,
            sql: String,
            parameters: Int,
            binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<Long> = driver.execute(identifier, sql, parameters, binders).also {
            if (driver.currentTransaction() != null && ++written >= writes) kill.step(Step.MID_MERGE)
        }

        override fun <R> executeQuery(
            identifier: Int?,
            sql: String,
            mapper: (SqlCursor) -> QueryResult<R>,
            parameters: Int,
            binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<R> = driver.executeQuery(identifier, sql, mapper, parameters, binders)

        override fun newTransaction(): QueryResult<Transacter.Transaction> = driver.newTransaction()
    }

    /** A finished restore would restart the app; here the test reads the result instead. */
    private object NoRestart : AppRestarter {
        override fun restart() = Unit
    }

    companion object {
        const val RESTORE = "restore"
        const val ADD = "add"
        const val BACKUP = "backup"
        const val REPORT = "report"
        const val EXIT = "exit"
        const val KILL_AT = "killAt"
        const val ROWS = "rows"
        const val SETTINGS = "settings"
        const val FILES = "files"

        /** Enough of the merge's statements to be in the middle of it, with more to come. */
        private const val MERGE_WRITES_BEFORE_KILL = 3
        private const val LAUNCH_TIMEOUT_SECONDS = 30L

        fun authority(packageName: String): String = "$packageName.processkill"
    }
}

/** The app's data as text, for comparing what the killed process left with what the test expects. */
object ProcessKillState {
    /** Every table's rows as SQL literals, by table and rowid, as `table: 'a',1,…`. */
    fun rows(driver: SqlDriver): List<String> =
        strings(driver, "SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").flatMap { table ->
            val columns = strings(driver, "SELECT name FROM pragma_table_info('$table') ORDER BY cid")
            val row = columns.joinToString(" || ',' || ") { "quote(\"$it\")" }
            strings(driver, "SELECT $row FROM \"$table\" ORDER BY rowid").map { "$table: $it" }
        }

    /** Each setting as `key=value`, sorted. */
    fun settings(snapshot: Map<String, Any?>): List<String> = snapshot.map { (key, value) -> "$key=$value" }.sorted()

    private fun strings(driver: SqlDriver, sql: String): List<String> = driver.executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val rows = mutableListOf<String>()
            while (cursor.next().value) rows += cursor.getString(0).orEmpty()
            QueryResult.Value(rows)
        },
        parameters = 0,
    ).value
}
