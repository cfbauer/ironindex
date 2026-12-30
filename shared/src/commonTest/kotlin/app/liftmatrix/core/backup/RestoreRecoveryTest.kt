package app.liftmatrix.core.backup

import app.liftmatrix.core.db.tableNames
import app.liftmatrix.core.platform.SimulatedCrash
import app.liftmatrix.core.platform.SwapCrash
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.RunningWorkoutTimer
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A restore the process didn't live through (T117, SC-007): on the next launch, before the database opens, it either
 * rolls back to the old database or finishes, never leaving a mix.
 */
class RestoreRecoveryTest {
    @Test
    fun withNoRestoreInProgressThereIsNothingToRecover() = runTest {
        val install = TestInstall(this)
        try {
            assertEquals(RestoreRecovery.NONE, install.restoreService().recover())
        } finally {
            install.folder.delete()
        }
    }

    @Test
    fun aCrashBeforeTheSwapRollsBackToTheOldDatabase() = runTest {
        val source = TestInstall(this)
        val target = TestInstall(this)
        try {
            BackupData.populate(source.files.driver)
            val backup = source.backupCreator().create(includeTimestamp = false)
            target.preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
            target.timer.start(RunningWorkoutTimer("2026-11-28", 1_000L))
            val before = target.liveBytes()

            target.files.crashAt = SwapCrash.BEFORE_RENAME
            assertFailsWith<SimulatedCrash> { target.restoreService().restore(backup.bytes) }
            target.files.crashAt = null

            assertEquals(RestoreRecovery.ROLLED_BACK, target.restoreService().recover())
            assertContentEquals(before, target.liveBytes())
            assertTrue(target.preferences.get(PrefKeys.KEEP_SCREEN_ON), "the old settings stay")
            assertEquals(RunningWorkoutTimer("2026-11-28", 1_000L), target.timer.current())
            assertEquals(emptyList(), target.strayFiles())
            assertEquals(RestoreRecovery.NONE, target.restoreService().recover(), "recovery runs once")
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    @Test
    fun aCrashAfterTheSwapFinishesTheRestore() = runTest {
        val source = TestInstall(this)
        val target = TestInstall(this)
        try {
            BackupData.populate(source.files.driver)
            BackupData.customise(source.preferences)
            val backup = source.backupCreator().create(includeTimestamp = false)
            target.preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
            target.timer.start(RunningWorkoutTimer("2026-11-28", 1_000L))
            target.timerNotifier.show(1_000L)

            target.files.crashAt = SwapCrash.AFTER_RENAME
            assertFailsWith<SimulatedCrash> { target.restoreService().restore(backup.bytes) }
            target.files.crashAt = null

            assertEquals(RestoreRecovery.FINISHED, target.restoreService().recover())
            target.files.reopen()
            assertEquals(source.rows(), target.rows())
            assertEquals(source.preferences.snapshot(), target.preferences.snapshot())
            assertNull(target.timer.current())
            assertNull(target.timerNotifier.shownSince)
            assertFalse(SettingsSnapshot.TABLE in target.files.driver.tableNames())
            assertEquals(emptyList(), target.strayFiles())
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    @Test
    fun aStagingCopyWithoutAMarkerIsDeleted() = runTest {
        val install = TestInstall(this)
        try {
            val staging = RestoreService.stagingPath(install.files.databasePath).toPath()
            FileSystem.SYSTEM.write(staging) { writeUtf8("half a file") }

            assertEquals(RestoreRecovery.NONE, install.restoreService().recover())
            assertEquals(emptyList(), install.strayFiles())
        } finally {
            install.folder.delete()
        }
    }
}
