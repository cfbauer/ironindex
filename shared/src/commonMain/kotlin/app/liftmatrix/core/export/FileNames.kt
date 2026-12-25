package app.liftmatrix.core.export

import app.liftmatrix.core.format.Timestamps
import app.liftmatrix.core.platform.Clock
import kotlinx.datetime.toLocalDateTime

/**
 * Names of the files that leave the app (Detail §13.1, §13.4; contracts/backup-file.md, contracts/csv-export.md). The
 * optional timestamp is local time as `yyyy_MM_dd_HH_mm_ss`.
 */
object FileNames {
    const val BACKUP_EXTENSION: String = ".liftmatrix"

    fun timestamp(clock: Clock): String =
        Timestamps.format(clock.now().toLocalDateTime(clock.timeZone())).replace(Regex("[- :]"), "_")

    /** Save Backup and Share Backup: `LiftMatrix_Backup[_ts].liftmatrix`. */
    fun backup(timestamp: String?): String = "LiftMatrix_Backup${suffix(timestamp)}$BACKUP_EXTENSION"

    /** Automatic Drive backups are always timestamped (Detail §13.3). */
    fun automaticBackup(timestamp: String): String = "LiftMatrix_Automatic_Backup_$timestamp$BACKUP_EXTENSION"

    fun workoutExport(timestamp: String?): String = "LiftMatrix_Export${suffix(timestamp)}.csv"

    fun bodyTrackerExport(timestamp: String?): String = "LiftMatrix_BodyTracker_Export${suffix(timestamp)}.csv"

    private fun suffix(timestamp: String?): String = timestamp?.let { "_$it" }.orEmpty()
}
