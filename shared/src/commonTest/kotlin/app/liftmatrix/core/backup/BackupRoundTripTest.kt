package app.liftmatrix.core.backup

import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.long
import app.liftmatrix.core.db.strings
import app.liftmatrix.core.db.tableNames
import app.liftmatrix.core.prefs.PrefKeys
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Back up, restore onto a fresh install, and every row and every preference is equal (SC-004, T112). */
class BackupRoundTripTest {
    @Test
    fun everyRowAndEveryPreferenceComeBackOnAFreshInstall() = runTest {
        val source = TestInstall(this)
        val target = TestInstall(this)
        try {
            BackupData.populate(source.files.driver)
            BackupData.customise(source.preferences)
            val backup = source.backupCreator().create(includeTimestamp = false)

            // The fresh install has its own data and settings, which the restore must replace, not merge.
            target.files.driver.exec(
                "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-12-01', 'Only on the new phone')",
            )
            target.preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)

            assertEquals(RestoreResult.Restored, target.restoreService().restore(backup.bytes))

            assertEquals(source.rows(), target.rows())
            assertEquals(source.preferences.snapshot(), target.preferences.snapshot())
            assertEquals(1, target.restarter.restarts)
            assertTrue(target.files.isOpen, "the live database is open again")
            assertEquals(emptyList(), target.strayFiles(), "no staging copy or marker is left behind")
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    @Test
    fun theBackupIsASelfContainedSqliteFileAtTheAppsSchemaVersion() = runTest {
        val install = TestInstall(this)
        try {
            BackupData.populate(install.files.driver)
            val backup = install.backupCreator().create(includeTimestamp = false)

            val header = backup.bytes.copyOfRange(0, SQLITE_MAGIC.length).decodeToString()
            assertEquals(SQLITE_MAGIC, header)
            val file = install.folder.openBackup(backup.bytes)
            assertEquals(DatabaseFactory.Schema.version, file.long("PRAGMA user_version"))
            assertEquals(listOf("delete"), file.strings("PRAGMA journal_mode"), "opens without -wal or -shm files")
            assertEquals(listOf("ok"), file.strings("PRAGMA integrity_check"))
            assertEquals(6, file.long("SELECT count(*) FROM training_log"))
            assertEquals(emptyList(), install.strayFiles(), "the working copy is deleted")
        } finally {
            install.folder.delete()
        }
    }

    @Test
    fun aBackupIsCheckpointedFirstAndCopiedWithWritesHeldOff() = runTest {
        val install = TestInstall(this)
        try {
            install.files.driver.exec("INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-28', 'Late entry')")
            val backup = install.backupCreator().create(includeTimestamp = false)

            val file = install.folder.openBackup(backup.bytes)
            assertEquals(listOf("Late entry"), file.strings("SELECT comment FROM WorkoutComment"))
            assertEquals(listOf("checkpoint", "withWritesBlocked"), install.files.calls)
        } finally {
            install.folder.delete()
        }
    }

    @Test
    fun backupFilesAreNamedByTheContract() = runTest {
        val install = TestInstall(this)
        try {
            val creator = install.backupCreator()
            assertEquals("LiftMatrix_Backup.liftmatrix", creator.create(includeTimestamp = false).name)
            assertEquals(
                "LiftMatrix_Backup_2026_11_28_09_00_00.liftmatrix",
                creator.create(includeTimestamp = true).name,
            )
            assertEquals(
                "LiftMatrix_Automatic_Backup_2026_11_28_09_00_00.liftmatrix",
                creator.createAutomatic().name,
            )
            assertEquals("application/octet-stream", BackupFile.MIME_TYPE)
        } finally {
            install.folder.delete()
        }
    }

    @Test
    fun theLiveDatabaseIsUnchangedByABackup() = runTest {
        val install = TestInstall(this)
        try {
            BackupData.populate(install.files.driver)
            val before = install.rows()
            install.backupCreator().create(includeTimestamp = true)
            assertEquals(before, install.rows())
            assertFalse(SettingsSnapshot.TABLE in install.files.driver.tableNames())
        } finally {
            install.folder.delete()
        }
    }

    private companion object {
        const val SQLITE_MAGIC = "SQLite format 3\u0000"
    }
}
