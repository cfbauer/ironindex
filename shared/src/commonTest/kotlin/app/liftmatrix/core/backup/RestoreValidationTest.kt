package app.liftmatrix.core.backup

import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.long
import app.liftmatrix.core.db.strings
import app.liftmatrix.core.db.tableNames
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.RunningWorkoutTimer
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The restore guarantees in contracts/backup-file.md (T113): what is refused, what is migrated, and that a refused
 * or failed restore leaves the live database byte for byte as it was.
 */
class RestoreValidationTest {
    @Test
    fun aFileThatIsNotSqliteIsRefused() = withTarget { target ->
        assertRefusedUnchanged(target, "just some text, not a database".encodeToByteArray(), RestoreResult.NotABackup)
        assertRefusedUnchanged(target, ByteArray(0), RestoreResult.NotABackup)
    }

    @Test
    fun aSqliteFileWithoutTheCoreTablesIsRefused() = withTarget { target ->
        val other = target.folder.openBackup(ByteArray(0), "other.db")
        other.exec("CREATE TABLE notes (body TEXT)")
        other.exec("PRAGMA user_version = 1")
        assertRefusedUnchanged(target, target.folder.bytesOf("other.db"), RestoreResult.NotABackup)

        val noLog = target.folder.openBackup(backupOf(this), "no-log.liftmatrix")
        noLog.exec("DROP TABLE training_log")
        assertRefusedUnchanged(target, target.folder.bytesOf("no-log.liftmatrix"), RestoreResult.NotABackup)
    }

    @Test
    fun aBackupFromANewerVersionIsRefusedWithTheLiveBytesUnchanged() = withTarget { target ->
        val newer = target.folder.openBackup(backupOf(this), "newer.liftmatrix")
        newer.exec("PRAGMA user_version = ${DatabaseFactory.Schema.version + 1}")
        target.timer.start(RunningWorkoutTimer("2026-11-28", 1_000L))
        target.preferences.set(PrefKeys.KEEP_SCREEN_ON, true)

        assertRefusedUnchanged(
            target,
            target.folder.bytesOf("newer.liftmatrix"),
            RestoreResult.NewerVersion(
                fileVersion = DatabaseFactory.Schema.version + 1,
                appVersion = DatabaseFactory.Schema.version,
            ),
        )
        assertTrue(target.preferences.get(PrefKeys.KEEP_SCREEN_ON), "preferences are untouched")
        assertEquals(RunningWorkoutTimer("2026-11-28", 1_000L), target.timer.current(), "the timer keeps running")
    }

    @Test
    fun anOlderBackupIsMigratedInACopyThenRestored() = runTest {
        val source = TestInstall(this)
        val nextVersion = NextVersionSchema(onCreate = { it.exec("CREATE TABLE added_later (x INTEGER)") })
        val target = TestInstall(this, nextVersion)
        try {
            BackupData.populate(source.files.driver)
            val backup = source.backupCreator().create(includeTimestamp = false)

            assertEquals(RestoreResult.Restored, target.restoreService(nextVersion).restore(backup.bytes))

            val live = target.files.driver
            assertEquals(nextVersion.version, live.long("PRAGMA user_version"))
            assertTrue("added_later" in live.tableNames(), "the migration ran")
            assertEquals(source.rows(), target.rows() - "added_later")
            assertEquals(emptyList(), target.strayFiles())
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    @Test
    fun aFailedMigrationLeavesTheLiveDataAndDeletesTheCopy() = runTest {
        val source = TestInstall(this)
        val nextVersion = NextVersionSchema(
            onCreate = { it.exec("CREATE TABLE added_later (x INTEGER)") },
            onMigrate = { error("Migration 1 to 2 broke") },
        )
        val target = TestInstall(this, nextVersion)
        try {
            val backup = source.backupCreator().create(includeTimestamp = false)
            assertRefusedUnchanged(
                target,
                backup.bytes,
                RestoreResult.MigrationFailed("Migration 1 to 2 broke"),
                target.restoreService(nextVersion),
            )
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    @Test
    fun aRunningWorkoutTimerIsStoppedWithoutSavingAWorkoutTime() = withTarget { target ->
        val backup = backupOf(this)
        target.timer.start(RunningWorkoutTimer("2026-11-28", 1_000L))
        target.timerNotifier.show(1_000L)

        assertEquals(RestoreResult.Restored, target.restoreService().restore(backup))

        assertNull(target.timer.current())
        assertNull(target.timerNotifier.shownSince)
        assertEquals(
            listOf("2026-11-20"),
            target.files.driver.strings("SELECT workout_date FROM WorkoutTime"),
            "only the backup's own workout time: stopping the timer saved nothing",
        )
    }

    @Test
    fun theRestoredDatabaseKeepsNoSettingsTable() = withTarget { target ->
        assertEquals(RestoreResult.Restored, target.restoreService().restore(backupOf(this)))
        val tables = target.files.driver.tableNames()
        assertTrue(SettingsSnapshot.TABLE !in tables)
        assertTrue("training_log" in tables)
    }

    /** A refusal: the expected result, the live file byte-for-byte unchanged, no restart and nothing left over. */
    private suspend fun assertRefusedUnchanged(
        target: TestInstall,
        bytes: ByteArray,
        expected: RestoreResult,
        service: RestoreService = target.restoreService(),
    ) {
        val before = target.liveBytes()
        val result = service.restore(bytes)
        assertEquals(expected, result)
        assertContentEquals(before, target.liveBytes())
        assertTrue(target.files.isOpen, "the live database was never closed")
        assertEquals(0, target.restarter.restarts)
        assertEquals(emptyList(), target.strayFiles(), "the temporary copy is deleted")
    }

    /** A backup of a populated install in its own folder. */
    private suspend fun backupOf(scope: TestScope): ByteArray {
        val source = TestInstall(scope)
        try {
            BackupData.populate(source.files.driver)
            return source.backupCreator().create(includeTimestamp = false).bytes
        } finally {
            source.folder.delete()
        }
    }

    private fun withTarget(body: suspend TestScope.(TestInstall) -> Unit) = runTest {
        val target = TestInstall(this)
        try {
            body(target)
        } finally {
            target.folder.delete()
        }
    }
}
