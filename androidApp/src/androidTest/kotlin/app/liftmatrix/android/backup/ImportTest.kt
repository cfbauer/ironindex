package app.liftmatrix.android.backup

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FitNotesFiles
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.PausingDatabaseFiles
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.DroppedKind
import app.liftmatrix.core.backup.FitNotesFixture
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.AppRestarter
import app.liftmatrix.core.platform.DatabaseFiles
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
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
 * Settings › Restore / Import on a device, through the app: User Story 12 scenarios 1–6 (a FitNotes backup replaced or
 * added, a same-named exercise of another type, adding twice, refusals, a kept workout comment) and User Story 5
 * scenarios 5–6 (*Add workouts* and *Replace all data* for a Lift Matrix backup). Each run goes through the dialogs of
 * design "Restore / Import — states 1 and 2": the choice, *Replace all data*'s confirmation, progress and the *Add
 * workouts* summary.
 *
 * The FitNotes file comes from the shared tests' builder ([FitNotesFixture], compiled in from
 * `shared/src/commonFixtures`), so the device sees the rows the conversion tests check rule by rule (SC-011). Its
 * work is paused at the first file step after the choice, so the progress dialog can be checked before it ends. As in
 * BackupRestoreTest, the file picker is stubbed and the app restart is recorded instead of performed. Accessibility
 * checks run on every interaction (SC-010).
 */
@RunWith(AndroidJUnit4::class)
class ImportTest {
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
    private val documents = File(context.filesDir, "import-test-documents")
    private val files = PausingDatabaseFiles(koin.get())

    @Before
    fun setUp() {
        FreshInstall.reset()
        koin.loadModules(
            listOf(
                module {
                    single<AppRestarter> { RecordingRestarter }
                    single { RestoreService(files, get(), get(), get(), RecordingRestarter, get()) }
                },
            ),
            allowOverride = true,
        )
        RecordingRestarter.restarts = 0
        documents.deleteRecursively()
        documents.mkdirs()
    }

    @After
    fun releaseAnyPausedWork() {
        files.release()
    }

    // --- FitNotes (User Story 12) -------------------------------------------------------------------------------

    /**
     * US12 scenario 1: *Import FitNotes backup* names the file, *Replace all data* asks first and changes nothing until
     * *Import*, shows *Importing…*, and the converted file replaces everything: sets, comments, workout times and
     * measurement records as in the file, settings mapped, records recalculated, and the app restarts.
     */
    @Test
    fun aFitNotesBackupReplacesAllDataAfterTheConfirmation() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        val source = fitNotesFile()
        val rowsBefore = rows()
        launch()

        pickThroughSettings(source)
        waitFor(hasText(str(R.string.import_choice_title)))
        rule.onNodeWithText(source.name).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.restore_add)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.restore_choice_note)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.restore_replace)).performClick()

        waitFor(hasText(str(R.string.import_confirm_title)))
        rule.onNodeWithText(str(R.string.restore_confirm_message, source.name)).assertIsDisplayed()
        assertEquals("nothing changes before the confirmation", rowsBefore, rows())
        files.pauseNextStep()
        rule.onNode(hasText(str(R.string.import_confirm)) and hasAnyAncestor(isDialog())).performClick()

        assertProgressShown(R.string.import_working, R.string.restore_working_message)
        files.release()
        rule.waitUntil(LONG_TIMEOUT) { RecordingRestarter.restarts == 1 }

        assertLiveDataIsTheConvertedFile(source)
        runBlocking {
            assertEquals("IMPERIAL", preferences.get(PrefKeys.UNIT_SYSTEM))
            assertEquals("DARK", preferences.get(PrefKeys.APP_THEME))
        }
        assertNoStagingCopy()
    }

    /**
     * US12 scenarios 2, 3 and 6: *Add workouts* runs at once with *Adding workouts…*, sets go to the exercise of the
     * same name, a same-named exercise of another type is created as "Name (2)", missing exercises and categories are
     * created, the Lift Matrix workout comment is kept, settings and routines stay, and the summary shows what was
     * added and what was not imported. No restart.
     */
    @Test
    fun addingAFitNotesBackupPutsSetsOnExercisesWithTheSameName() {
        val deadlift = exercise("Deadlift", BACK, type = WEIGHT_AND_REPS)
        exercise("Running", CARDIO, type = WEIGHT_AND_REPS) // FitNotes' Running is a distance and time exercise.
        comments.saveWorkoutComment(JANUARY_5, "Live comment")
        database.routineQueries.insertRoutine("Live routine", null)
        runBlocking { preferences.set(PrefKeys.KEEP_SCREEN_ON, true) }
        val before = counts()
        val source = fitNotesFile()
        launch()

        addThroughSettings(source, R.string.import_choice_title)

        rule.onNodeWithText(str(R.string.import_added_title)).assertIsDisplayed()
        val added = counts() - before
        assertTrue(added.sets > 0)
        assertCount(R.string.import_sets_added, added.sets)
        assertCount(R.string.import_exercises_created, added.exercises)
        if (added.categories > 0) assertCount(R.string.import_categories_created, added.categories)
        assertCount(R.string.import_records_added, added.records)
        rule.onNodeWithText(str(R.string.import_renamed_note)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_not_imported)).performScrollTo().assertIsDisplayed()
        assertCount(R.string.import_workout_comments_kept, 1)
        assertCount(R.string.import_dropped_sets, dropped(DroppedKind.SETS))
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
        waitUntilGone(hasText(str(R.string.import_added_title)))

        assertEquals(
            "the file's Deadlift set is on the Lift Matrix Deadlift",
            listOf("'2026-01-05',180.0,3"),
            live(
                "SELECT quote(date) || ',' || metric_weight || ',' || reps FROM training_log " +
                    "WHERE exercise_id = $deadlift",
            ),
        )
        assertEquals(
            listOf("Running (2),$DISTANCE_AND_TIME,'2026-01-08'"),
            live(
                "SELECT e.name || ',' || e.exercise_type_id || ',' || quote(t.date) FROM exercise e " +
                    "JOIN training_log t ON t.exercise_id = e._id WHERE e.name = 'Running (2)'",
            ),
        )
        assertEquals(listOf("Live comment"), live("SELECT comment FROM WorkoutComment WHERE date = '2026-01-05'"))
        assertEquals(listOf("Live routine"), live("SELECT name FROM Routine"))
        assertTrue(runBlocking { preferences.get(PrefKeys.KEEP_SCREEN_ON) })
        assertEquals(0, RecordingRestarter.restarts)
        assertNoStagingCopy()
    }

    /** US12 scenario 4: adding the same FitNotes backup again adds nothing, and the summary says so. */
    @Test
    fun addingTheSameFitNotesBackupAgainAddsNothing() {
        val source = fitNotesFile()
        val before = counts()
        launch()
        addThroughSettings(source, R.string.import_choice_title)
        rule.onNodeWithText(str(R.string.import_added_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
        val firstAdded = (counts() - before).sets
        val rowsAfterFirst = rows()

        addThroughSettings(source, R.string.import_choice_title)

        rule.onNodeWithText(str(R.string.import_nothing_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.import_nothing_message)).assertIsDisplayed()
        assertCount(R.string.import_duplicates_skipped, firstAdded)
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
        assertEquals(rowsAfterFirst, rows())
        assertNoStagingCopy()
    }

    /**
     * US12 scenario 5: a FitNotes file missing a required column is refused naming it, and a file that is neither
     * kind is refused too. Nothing changes and no staging copy is left.
     */
    @Test
    fun aFileThatIsNeitherKindOrMissesARequiredColumnIsRefused() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        val missing = "training_log.reps"
        val incomplete = fitNotesFile("Old_FitNotes.fitnotes", without = setOf(missing))
        val notes = File(documents, "notes.txt").apply { writeText("Squat 140 x 3") }
        val rowsBefore = rows()
        launch()

        pickThroughSettings(incomplete)
        waitFor(hasText(str(R.string.restore_fitnotes_missing_column, missing)))
        rule.onNodeWithText(str(R.string.restore_failed_title)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.action_ok)).performClick()

        pickThroughSettings(notes)
        waitFor(hasText(str(R.string.restore_not_a_backup)))
        rule.onNodeWithText(str(R.string.action_ok)).performClick()

        assertEquals(rowsBefore, rows())
        assertEquals(0, RecordingRestarter.restarts)
        assertNoStagingCopy()
    }

    // --- Lift Matrix backups (User Story 5) -----------------------------------------------------------------------

    /**
     * US5 scenario 5: *Add workouts* from a Lift Matrix backup that shares a workout with the current data adds the
     * missing set with its comment, skips the duplicate, keeps the current workout comment, settings and routines,
     * and the summary says so.
     */
    @Test
    fun addingALiftMatrixBackupAddsOnlyWhatIsMissing() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        val missing = log.insert(BENCH, today, SetValues(90.0, 5))
        comments.saveSetComment(missing, "Paused")
        comments.saveWorkoutComment(today, "Push day")
        database.routineQueries.insertRoutine("From the backup", null)
        val backup = liftMatrixFile()

        FreshInstall.reset()
        log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(SQUAT, today, SetValues(140.0, 3))
        comments.saveWorkoutComment(today, "Live comment")
        database.routineQueries.insertRoutine("Live routine", null)
        runBlocking { preferences.set(PrefKeys.KEEP_SCREEN_ON, true) }
        launch()

        addThroughSettings(backup, R.string.restore_choice_title)

        rule.onNodeWithText(str(R.string.import_added_title)).assertIsDisplayed()
        assertCount(R.string.import_sets_added, 1)
        assertCount(R.string.import_duplicates_skipped, 1)
        assertCount(R.string.import_workout_comments_kept, 1)
        rule.onNodeWithText(str(R.string.action_ok)).performClick()

        assertEquals(
            listOf("$BENCH,100.0,5,", "$BENCH,90.0,5,Paused", "$SQUAT,140.0,3,"),
            live(
                "SELECT t.exercise_id || ',' || t.metric_weight || ',' || t.reps || ',' || ifnull(c.comment, '') " +
                    "FROM training_log t LEFT JOIN Comment c ON c.owner_id = t._id ORDER BY t.exercise_id, t._id",
            ),
        )
        assertEquals(listOf("Live comment"), live("SELECT comment FROM WorkoutComment"))
        assertEquals(listOf("Live routine"), live("SELECT name FROM Routine"))
        assertTrue(runBlocking { preferences.get(PrefKeys.KEEP_SCREEN_ON) })
        assertEquals(0, RecordingRestarter.restarts)
        assertNoStagingCopy()
    }

    /**
     * US5 scenario 6: *Replace all data* shows its confirmation before anything changes, *Cancel* there changes
     * nothing, and *Restore* shows *Restoring…* and brings back the moment of backup, as scenario 1.
     */
    @Test
    fun replacingAllDataAsksFirstAndCancelChangesNothing() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        koin.get<Recompute>().all() // Records as a restore recalculates them, so the rows compare equal.
        val backup = liftMatrixFile()
        val rowsAtBackup = rows()
        log.insert(SQUAT, today, SetValues(140.0, 3))
        val rowsBefore = rows()
        launch()

        pickThroughSettings(backup)
        waitFor(hasText(str(R.string.restore_choice_title)))
        rule.onNodeWithText(str(R.string.restore_replace)).performClick()
        waitFor(hasText(str(R.string.restore_confirm_title)))
        rule.onNodeWithText(str(R.string.restore_confirm_message, backup.name)).assertIsDisplayed()
        assertEquals(rowsBefore, rows())
        rule.onNode(hasText(str(R.string.action_cancel)) and hasAnyAncestor(isDialog())).performClick()
        waitUntilGone(hasText(str(R.string.restore_confirm_title)))
        rule.waitUntil(TIMEOUT) { !stagingCopy().exists() }
        assertEquals(rowsBefore, rows())
        assertEquals(0, RecordingRestarter.restarts)

        pickThroughSettings(backup)
        waitFor(hasText(str(R.string.restore_choice_title)))
        rule.onNodeWithText(str(R.string.restore_replace)).performClick()
        waitFor(hasText(str(R.string.restore_confirm_title)))
        files.pauseNextStep()
        rule.onNode(hasText(str(R.string.restore_confirm)) and hasAnyAncestor(isDialog())).performClick()

        assertProgressShown(R.string.restore_working, R.string.restore_working_message)
        files.release()
        rule.waitUntil(LONG_TIMEOUT) { RecordingRestarter.restarts == 1 }
        assertEquals(rowsAtBackup, rows())
        assertNoStagingCopy()
    }

    /**
     * T298: a backup saved before the rename, as `IronIndex_Backup.ironindex`, still adds and restores. The app knows
     * a backup by its contents, never by its name, and the picker offers every file.
     */
    @Test
    fun aBackupNamedBeforeTheRenameStillAddsAndRestores() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(BENCH, today, SetValues(90.0, 5))
        koin.get<Recompute>().all() // Records as a restore recalculates them, so the rows compare equal.
        val old = liftMatrixFile(name = "IronIndex_Backup.ironindex")
        val rowsAtBackup = rows()

        FreshInstall.reset()
        log.insert(SQUAT, today, SetValues(140.0, 3))
        launch()

        addThroughSettings(old, R.string.restore_choice_title)
        rule.onNodeWithText(str(R.string.import_added_title)).assertIsDisplayed()
        assertCount(R.string.import_sets_added, 2)
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
        assertEquals(
            listOf("$BENCH,100.0,5", "$BENCH,90.0,5", "$SQUAT,140.0,3"),
            live(
                "SELECT exercise_id || ',' || metric_weight || ',' || reps FROM training_log " +
                    "ORDER BY exercise_id, metric_weight DESC",
            ),
        )

        pickThroughSettings(old)
        waitFor(hasText(str(R.string.restore_choice_title)))
        rule.onNodeWithText(str(R.string.restore_replace)).performClick()
        waitFor(hasText(str(R.string.restore_confirm_message, old.name)))
        rule.onNode(hasText(str(R.string.restore_confirm)) and hasAnyAncestor(isDialog())).performClick()
        rule.waitUntil(LONG_TIMEOUT) { RecordingRestarter.restarts == 1 }
        assertEquals(rowsAtBackup, rows())
        assertNoStagingCopy()
    }

    // --- Steps --------------------------------------------------------------------------------------------------

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    /** Settings › Restore / Import with the file picker answering [file]. */
    private fun pickThroughSettings(file: File) {
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))))
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.settings_restore)).performScrollTo().performClick()
    }

    /**
     * Picks [file], checks the choice dialog's [title], then *Add workouts*: the progress dialog is checked while the
     * work is paused, and the step ends when the summary is shown.
     */
    private fun addThroughSettings(file: File, @StringRes title: Int) {
        pickThroughSettings(file)
        waitFor(hasText(str(title)))
        rule.onNodeWithText(file.name).assertIsDisplayed()
        files.pauseNextStep()
        rule.onNodeWithText(str(R.string.restore_add)).performClick()
        assertProgressShown(R.string.restore_adding, R.string.restore_adding_message)
        files.release()
        waitFor(hasText(str(R.string.import_added_title)) or hasText(str(R.string.import_nothing_title)))
    }

    /** The progress dialog with [title] and [status], and its bar a progress bar named by the title (TalkBack). */
    private fun assertProgressShown(@StringRes title: Int, @StringRes status: Int) {
        assertTrue("the work paused at its first file step", files.awaitPaused())
        waitFor(hasText(str(title)))
        rule.onNodeWithText(str(status)).assertIsDisplayed()
        rule.onNode(
            hasContentDescription(str(title)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
        ).assertIsDisplayed()
    }

    /** The summary row [label] reads [count]: label and number are one node to screen readers. */
    private fun assertCount(@StringRes label: Int, count: Int) {
        rule.onNode(hasText(str(label)) and hasText(count.toString())).performScrollTo().assertIsDisplayed()
    }

    /**
     * The live data after *Replace all data* with the FitNotes [source]: every set, set comment, workout time and
     * measurement record is the file's, only the rows Lift Matrix can't hold are missing, workout comments are joined
     * per date, legacy body weights became records, and records are recalculated.
     */
    private fun assertLiveDataIsTheConvertedFile(source: File) {
        withSource(source) { fitNotes ->
            val sets = live(SETS)
            assertTrue("every set is the file's", fitNotes.strings(SETS).containsAll(sets))
            assertEquals(dropped(DroppedKind.SETS), fitNotes.strings(SETS).size - sets.size)
            val setComments = live(SET_COMMENTS)
            assertTrue("every set comment is the file's", fitNotes.strings(SET_COMMENTS).containsAll(setComments))
            assertEquals(
                dropped(DroppedKind.COMMENTS) + dropped(DroppedKind.COMMENTS_ON_DELETED_SETS),
                fitNotes.strings(SET_COMMENTS).size - setComments.size,
            )
            assertTrue(
                "every workout time is the file's",
                fitNotes.strings(WORKOUT_TIMES).containsAll(live(WORKOUT_TIMES)),
            )
            assertEquals(listOf("2026-01-05", "2026-01-08"), live("SELECT workout_date FROM WorkoutTime ORDER BY 1"))

            val lastFileRecord = fitNotes.strings("SELECT max(_id) FROM MeasurementRecord").single()
            val records = live("$RECORDS WHERE _id <= $lastFileRecord ORDER BY _id")
            assertTrue("every record is the file's", fitNotes.strings("$RECORDS ORDER BY _id").containsAll(records))
            assertEquals(
                "the legacy body weight rows become records",
                listOf("'2026-01-19'", "'2026-01-26'", "'2026-01-26'"),
                live("SELECT quote(date) FROM MeasurementRecord WHERE _id > $lastFileRecord ORDER BY _id"),
            )
        }
        assertEquals(
            listOf("'2026-01-05','Good session\n\nGym was busy'", "'2026-01-12','Deload next week'"),
            live("SELECT quote(date) || ',' || quote(comment) FROM WorkoutComment ORDER BY date"),
        )
        assertEquals(
            listOf("Chest", "Back", "Legs", "Chest (2)", "Category (2)", "Cardio"),
            live("SELECT name FROM Category ORDER BY _id"),
        )
        assertEquals(
            FitNotesFixture.RECOMPUTED_RECORDS.sorted().map { it.toString() },
            live("SELECT _id FROM training_log WHERE is_personal_record = 1 ORDER BY _id"),
        )
    }

    // --- Files and data -----------------------------------------------------------------------------------------

    /** The FitNotes fixture written as a FitNotes file would be, without Android's `android_metadata` table. */
    private fun fitNotesFile(name: String = "FitNotes_Backup.fitnotes", without: Set<String> = emptySet()): File =
        FitNotesFiles.write(File(documents, name), without)

    /** A backup of the current data, as Save Backup writes it, saved as [name]. */
    private fun liftMatrixFile(name: String = "LiftMatrix_Backup.liftmatrix"): File = File(documents, name).apply {
        writeBytes(runBlocking { koin.get<BackupCreator>().create(includeTimestamp = false) }.bytes)
    }

    /** Runs [block] with the FitNotes file [source] open to read. */
    private fun withSource(source: File, block: (SQLiteDatabase) -> Unit) {
        SQLiteDatabase.openDatabase(
            source.path,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        ).use(block)
    }

    private fun SQLiteDatabase.strings(sql: String): List<String> = rawQuery(sql, null).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0).orEmpty()) }
    }

    private fun live(sql: String): List<String> = FreshInstall.strings(koin.get(), sql)

    private fun dropped(kind: DroppedKind): Int = FitNotesFixture.DROPPED.getValue(kind)

    private fun exercise(name: String, category: Long, type: Int): Long = database.transactionWithResult {
        database.exerciseQueries.insert(name, category, type, null, 0)
        database.exerciseQueries.lastInsertedId().executeAsOne()
    }

    private data class Counts(val sets: Int, val exercises: Int, val categories: Int, val records: Int) {
        operator fun minus(other: Counts) = Counts(
            sets - other.sets,
            exercises - other.exercises,
            categories - other.categories,
            records - other.records,
        )
    }

    private fun counts(): Counts {
        fun count(table: String) = live("SELECT count(*) FROM $table").single().toInt()
        return Counts(count("training_log"), count("exercise"), count("Category"), count("MeasurementRecord"))
    }

    private fun stagingCopy(): File = File(RestoreService.stagingPath(files.databasePath))

    private fun assertNoStagingCopy() {
        assertFalse("the staging copy is deleted", stagingCopy().exists())
    }

    /** Every table's rows as SQL literals, by rowid: row-for-row comparison of the whole database. */
    private fun rows(driver: SqlDriver = koin.get()): Map<String, List<String>> =
        FreshInstall.strings(driver, "SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")
            .associateWith { table ->
                val columns = FreshInstall.strings(driver, "SELECT name FROM pragma_table_info('$table') ORDER BY cid")
                val row = columns.joinToString(" || ',' || ") { "quote(\"$it\")" }
                FreshInstall.strings(driver, "SELECT $row FROM \"$table\" ORDER BY rowid")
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

    private companion object {
        const val TIMEOUT = 5_000L
        const val LONG_TIMEOUT = 15_000L
        const val BENCH = 37L
        const val SQUAT = 65L
        const val BACK = 5L
        const val CARDIO = 11L
        const val WEIGHT_AND_REPS = 0
        const val DISTANCE_AND_TIME = 1
        val JANUARY_5 = LocalDate(2026, 1, 5)

        /** The columns a FitNotes set and a Lift Matrix set share, as the same literals on both sides. */
        const val SETS = "SELECT _id || ',' || exercise_id || ',' || quote(date) || ',' || " +
            "CAST(metric_weight AS REAL) || ',' || reps || ',' || CAST(distance AS REAL) || ',' || " +
            "duration_seconds || ',' || (is_complete <> 0) || ',' || (is_pending_update <> 0) " +
            "FROM training_log ORDER BY _id"
        const val SET_COMMENTS = "SELECT _id || ',' || owner_id || ',' || quote(comment) FROM Comment ORDER BY _id"
        const val WORKOUT_TIMES =
            "SELECT quote(workout_date) || ',' || quote(start_date_time) FROM WorkoutTime ORDER BY _id"
        const val RECORDS = "SELECT _id || ',' || quote(date) || ',' || CAST(value AS REAL) FROM MeasurementRecord"
    }

}
