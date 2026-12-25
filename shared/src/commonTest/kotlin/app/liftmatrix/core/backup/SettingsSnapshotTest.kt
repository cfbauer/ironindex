package app.liftmatrix.core.backup

import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.long
import app.liftmatrix.core.db.strings
import app.liftmatrix.core.db.tableNames
import app.liftmatrix.core.prefs.PrefKeys
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The backup file's `settings` row (contracts/backup-file.md, Detail §13.1, T114). */
class SettingsSnapshotTest {
    @Test
    fun theSettingsRowIsBuiltOnlyInTheCopy() = withInstalls { source, _ ->
        val backup = source.backupCreator().create(includeTimestamp = false)

        val file = source.folder.openBackup(backup.bytes)
        assertEquals(1, file.long("SELECT count(*) FROM settings"))
        assertEquals(
            PrefKeys.all.map { it.name },
            file.strings("SELECT name FROM pragma_table_info('settings') ORDER BY cid"),
        )
        assertFalse(SettingsSnapshot.TABLE in source.files.driver.tableNames(), "never in the live database")
    }

    @Test
    fun eachPreferenceKeepsItsSqliteType() = withInstalls { source, _ ->
        source.preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
        source.preferences.set(PrefKeys.REST_TIMER_SECONDS, 95L)
        source.preferences.set(PrefKeys.REST_TIMER_VOLUME, 0.7f)
        source.preferences.set(PrefKeys.UNIT_SYSTEM, "IMPERIAL")
        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes)

        fun typeAndValue(column: String) =
            file.strings("SELECT typeof($column) || ':' || ifnull($column, '') FROM settings").single()

        assertEquals("integer:1", typeAndValue("keep_screen_on"))
        assertEquals("integer:0", typeAndValue("mark_sets_complete"))
        assertEquals("integer:95", typeAndValue("rest_timer_seconds"))
        assertTrue(typeAndValue("rest_timer_volume").startsWith("real:0.7"))
        assertEquals("text:IMPERIAL", typeAndValue("unit_system"))
        assertEquals("null:", typeAndValue("first_day_of_week"), "an unset preference is NULL")
        assertFalse("workout_date" in file.strings("SELECT name FROM pragma_table_info('settings')"))
    }

    @Test
    fun unknownKeysAreIgnored() = withInstalls { source, target ->
        BackupData.customise(source.preferences)
        val name = "future.liftmatrix"
        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes, name)
        file.exec("ALTER TABLE settings ADD COLUMN from_a_later_version TEXT")
        file.exec("UPDATE settings SET from_a_later_version = 'surprise'")
        assertFalse("from_a_later_version" in SettingsSnapshot.read(file))

        assertEquals(RestoreResult.Restored, target.restoreService().restore(source.folder.bytesOf(name)))
        assertEquals(source.preferences.snapshot(), target.preferences.snapshot())
    }

    /** A backup from before 2026-12-19 still has the calendar's six display switches; they are skipped. */
    @Test
    fun theRemovedCalendarSwitchesInAnOlderBackupAreIgnored() = withInstalls { source, target ->
        BackupData.customise(source.preferences)
        val name = "older.liftmatrix"
        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes, name)
        val removed = listOf(
            "calendar_detail_visible", "calendar_category_dots_visible", "calendar_navigation_bar_visible",
            "calendar_history_category_dots_visible", "calendar_history_category_names_visible",
            "calendar_history_sets_visible",
        )
        removed.forEach { column ->
            file.exec("ALTER TABLE settings ADD COLUMN $column INTEGER")
            file.exec("UPDATE settings SET $column = 0")
        }
        assertTrue(removed.none { it in SettingsSnapshot.read(file) })

        assertEquals(RestoreResult.Restored, target.restoreService().restore(source.folder.bytesOf(name)))
        assertEquals(source.preferences.snapshot(), target.preferences.snapshot())
    }

    @Test
    fun missingKeysAreResetToTheirDefaultsNotKeptFromTheLiveSettings() = withInstalls { source, target ->
        source.preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
        source.preferences.set(PrefKeys.REST_TIMER_SECONDS, 60L)
        val name = "older.liftmatrix"
        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes, name)
        // As written by a version that didn't know keep_screen_on yet.
        val kept = PrefKeys.all.map { it.name }.filter { it != "keep_screen_on" }.joinToString()
        file.exec("CREATE TABLE settings_old AS SELECT $kept FROM settings")
        file.exec("DROP TABLE settings")
        file.exec("ALTER TABLE settings_old RENAME TO settings")
        target.preferences.set(PrefKeys.KEEP_SCREEN_ON, true)

        assertEquals(RestoreResult.Restored, target.restoreService().restore(source.folder.bytesOf(name)))
        assertFalse(target.preferences.get(PrefKeys.KEEP_SCREEN_ON))
        assertEquals(60L, target.preferences.get(PrefKeys.REST_TIMER_SECONDS))
    }

    @Test
    fun aBackupWithNoSettingsTableRestoresEveryDefault() = withInstalls { source, target ->
        val name = "bare.liftmatrix"
        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes, name)
        file.exec("DROP TABLE settings")
        target.preferences.set(PrefKeys.REST_TIMER_SECONDS, 30L)

        assertEquals(RestoreResult.Restored, target.restoreService().restore(source.folder.bytesOf(name)))
        assertEquals(PrefKeys.REST_TIMER_SECONDS.default, target.preferences.get(PrefKeys.REST_TIMER_SECONDS))
    }

    @Test
    fun firstRunTutorialsAndHintsAreTurnedOff() = withInstalls { source, target ->
        // The source never saw a tutorial, yet the restored install doesn't show them again.
        val backup = source.backupCreator().create(includeTimestamp = false)
        assertEquals(RestoreResult.Restored, target.restoreService().restore(backup.bytes))
        PrefKeys.shownValues.forEach { (key, shown) -> assertEquals(shown, target.preferences.get(key), key.name) }
    }

    @Test
    fun aValueOfTheWrongTypeOrOutsideItsChoicesFallsBackToItsDefault() = withInstalls { source, target ->
        val name = "odd.liftmatrix"
        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes, name)
        file.exec(
            "UPDATE settings SET keep_screen_on = 'sometimes', rest_timer_seconds = 'soon', unit_system = 'FURLONGS'",
        )
        target.preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
        target.preferences.set(PrefKeys.REST_TIMER_SECONDS, 30L)

        assertEquals(RestoreResult.Restored, target.restoreService().restore(source.folder.bytesOf(name)))
        assertFalse(target.preferences.get(PrefKeys.KEEP_SCREEN_ON))
        assertEquals(PrefKeys.REST_TIMER_SECONDS.default, target.preferences.get(PrefKeys.REST_TIMER_SECONDS))
        assertEquals(PrefKeys.UNIT_SYSTEM.default, target.preferences.get(PrefKeys.UNIT_SYSTEM))
    }

    @Test
    fun androidMetadataStaysOutOfTheCopy() = withInstalls { source, _ ->
        source.files.driver.exec("CREATE TABLE android_metadata (locale TEXT)")
        source.files.driver.exec("INSERT INTO android_metadata VALUES ('en_GB')")

        val file = source.folder.openBackup(source.backupCreator().create(includeTimestamp = false).bytes)
        assertFalse("android_metadata" in file.tableNames())
        assertTrue("android_metadata" in source.files.driver.tableNames(), "the live database keeps its own")
    }

    private fun withInstalls(body: suspend TestScope.(source: TestInstall, target: TestInstall) -> Unit) = runTest {
        val source = TestInstall(this)
        val target = TestInstall(this)
        try {
            body(source, target)
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }
}
