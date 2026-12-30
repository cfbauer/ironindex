package app.liftmatrix.android.backup

import android.app.ActivityManager
import android.content.Context
import android.os.Bundle
import android.os.DeadObjectException
import android.os.SystemClock
import androidx.core.os.bundleOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.android.platform.ReopenableDriver
import app.liftmatrix.android.testing.FitNotesFiles
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.ProcessKillProvider
import app.liftmatrix.android.testing.ProcessKillProvider.Step
import app.liftmatrix.android.testing.ProcessKillState
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.DatabaseFiles
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import java.io.File

/**
 * SC-007 with real process deaths (T191): the app is killed with SIGKILL at each step of a restore (after
 * validation, after the marker, after the swap, after the preferences, before the marker goes), while making a backup,
 * and in the middle of *Add workouts*; then it is launched again. The relaunched app holds either the complete old data
 * or the complete restored data, each with its own settings and never a mix, and no staging copy, marker or partial
 * backup file is left.
 *
 * Instrumented tests run inside the app's process, which can't kill itself and go on testing, so the work runs in the
 * debug build's `:processkill` process ([ProcessKillProvider]), which dies at the step. The relaunch is a new
 * `:processkill` process: its launch runs the app's own check for interrupted work before reporting what it holds.
 * This process closes its own connection to the database meanwhile, so a swap never leaves it on the old file.
 */
@RunWith(AndroidJUnit4::class)
class ProcessKillTest {
    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val live: ReopenableDriver = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private val database = koin.get<DatabaseFiles>().databasePath
    private val documents = File(context.filesDir, "process-kill-documents")
    private val victim = Victim(context)

    @Before
    fun setUp() {
        victim.exit()
        live.reopen()
        FreshInstall.reset()
        documents.deleteRecursively()
        documents.mkdirs()
    }

    @After
    fun tearDown() {
        victim.exit()
        live.reopen()
    }

    // --- Replace all data -------------------------------------------------------------------------------------------

    @Test
    fun aRestoreKilledAfterValidationKeepsTheOldData() =
        restoreKilledAt(Step.BEFORE_MARKER, restored = false, leftBehind = listOf(staging))

    @Test
    fun aRestoreKilledAfterTheMarkerIsRolledBack() =
        restoreKilledAt(Step.BEFORE_SWAP, restored = false, leftBehind = listOf(staging, marker))

    @Test
    fun aRestoreKilledAfterTheSwapIsFinished() =
        restoreKilledAt(Step.AFTER_SWAP, restored = true, leftBehind = listOf(marker))

    @Test
    fun aRestoreKilledAfterThePreferencesIsFinished() =
        restoreKilledAt(Step.AFTER_PREFERENCES, restored = true, leftBehind = listOf(marker))

    @Test
    fun aRestoreKilledBeforeTheMarkerIsDeletedIsFinished() =
        restoreKilledAt(Step.BEFORE_MARKER_DELETE, restored = true, leftBehind = listOf(marker))

    /** The backup's data and settings, then other data and settings, then the restore killed at [step]. */
    private fun restoreKilledAt(step: Step, restored: Boolean, leftBehind: List<String>) {
        val heavy = log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(BENCH, today, SetValues(90.0, 5))
        comments.saveSetComment(heavy, "Paused")
        runBlocking {
            preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
            preferences.set(PrefKeys.REST_TIMER_SECONDS, 95L)
        }
        koin.get<Recompute>().all() // Records as a restore recalculates them, so the rows compare equal.
        val atBackup = State(rows(), restoredSettings())
        val backup = backupFile()

        log.insert(SQUAT, today, SetValues(140.0, 3))
        comments.saveWorkoutComment(today, "Changed my mind")
        runBlocking {
            preferences.set(PrefKeys.KEEP_SCREEN_ON, false)
            preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
        }
        val old = State(rows(), settings())
        assertNotEquals(atBackup.rows, old.rows)
        assertNotEquals(atBackup.settings, old.settings)

        val relaunched = victim.killedDuring(ProcessKillProvider.RESTORE, step, backup, leftBehind)

        val expected = if (restored) atBackup else old
        assertEquals("rows after a kill at $step", expected.rows, relaunched.state.rows)
        assertEquals("settings after a kill at $step", expected.settings, relaunched.state.settings)
        assertNothingLeft(relaunched)
    }

    // --- Backup -----------------------------------------------------------------------------------------------------

    @Test
    fun aBackupKilledPartWayThroughItsCopyLeavesNoPartialFile() = backupKilledAt(Step.MID_COPY)

    @Test
    fun aBackupKilledWithItsCopyCompleteLeavesNoFile() = backupKilledAt(Step.AFTER_COPY)

    private fun backupKilledAt(step: Step) {
        log.insert(BENCH, today, SetValues(100.0, 5))
        runBlocking { preferences.set(PrefKeys.KEEP_SCREEN_ON, true) }
        val old = State(rows(), settings())

        val relaunched = victim.killedDuring(ProcessKillProvider.BACKUP, step, leftBehind = listOf(backupCopy))

        assertEquals(old, relaunched.state)
        assertNothingLeft(relaunched)
    }

    // --- Add workouts -----------------------------------------------------------------------------------------------

    /** Mid-merge: the transaction on the live database never commits, so the relaunch shows the data unchanged. */
    @Test
    fun addWorkoutsKilledMidMergeAddsNothing() {
        val lastWeek = today.minus(DatePeriod(days = 7))
        val fromBackup = (1..MERGED_SETS).map { log.insert(BENCH, lastWeek, SetValues(80.0 + it, 5)) }
        val backup = backupFile()
        fromBackup.forEach { log.delete(it) }
        log.insert(SQUAT, today, SetValues(140.0, 3))
        val old = State(rows(), settings())

        val relaunched = victim.killedDuring(ProcessKillProvider.ADD, Step.MID_MERGE, backup, listOf(staging))

        assertEquals(old, relaunched.state)
        assertNothingLeft(relaunched)
    }

    /** Between the conversion's two file steps only the converted copy exists; the launch check still finds it. */
    @Test
    fun aFitNotesAddKilledAsItsConversionIsMovedInLeavesNoCopy() {
        log.insert(SQUAT, today, SetValues(140.0, 3))
        val old = State(rows(), settings())
        val fitNotes = FitNotesFiles.write(File(documents, "FitNotes_Backup.fitnotes"))

        val relaunched = victim.killedDuring(
            ProcessKillProvider.ADD,
            Step.CONVERSION_HANDOVER,
            fitNotes,
            leftBehind = listOf(conversion),
            gone = listOf(staging),
        )

        assertEquals(old, relaunched.state)
        assertNothingLeft(relaunched)
    }

    // --- Helpers ----------------------------------------------------------------------------------------------------

    private val staging get() = RestoreService.stagingPath(database)
    private val marker get() = RestoreService.markerPath(database)
    private val conversion get() = RestoreService.conversionPath(database)
    private val backupCopy get() = BackupCreator.workingCopyPath(database)

    private fun rows(): List<String> = ProcessKillState.rows(koin.get<SqlDriver>())

    private fun settings(): List<String> = ProcessKillState.settings(runBlocking { preferences.snapshot() })

    /** Today's settings as a restore of them leaves them: the same, with first-run tutorials and hints shown. */
    private fun restoredSettings(): List<String> {
        val shown = PrefKeys.shownValues.map { (key, value) -> key.name to value }
        return ProcessKillState.settings(runBlocking { preferences.snapshot() } + shown)
    }

    private fun backupFile(): File = File(documents, "LiftMatrix_Backup.liftmatrix").apply {
        writeBytes(runBlocking { koin.get<BackupCreator>().create(includeTimestamp = false) }.bytes)
    }

    /** No staging copy, marker, converted copy or backup working copy, nor any SQLite side file of one. */
    private fun assertNothingLeft(relaunched: Relaunched) {
        val name = File(database).name
        val left = relaunched.files.filter { file -> LEFTOVER_SUFFIXES.any { file.startsWith("$name$it") } }
        assertEquals("files left in the database folder", emptyList<String>(), left)
    }

    private data class State(val rows: List<String>, val settings: List<String>)

    private class Relaunched(val state: State, val files: List<String>)

    /** The `:processkill` process: started by a call, killed at a step, started again to report. */
    private inner class Victim(private val context: Context) {
        private val authority = ProcessKillProvider.authority(context.packageName)
        private val processName = "${context.packageName}:processkill"

        /**
         * Runs [method] (on [file]) in a new process killed at [step], checks the kill left [leftBehind] and not
         * [gone] (so the step was reached with work to clean up), then relaunches and reports.
         */
        fun killedDuring(
            method: String,
            step: Step,
            file: File? = null,
            leftBehind: List<String> = emptyList(),
            gone: List<String> = emptyList(),
        ): Relaunched {
            live.closeLive()
            val outcome = runCatching { call(method, file?.path, bundleOf(ProcessKillProvider.KILL_AT to step.name)) }
            assertTrue("$method never reached $step: $outcome", outcome.exceptionOrNull() is DeadObjectException)
            awaitGone()
            leftBehind.forEach { assertTrue("the kill at $step left $it", File(it).exists()) }
            gone.forEach { assertTrue("the kill at $step came after $it was deleted", !File(it).exists()) }

            val report = call(ProcessKillProvider.REPORT)
            exit()
            return Relaunched(
                State(
                    report.getStringArrayList(ProcessKillProvider.ROWS).orEmpty(),
                    report.getStringArrayList(ProcessKillProvider.SETTINGS).orEmpty(),
                ),
                report.getStringArrayList(ProcessKillProvider.FILES).orEmpty(),
            )
        }

        fun exit() {
            if (!running()) return
            runCatching { call(ProcessKillProvider.EXIT) }
            awaitGone()
        }

        /** Calls the provider through an unstable reference: its process dying doesn't take this one with it. */
        private fun call(method: String, arg: String? = null, extras: Bundle? = null): Bundle {
            val client = checkNotNull(context.contentResolver.acquireUnstableContentProviderClient(authority)) {
                "No provider $authority: is this the debug build?"
            }
            try {
                return client.call(method, arg, extras) ?: Bundle.EMPTY
            } finally {
                client.close()
            }
        }

        private fun running(): Boolean {
            val activities = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            return activities.runningAppProcesses.orEmpty().any { it.processName == processName }
        }

        private fun awaitGone() {
            val deadline = SystemClock.uptimeMillis() + PROCESS_TIMEOUT
            while (running() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(POLL_MS)
            check(!running()) { "$processName is still running" }
        }
    }

    private companion object {
        const val BENCH = 37L
        const val SQUAT = 65L
        const val MERGED_SETS = 5
        const val PROCESS_TIMEOUT = 10_000L
        const val POLL_MS = 50L

        /** After the live database's name: the staging copy, marker and converted copy, and the backup working copy. */
        val LEFTOVER_SUFFIXES = listOf(".restore", ".backup")
    }
}
