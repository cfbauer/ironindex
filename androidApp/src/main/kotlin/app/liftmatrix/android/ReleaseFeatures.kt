package app.liftmatrix.android

/**
 * Which features this build shows (plan.md, Release Slicing). Schema version 1 already holds every table; an
 * unreleased feature's entry points are hidden, never shown disabled (spec Assumptions). Each later update turns on
 * its own flags and needs no schema change.
 */
object ReleaseFeatures {
    /** Progress destination: analysis, breakdown, rep-max grid, goals (Update A, User Story 8). */
    const val PROGRESS: Boolean = false

    /** Training screen Graph tab (Update A). */
    const val GRAPH_TAB: Boolean = false

    /** Training screen and exercise Stats (Update A). */
    const val STATS: Boolean = false

    /** Body destination: body tracker (Update B, User Story 9). */
    const val BODY: Boolean = false

    /** Plate, set and 1RM calculators on the training screen (Update C, User Story 10). */
    const val CALCULATORS: Boolean = false

    /** Automatic backup to Google Drive and Restore › Select Automatic Backup (Update D, User Story 11). */
    const val DRIVE_BACKUP: Boolean = false
}
