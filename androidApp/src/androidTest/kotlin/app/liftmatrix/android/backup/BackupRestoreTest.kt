package app.liftmatrix.android.backup

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.IntentCompat
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.platform.AndroidDatabaseFiles
import app.liftmatrix.android.platform.AndroidFileGateway
import app.liftmatrix.android.platform.ReopenableDriver
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.NoWorkoutTimerNotifier
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.RestoreResult
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.createAndroidDriver
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.AppRestarter
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.dsl.module
import java.io.File

/**
 * User Story 5 acceptance scenarios 1–4 on a device (spec US5, FR-080, FR-081, FR-084): save or share a backup
 * (both showing the personal-data notice), restore it, refuse a newer or foreign file with nothing changed, upgrade
 * an older one in a copy, and export a CSV whose awkward names stay in one cell. The system file picker and share
 * sheet are other apps, so their answers are stubbed; the app restart is recorded instead of performed, since it
 * would end this test process. Accessibility checks run on every interaction (SC-010).
 */
@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    @get:Rule(order = 0)
    val intents = IntentsRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val database: LiftMatrixDb = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private val documents = File(context.filesDir, "backup-test-documents")

    @Before
    fun setUp() {
        FreshInstall.reset()
        koin.loadModules(
            listOf(
                module {
                    single<AppRestarter> { RecordingRestarter }
                    single { RestoreService(get(), get(), get(), get(), RecordingRestarter, get()) }
                },
            ),
            allowOverride = true,
        )
        RecordingRestarter.restarts = 0
        documents.deleteRecursively()
        documents.mkdirs()
    }

    /** Scenario 1, through the app: Save Backup, change everything, Restore, and the moment of backup is back. */
    @Test
    fun aSavedBackupBringsBackEveryRecordAndSetting() {
        val heavy = log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(BENCH, today, SetValues(90.0, 5))
        comments.saveSetComment(heavy, "Paused")
        comments.saveWorkoutComment(today, "Push day")
        koin.get<Recompute>().all()
        runBlocking {
            preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
            preferences.set(PrefKeys.REST_TIMER_SECONDS, 95L)
        }
        val rowsAtBackup = rows()
        val settingsAtBackup = settingsExceptTutorials()
        val saved = File(documents, "backup.liftmatrix")
        answerSavePicker(saved)
        launch()
        openSettingsRow(R.string.settings_backup)

        rule.onNodeWithText(str(R.string.backup_notice)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.backup_save)).performClick()
        waitUntilGone(hasText(str(R.string.backup_notice)))
        intended(
            allOf(
                hasAction(Intent.ACTION_CREATE_DOCUMENT),
                hasType("application/octet-stream"),
                hasExtra(Intent.EXTRA_TITLE, "LiftMatrix_Backup.liftmatrix"),
            ),
        )

        log.insert(SQUAT, today, SetValues(140.0, 3))
        comments.saveWorkoutComment(today, "Changed my mind")
        runBlocking {
            preferences.set(PrefKeys.KEEP_SCREEN_ON, false)
            preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
        }
        restoreThroughSettings(saved)

        rule.waitUntil(LONG_TIMEOUT) { RecordingRestarter.restarts == 1 }
        assertEquals(rowsAtBackup, rows())
        assertEquals(settingsAtBackup, settingsExceptTutorials())
        runBlocking {
            PrefKeys.shownValues.forEach { (key, shown) -> assertEquals(key.name, shown, preferences.get(key)) }
        }
    }

    /** Share Backup shows the same notice and offers the file to the chosen app with a read grant only. */
    @Test
    fun sharingABackupOffersTheFileWithAReadGrant() {
        intending(hasAction(Intent.ACTION_CHOOSER))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        launch()
        openSettingsRow(R.string.settings_backup)

        rule.onNodeWithText(str(R.string.backup_notice)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.backup_share)).performClick()
        rule.waitUntil(TIMEOUT) { Intents.getIntents().any { it.action == Intent.ACTION_CHOOSER } }

        val chooser = Intents.getIntents().last { it.action == Intent.ACTION_CHOOSER }
        val send = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/octet-stream", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertFalse(send.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
        val uri = checkNotNull(IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(AndroidFileGateway.authority(context), uri.authority)
        assertEquals("LiftMatrix_Backup.liftmatrix", uri.lastPathSegment)
        val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
        assertEquals("SQLite format 3", bytes.copyOfRange(0, SQLITE_MAGIC_LENGTH).decodeToString())
    }

    /** Scenario 3: a backup from a newer Lift Matrix is refused with a clear message, and nothing changes. */
    @Test
    fun aBackupFromANewerVersionIsRefusedAndNothingChanges() {
        val newer = File(documents, "newer.liftmatrix")
        newer.writeBytes(withSchemaVersion(backupBytes(), DatabaseFactory.Schema.version.toInt() + 1))
        log.insert(BENCH, today, SetValues(100.0, 5))
        runBlocking { preferences.set(PrefKeys.KEEP_SCREEN_ON, true) }
        val rowsBefore = rows()
        launch()

        pickThroughSettings(newer)

        waitFor(hasText(str(R.string.restore_newer_version)))
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
        assertEquals(rowsBefore, rows())
        assertTrue(runBlocking { preferences.get(PrefKeys.KEEP_SCREEN_ON) })
        assertEquals(0, RecordingRestarter.restarts)
    }

    /** A file that isn't a Lift Matrix backup at all is refused the same way. */
    @Test
    fun aFileThatIsNotABackupIsRefused() {
        val notes = File(documents, "notes.txt").apply { writeText("Squat 140 x 3") }
        val rowsBefore = rows()
        launch()

        pickThroughSettings(notes)

        waitFor(hasText(str(R.string.restore_not_a_backup)))
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
        assertEquals(rowsBefore, rows())
        assertEquals(0, RecordingRestarter.restarts)
    }

    /**
     * Scenario 2. Release 1 has only schema version 1, so this plays the next version restoring today's backup, on a
     * second database so the app's own isn't changed: the upgrade runs in the copy, and a failing upgrade leaves the
     * database as it was.
     */
    @Test
    fun anOlderBackupIsUpgradedInACopyAndAFailedUpgradeChangesNothing() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        koin.get<Recompute>().all() // Records as a restore recalculates them, so the rows compare equal.
        val backup = backupBytes()
        context.deleteDatabase(NEXT_VERSION_DATABASE)
        val nextVersion = NextVersionSchema(onMigrate = { it.execute(null, "CREATE TABLE added_later (x INTEGER)", 0) })
        val driver = ReopenableDriver { createAndroidDriver(context, NEXT_VERSION_DATABASE, nextVersion) }
        val files = AndroidDatabaseFiles(context, driver, NEXT_VERSION_DATABASE)
        try {
            val upgrading = restoreService(files, nextVersion)
            assertEquals(RestoreResult.Restored, runBlocking { upgrading.restore(backup) })
            assertEquals(listOf(nextVersion.version.toString()), FreshInstall.strings(driver, "PRAGMA user_version"))
            assertEquals(listOf("added_later"), FreshInstall.strings(driver, TABLE_ADDED_LATER))
            assertEquals(rows(koin.get())["training_log"], rows(driver)["training_log"])

            val failing = NextVersionSchema(onMigrate = { error("Upgrade broke") }, onCreate = {})
            val rowsBefore = rows(driver)
            val refusing = restoreService(files, failing)
            assertEquals(RestoreResult.MigrationFailed("Upgrade broke"), runBlocking { refusing.restore(backup) })
            assertEquals(rowsBefore, rows(driver))
            assertFalse(File(RestoreService.stagingPath(files.databasePath)).exists())
        } finally {
            driver.closeLive()
            context.deleteDatabase(NEXT_VERSION_DATABASE)
        }
    }

    /** Scenario 4: Spreadsheet Export keeps a name with a comma and quotes, and a comment, each in one cell. */
    @Test
    fun anExerciseNameWithACommaAndQuotesStaysInOneSpreadsheetCell() {
        val category = database.exerciseQueries.selectById(BENCH).executeAsOne().category_id
        // One transaction, so the id is read on the connection that inserted the row.
        val press = database.transactionWithResult {
            database.exerciseQueries.insert("Press, \"heavy\"", category, 0, null, 0)
            database.exerciseQueries.lastInsertedId().executeAsOne()
        }
        val set = log.insert(press, today, SetValues(62.5, 8))
        comments.saveSetComment(set, "Felt, \"easy\"")
        val saved = File(documents, "export.csv")
        answerSavePicker(saved)
        launch()
        openSettingsRow(R.string.settings_export)

        rule.onNode(hasText(str(R.string.export_include_comments)) and isToggleable()).performClick()
        rule.onNodeWithText(str(R.string.export_save)).performClick()
        waitUntilGone(hasText(str(R.string.export_include_comments)))

        intended(allOf(hasAction(Intent.ACTION_CREATE_DOCUMENT), hasExtra(Intent.EXTRA_TITLE, "LiftMatrix_Export.csv")))
        val bytes = saved.readBytes()
        assertArrayEquals(UTF8_BOM, bytes.copyOfRange(0, UTF8_BOM.size))
        val lines = bytes.copyOfRange(UTF8_BOM.size, bytes.size).decodeToString().lines()
        assertEquals(
            "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment",
            lines.first(),
        )
        assertEquals(
            "$today,\"Press, \"\"heavy\"\"\",\"Chest\",62.5,\"kg\",8,,\"\",,\"Felt, \"\"easy\"\"\"",
            lines.single { "Press" in it },
        )
        assertTrue("the choice is remembered", runBlocking { preferences.get(PrefKeys.EXPORT_INCLUDE_COMMENTS) })
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    private fun openSettingsRow(@StringRes title: Int) {
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(title)).performScrollTo().performClick()
    }

    /** Settings › Restore / Import with the file picker answering [file]: a refusal or the choice dialog follows. */
    private fun pickThroughSettings(file: File) {
        answerOpenPicker(file)
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.settings_restore)).performScrollTo().performClick()
    }

    /** [pickThroughSettings], then *Replace all data* and *Restore* in the confirmation naming the file. */
    private fun restoreThroughSettings(file: File) {
        pickThroughSettings(file)
        waitFor(hasText(str(R.string.restore_replace)))
        rule.onNodeWithText(str(R.string.restore_replace)).performClick()
        waitFor(hasText(str(R.string.restore_confirm_message, file.name)))
        rule.onNode(hasText(str(R.string.restore_confirm)) and hasAnyAncestor(isDialog())).performClick()
    }

    private fun answerSavePicker(file: File) {
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))))
    }

    private fun answerOpenPicker(file: File) {
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))))
    }

    private fun backupBytes(): ByteArray =
        runBlocking { koin.get<BackupCreator>().create(includeTimestamp = false) }.bytes

    /** A restore into [files] by an app whose schema is [schema]. */
    private fun restoreService(files: AndroidDatabaseFiles, schema: SqlSchema<QueryResult.Value<Unit>>) =
        RestoreService(files, preferences, koin.get(), NoWorkoutTimerNotifier, RecordingRestarter, koin.get(), schema)

    /** [backup] with another `PRAGMA user_version`, written straight into the header (4 bytes, big-endian, at 60). */
    private fun withSchemaVersion(backup: ByteArray, version: Int): ByteArray = backup.copyOf().also { bytes ->
        (0 until 4).forEach { i -> bytes[USER_VERSION_OFFSET + i] = (version shr (24 - 8 * i)).toByte() }
    }

    /** Every table's rows as SQL literals, by rowid: row-for-row comparison of the whole database. */
    private fun rows(driver: SqlDriver = koin.get()): Map<String, List<String>> =
        FreshInstall.strings(driver, "SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")
            .associateWith { table ->
                val columns = FreshInstall.strings(driver, "SELECT name FROM pragma_table_info('$table') ORDER BY cid")
                val row = columns.joinToString(" || ',' || ") { "quote(\"$it\")" }
                FreshInstall.strings(driver, "SELECT $row FROM \"$table\" ORDER BY rowid")
            }

    /** Every setting; tutorials and hints are left out, because a restore always marks them as shown. */
    private fun settingsExceptTutorials(): Map<String, Any?> {
        val tutorials = PrefKeys.shownValues.keys.map { it.name }.toSet()
        return runBlocking { preferences.snapshot() }.filterKeys { it !in tutorials }
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** Counts restarts instead of ending the process, which would end the test. */
    private object RecordingRestarter : AppRestarter {
        @Volatile
        var restarts = 0

        override fun restart() {
            restarts++
        }
    }

    /** The app's schema one version on: [onCreate] makes a new database at that version, [onMigrate] upgrades. */
    private class NextVersionSchema(
        private val onMigrate: (SqlDriver) -> Unit,
        private val onCreate: (SqlDriver) -> Unit = onMigrate,
    ) : SqlSchema<QueryResult.Value<Unit>> {
        private val base = DatabaseFactory.Schema
        override val version: Long = base.version + 1

        override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
            base.create(driver)
            onCreate(driver)
            return QueryResult.Unit
        }

        override fun migrate(
            driver: SqlDriver,
            oldVersion: Long,
            newVersion: Long,
            vararg callbacks: AfterVersion,
        ): QueryResult.Value<Unit> {
            if (newVersion > base.version) onMigrate(driver)
            return QueryResult.Unit
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val LONG_TIMEOUT = 15_000L
        const val BENCH = 37L
        const val SQUAT = 65L
        const val SQLITE_MAGIC_LENGTH = 15
        const val USER_VERSION_OFFSET = 60
        const val NEXT_VERSION_DATABASE = "us5-next-version.db"
        const val TABLE_ADDED_LATER = "SELECT name FROM sqlite_master WHERE name = 'added_later'"
        val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    }
}
