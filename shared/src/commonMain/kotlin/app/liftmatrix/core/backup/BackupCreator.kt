package app.liftmatrix.core.backup

import app.liftmatrix.core.export.FileNames
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.core.platform.DatabaseFiles
import app.liftmatrix.core.prefs.PreferenceStore
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** A backup ready to save or share: its file name and the bytes of the `.liftmatrix` file. */
class BackupFile(val name: String, val bytes: ByteArray) {
    companion object {
        const val MIME_TYPE: String = "application/octet-stream"
    }
}

/**
 * Makes a backup file (Detail §13.1, contracts/backup-file.md, Create):
 * 1. a byte copy of the live database, taken after a WAL checkpoint with writes held off;
 * 2. in the copy only: the `settings` row is built, `android_metadata` is dropped, and the journal mode is set to
 *    DELETE, so the file opens on its own, with no `-wal` or `-shm`, in any SQLite.
 *
 * The working copy sits next to the live database and is always deleted. Calls block on file and database work, so
 * run them off the main thread.
 */
class BackupCreator(
    private val files: DatabaseFiles,
    private val preferences: PreferenceStore,
    private val clock: Clock,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) {
    /** Save Backup and Share Backup. [includeTimestamp] is the dialog's checkbox (`backup_include_timestamp`). */
    suspend fun create(includeTimestamp: Boolean): BackupFile =
        create(FileNames.backup(if (includeTimestamp) FileNames.timestamp(clock) else null))

    /** An automatic backup for Drive, always timestamped (Detail §13.3). */
    suspend fun createAutomatic(): BackupFile = create(FileNames.automaticBackup(FileNames.timestamp(clock)))

    private suspend fun create(name: String): BackupFile {
        val settings = preferences.snapshot()
        val copy = workingCopyPath(files.databasePath).toPath()
        SqliteFiles.delete(fileSystem, copy)
        try {
            copyLiveDatabase(copy)
            val driver = files.open(copy.toString())
            try {
                SqliteFiles.useRollbackJournal(driver)
                SettingsSnapshot.write(driver, settings)
                driver.execute(null, "DROP TABLE IF EXISTS android_metadata", 0)
            } finally {
                driver.close()
            }
            return BackupFile(name, fileSystem.read(copy) { readByteArray() })
        } finally {
            SqliteFiles.delete(fileSystem, copy)
        }
    }

    /**
     * Copies the live database's main file once a checkpoint has left the WAL empty. Holding writes off keeps it
     * empty, so the main file is the whole database and nothing changes it during the copy. A write that lands
     * between the checkpoint and the hold refills the WAL; then it tries again.
     */
    private fun copyLiveDatabase(to: Path) {
        val live = files.databasePath.toPath()
        val wal = SqliteFiles.wal(live)
        repeat(COPY_ATTEMPTS) {
            files.checkpoint()
            val copied = files.withWritesBlocked {
                val walIsEmpty = (fileSystem.metadataOrNull(wal)?.size ?: 0L) == 0L
                if (walIsEmpty) fileSystem.copy(live, to)
                walIsEmpty
            }
            if (copied) return
        }
        throw DatabaseBusyException()
    }

    companion object {
        private const val COPY_ATTEMPTS = 5

        /** The working copy: next to the live database, so it is on the same storage. */
        fun workingCopyPath(databasePath: String): String = "$databasePath.backup"
    }
}

/** The live database kept being written while a backup tried to copy it. Trying again later works. */
class DatabaseBusyException : IllegalStateException("The database was busy; try the backup again")
