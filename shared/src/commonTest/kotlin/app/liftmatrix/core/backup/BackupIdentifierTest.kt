package app.liftmatrix.core.backup

import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.exec
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Identification and the staging copy (T196): contracts/fitnotes-import.md "Identification", contracts/backup-file.md
 * "Restore", Detail §13.2 *Identify*. A file is identified by its contents before anything changes; every refusal and
 * *Cancel* leave the live database byte for byte as it was and delete the staging copy.
 */
class BackupIdentifierTest {
    @Test
    fun aLiftMatrixBackupIsIdentifiedByItsBuiltinKeyColumn() = withTarget { target ->
        val service = target.restoreService()
        val before = target.liveBytes()

        val identified = service.identify(liftMatrixBackup(this), "LiftMatrix_Backup.liftmatrix")

        assertEquals(Identification.Identified(BackupKind.LIFT_MATRIX, "LiftMatrix_Backup.liftmatrix"), identified)
        assertContentEquals(before, target.liveBytes(), "nothing changes before the choice")
        assertTrue(target.files.isOpen)
        assertEquals(listOf(STAGING), target.strayFiles(), "the staging copy waits next to the database")
    }

    @Test
    fun aFitNotesBackupIsIdentifiedByItsContentsNotItsName() = withTarget { target ->
        val service = target.restoreService()
        val before = target.liveBytes()

        val identified = service.identify(FitNotesFixture.bytes(target.folder), "Backup.liftmatrix")

        assertEquals(Identification.Identified(BackupKind.FITNOTES, "Backup.liftmatrix"), identified)
        assertContentEquals(before, target.liveBytes())
        assertEquals(listOf(STAGING), target.strayFiles())
    }

    @Test
    fun aLiftMatrixFileWithAFitNotesNameIsStillALiftMatrixBackup() = withTarget { target ->
        val identified = target.restoreService().identify(liftMatrixBackup(this), "FitNotes_Backup.fitnotes")
        assertEquals(Identification.Identified(BackupKind.LIFT_MATRIX, "FitNotes_Backup.fitnotes"), identified)
    }

    @Test
    fun tableAndColumnNamesCompareWithoutLetterCase() = withTarget { target ->
        val identified = target.restoreService().identify(shoutingFitNotes(target.folder), "x.fitnotes")

        assertEquals(Identification.Identified(BackupKind.FITNOTES, "x.fitnotes"), identified)
    }

    @Test
    fun cancelDeletesTheStagingCopyAndChangesNothing() = withTarget { target ->
        val service = target.restoreService()
        val before = target.liveBytes()
        service.identify(FitNotesFixture.bytes(target.folder), "FitNotes_Backup.fitnotes")

        service.cancel()

        assertUnchanged(target, before)
    }

    @Test
    fun aSecondFileReplacesTheFirstStagingCopy() = withTarget { target ->
        val service = target.restoreService()
        service.identify(FitNotesFixture.bytes(target.folder), "first.fitnotes")

        val second = service.identify(liftMatrixBackup(this), "second.liftmatrix")

        assertEquals(Identification.Identified(BackupKind.LIFT_MATRIX, "second.liftmatrix"), second)
        assertEquals(listOf(STAGING), target.strayFiles())
    }

    @Test
    fun aFileThatIsNeitherBackupIsRefused() = withTarget { target ->
        assertRefused(target, "just some text, not a database".encodeToByteArray(), RestoreResult.NotABackup)
        assertRefused(target, ByteArray(0), RestoreResult.NotABackup)

        val damaged = "SQLite format 3\u0000".encodeToByteArray() + ByteArray(DAMAGED_SIZE) { (it % 251).toByte() }
        assertRefused(target, damaged, RestoreResult.NotABackup)

        val other = target.folder.openBackup(ByteArray(0), "other.db")
        other.exec("CREATE TABLE notes (body TEXT)")
        other.exec("PRAGMA user_version = 22")
        other.close()
        assertRefused(target, target.folder.bytesOf("other.db"), RestoreResult.NotABackup)
    }

    @Test
    fun aFitNotesFileWithoutOneOfTheCoreTablesIsNotABackup() = withTarget { target ->
        FitNotesFixture.CORE_TABLES.forEach { table ->
            assertRefused(
                target,
                FitNotesFixture.bytes(target.folder, without = setOf(table)),
                RestoreResult.NotABackup,
                "without $table",
            )
        }
    }

    @Test
    fun aFitNotesFileMissingARequiredColumnIsRefusedNamingIt() = withTarget { target ->
        FitNotesFixture.REQUIRED_COLUMNS.forEach { column ->
            assertRefused(
                target,
                FitNotesFixture.bytes(target.folder, without = setOf(column)),
                RestoreResult.FitNotesMissingColumn(column),
                "without $column",
            )
        }
    }

    @Test
    fun aFitNotesFileMissingOptionalTablesAndColumnsIsStillAFitNotesBackup() = withTarget { target ->
        val optional = FitNotesFixture.tables - FitNotesFixture.CORE_TABLES.toSet() +
            listOf("exercise.notes", "training_log.unit", "training_log.distance", "Category.colour")
        val service = target.restoreService()

        val bytes = FitNotesFixture.bytes(target.folder, without = optional.toSet())
        val identified = service.identify(bytes, "old.fitnotes")

        assertEquals(Identification.Identified(BackupKind.FITNOTES, "old.fitnotes"), identified)
        service.cancel()
    }

    @Test
    fun aBackupFromANewerLiftMatrixIsRefusedAtIdentification() = withTarget { target ->
        val newer = target.folder.openBackup(liftMatrixBackup(this), "newer.liftmatrix")
        newer.exec("PRAGMA user_version = ${DatabaseFactory.Schema.version + 1}")
        newer.close()

        assertRefused(
            target,
            target.folder.bytesOf("newer.liftmatrix"),
            RestoreResult.NewerVersion(DatabaseFactory.Schema.version + 1, DatabaseFactory.Schema.version),
        )
    }

    @Test
    fun aLiftMatrixFileWithNoSchemaVersionIsNotABackup() = withTarget { target ->
        val unversioned = target.folder.openBackup(liftMatrixBackup(this), "unversioned.liftmatrix")
        unversioned.exec("PRAGMA user_version = 0")
        unversioned.close()

        assertRefused(target, target.folder.bytesOf("unversioned.liftmatrix"), RestoreResult.NotABackup)
    }

    @Test
    fun aStagingCopyLeftWithoutAMarkerIsDeletedAtTheNextLaunch() = withTarget { target ->
        target.restoreService().identify(FitNotesFixture.bytes(target.folder), "FitNotes_Backup.fitnotes")
        assertEquals(listOf(STAGING), target.strayFiles())

        // The process died at the choice dialog; the next launch runs the recovery check first.
        assertEquals(RestoreRecovery.NONE, target.restoreService().recover())

        assertEquals(emptyList(), target.strayFiles())
    }

    /** A refusal at identification: the expected result, the live file unchanged, no copy left and no restart. */
    private fun assertRefused(target: TestInstall, bytes: ByteArray, expected: RestoreResult, case: String = "") {
        val before = target.liveBytes()
        assertEquals(Identification.Refused(expected), target.restoreService().identify(bytes, "picked"), case)
        assertUnchanged(target, before, case)
    }

    private fun assertUnchanged(target: TestInstall, before: ByteArray, case: String = "") {
        assertContentEquals(before, target.liveBytes(), case)
        assertTrue(target.files.isOpen, "the live database was never closed $case")
        assertEquals(0, target.restarter.restarts, case)
        assertEquals(emptyList(), target.strayFiles(), "the staging copy is deleted $case")
    }

    private fun shoutingFitNotes(folder: TempFolder): ByteArray {
        FitNotesFixture.shouting(folder.file("shouting.fitnotes"))
        return folder.bytesOf("shouting.fitnotes")
    }

    private suspend fun liftMatrixBackup(scope: TestScope): ByteArray {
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

    private companion object {
        val STAGING = "${DatabaseFactory.DATABASE_NAME}.restore"
        const val DAMAGED_SIZE = 8192
    }
}
