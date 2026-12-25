package app.liftmatrix.android.a11y

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.android.R
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.PausingDatabaseFiles
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.AppRestarter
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
 * User Stories 1, 2 and 5 from start to end as a TalkBack user does them (SC-010, FR-095, FR-096): no touches. Every
 * step finds a node in the merged semantics tree, the tree TalkBack moves through, and uses only what TalkBack can
 * do with it: its click or long-click action (a double tap), typing into it (SetText), one of its custom actions
 * (TalkBack's actions menu), or scrolling its list. The node must be placed, have something to say (its
 * description, or its text), and be in the top window: while a dialog or menu is open, nothing under it can be
 * reached.
 *
 * US5 covers scenarios 5 and 6 through the dialogs: the restore choice's option cards, each one stop that says its
 * title and text; the progress dialog's bar, announced by the title while the work is paused; and the *Add workouts*
 * summary, each count read with its label. As in ImportTest, the file pickers are stubbed and the restart recorded.
 * Accessibility checks run on every interaction.
 */
@RunWith(AndroidJUnit4::class)
class ScreenReaderJourneyTest {
    @get:Rule(order = 0)
    val intents = IntentsRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private val documents = File(context.filesDir, "screen-reader-documents")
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

    /**
     * User Story 1: start a workout, find an exercise, type and save two sets, edit one, comment on one, move one with
     * Move up (FR-096), delete one, go back to the day, add a second exercise, reorder the day's exercises from the
     * selection menu and with a card's own Move up, and write a workout comment.
     */
    @Test
    fun loggingAWorkout() {
        launch()
        activate(hasText(str(R.string.home_start_new_workout)))
        openFromSearch("flat bench", BENCH_NAME)

        type(weightField(), "80")
        type(repsField(), "5")
        activate(hasText(str(R.string.track_save)))
        type(weightField(), "85")
        type(repsField(), "3")
        activate(hasText(str(R.string.track_save)))
        rule.waitUntil(TIMEOUT) { benchSets().size == 2 }
        val second = benchSets().last()

        activate(setRow(1))
        type(repsField(), "6")
        activate(hasText(str(R.string.track_update)))
        rule.waitUntil(TIMEOUT) { benchSets().first().values.reps == 6 }

        activate(hasContentDescription(str(R.string.set_comment_add)) and hasAnyAncestor(setRow(2)))
        type(hasText(str(R.string.workout_comment_hint)) and hasSetTextAction(), "Paused")
        activate(hasText(str(R.string.action_save)))
        rule.waitUntil(TIMEOUT) { comments.setComment(second.id) == "Paused" }

        customAction(setRow(2), str(R.string.a11y_move_up))
        rule.waitUntil(TIMEOUT) { benchSets().map { it.values.reps } == listOf(3, 6) }
        assertEquals("the comment moved with its set", "Paused", comments.setComment(benchSets().first().id))

        activate(setRow(2))
        activate(hasText(str(R.string.track_delete)))
        activate(hasText(str(R.string.track_delete)))
        rule.waitUntil(TIMEOUT) { benchSets().size == 1 }
        assertEquals(85.0, benchSets().single().values.metricWeight, 0.0)
        assertEquals("Paused", comments.setComment(benchSets().single().id))
        assertEquals("no comment is left without its set", 1L, count("SELECT count(*) FROM Comment"))

        activate(hasContentDescription(str(R.string.training_back_to_day)))
        activate(hasContentDescription(str(R.string.home_add_exercise)))
        openFromSearch("barbell squat", SQUAT_NAME)
        type(weightField(), "100")
        type(repsField(), "5")
        activate(hasText(str(R.string.track_save)))
        rule.waitUntil(TIMEOUT) { log.daySets(today).any { it.exerciseId == SQUAT } }
        activate(hasContentDescription(str(R.string.training_back_to_day)))

        longPress(exerciseCard(BENCH_NAME))
        activate(hasContentDescription(str(R.string.selection_more)))
        activate(hasText(str(R.string.a11y_move_down)))
        rule.waitUntil(TIMEOUT) { dayOrder() == listOf(SQUAT, BENCH) }
        customAction(exerciseCard(BENCH_NAME), str(R.string.a11y_move_up))
        rule.waitUntil(TIMEOUT) { dayOrder() == listOf(BENCH, SQUAT) }
        activate(hasContentDescription(str(R.string.selection_exit)))

        activate(hasContentDescription(str(R.string.home_day_options)))
        activate(hasText(str(R.string.day_menu_workout_comment)))
        type(hasText(str(R.string.workout_comment_hint)) and hasSetTextAction(), "Push day")
        activate(hasText(str(R.string.action_save)))
        rule.waitUntil(TIMEOUT) { comments.workoutComment(today) == "Push day" }
    }

    /**
     * User Story 2: a search that matches nothing offers to create the exercise; it gets a category and is saved, a
     * set is logged, its weight unit is changed to pounds with *Convert Existing Values*, and it is deleted after the
     * required confirmation.
     */
    @Test
    fun creatingChangingAndDeletingAnExercise() {
        launch()
        activate(hasText(str(R.string.home_start_new_workout)))
        type(hasSetTextAction(), NEW_NAME)
        activate(hasText(str(R.string.picker_create, NEW_NAME)))
        reach(hasText(str(R.string.exercise_new)))
        reach(hasSetTextAction() and hasText(NEW_NAME))
        activate(hasText(str(R.string.exercise_category)) and hasClickAction())
        activate(hasText(CHEST))
        activate(hasText(str(R.string.action_save)))

        activate(row(NEW_NAME))
        type(weightField(), "20")
        type(repsField(), "10")
        activate(hasText(str(R.string.track_save)))
        rule.waitUntil(TIMEOUT) { newExerciseSets().size == 1 }
        activate(hasContentDescription(str(R.string.training_back_to_day)))

        activate(hasContentDescription(str(R.string.home_add_exercise)))
        type(hasSetTextAction(), NEW_NAME)
        activate(hasContentDescription(str(R.string.picker_row_options, NEW_NAME)))
        activate(hasText(str(R.string.action_edit)))
        reach(hasText(str(R.string.exercise_update)))
        activate(hasText(str(R.string.settings_unit_imperial)))
        activate(hasText(str(R.string.action_save)))
        reach(hasText(str(R.string.unit_change_title)))
        activate(hasText(str(R.string.unit_change_convert)))
        activate(hasText(str(R.string.action_ok)))
        rule.waitUntil(TIMEOUT) { count("SELECT weight_unit_id FROM exercise WHERE name = '$NEW_NAME'") == 2L }
        val kilograms = newExerciseSets().single().values.metricWeight
        assertEquals("the weight is the same, shown in pounds", 20.0, kilograms, 1e-9)
        reach(hasContentDescription(str(R.string.picker_row_options, NEW_NAME)))

        activate(hasContentDescription(str(R.string.picker_row_options, NEW_NAME)))
        activate(hasText(str(R.string.action_delete)))
        reach(hasText(str(R.string.delete_exercise_title, NEW_NAME)))
        activate(hasText(str(R.string.delete_cannot_be_undone)))
        activate(hasText(str(R.string.action_delete)))
        rule.waitUntil(TIMEOUT) { count("SELECT count(*) FROM exercise WHERE name = '$NEW_NAME'") == 0L }
        assertTrue(log.daySets(today).isEmpty())
    }

    /**
     * User Story 5: Settings › Backup reads its notice and saves; then Restore / Import offers the two option cards.
     * *Add workouts* shows its progress bar, announced by the title, and its summary, each count with its label
     * (scenario 5). *Replace all data* asks first, then *Restore* shows *Restoring…* and brings back the moment of
     * backup (scenario 6).
     */
    @Test
    fun backingUpAddingAndReplacing() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        val missing = log.insert(BENCH, today, SetValues(90.0, 5))
        comments.saveSetComment(missing, "Paused")
        koin.get<Recompute>().all() // Records as a restore recalculates them, so the rows compare equal.
        val saved = File(documents, "LiftMatrix_Backup.liftmatrix")
        answer(Intent.ACTION_CREATE_DOCUMENT, saved)
        answer(Intent.ACTION_OPEN_DOCUMENT, saved)
        launch()

        activate(hasText(str(R.string.nav_settings)) and navigationItem())
        activate(hasText(str(R.string.settings_backup)) and hasClickAction())
        reach(hasText(str(R.string.backup_notice)))
        activate(hasText(str(R.string.backup_save)))
        rule.waitUntil(TIMEOUT) { saved.length() > 0 }
        val rowsAtBackup = rows()

        log.delete(missing)
        log.insert(SQUAT, today, SetValues(140.0, 3))
        activate(hasText(str(R.string.settings_restore)) and hasClickAction())
        reach(hasText(str(R.string.restore_choice_title)))
        reach(hasText(saved.name))
        val add = optionCard(R.string.restore_add, str(R.string.restore_add_text))
        val replace = optionCard(
            R.string.restore_replace,
            listOf(str(R.string.restore_replace_text), str(R.string.option_asks_to_confirm)).joinToString(" "),
        )
        reach(add)
        reach(replace)
        files.pauseNextStep()
        activate(add)
        assertProgressAnnounced(R.string.restore_adding, R.string.restore_adding_message)
        files.release()
        reach(hasText(str(R.string.import_added_title)))
        reach(summaryRow(R.string.import_sets_added, 1))
        reach(summaryRow(R.string.import_duplicates_skipped, 1))
        activate(hasText(str(R.string.action_ok)))
        assertEquals(
            listOf(100.0 to null, 90.0 to "Paused"),
            benchSets().map { it.values.metricWeight to comments.setComment(it.id) },
        )
        assertEquals(0, RecordingRestarter.restarts)

        activate(hasText(str(R.string.settings_restore)) and hasClickAction())
        activate(replace)
        reach(hasText(str(R.string.restore_confirm_message, saved.name)))
        files.pauseNextStep()
        activate(hasText(str(R.string.restore_confirm)))
        assertProgressAnnounced(R.string.restore_working, R.string.restore_working_message)
        files.release()
        rule.waitUntil(LONG_TIMEOUT) { RecordingRestarter.restarts == 1 }
        assertEquals(rowsAtBackup, rows())
        assertFalse("the staging copy is deleted", File(RestoreService.stagingPath(files.databasePath)).exists())
    }

    // --- What TalkBack can do -----------------------------------------------------------------------------------

    /**
     * The one node matching [matcher] that TalkBack can move to: placed, in the top window, scrolled into view by its
     * list's own scroll action, and with something to say. A lazy list composes only the rows that fit, and with the
     * keyboard open that can be none of them (the Track tab then shows just the set form). TalkBack moving on scrolls
     * the list to them, so this does too.
     */
    private fun reach(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val placed = runCatching { rule.waitUntil(TIMEOUT) { exists(onTop(matcher)) } }.isSuccess
        if (!placed) {
            val list = hasScrollToNodeAction() and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
            rule.onAllNodes(onTop(list)).onFirst().performScrollToNode(matcher)
            rule.waitUntil(TIMEOUT) { exists(onTop(matcher)) }
        }
        val target = onTop(matcher)
        val node = rule.onNode(target)
        if (exists(target and hasAnyAncestor(hasScrollAction()))) node.performScrollTo()
        val found = node.fetchSemanticsNode()
        assertTrue("TalkBack has something to say for $matcher", spoken(found).isNotBlank())
        assertFalse("$matcher is hidden from TalkBack", SemanticsProperties.InvisibleToUser in found.config)
        return node
    }

    /** A double tap: the node's click action. */
    private fun activate(matcher: SemanticsMatcher) {
        reach(matcher).assert(hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** A double tap and hold: the node's long-click action. */
    private fun longPress(matcher: SemanticsMatcher) {
        reach(matcher).assert(hasLongClickAction()).performSemanticsAction(SemanticsActions.OnLongClick)
        rule.waitForIdle()
    }

    /** Typing with the keyboard into the field TalkBack is on. */
    private fun type(matcher: SemanticsMatcher, text: String) {
        reach(matcher).performTextReplacement(text)
        rule.waitForIdle()
    }

    /** TalkBack's actions menu on the node: the action must be on the node TalkBack is on, not on a parent. */
    private fun customAction(matcher: SemanticsMatcher, label: String) {
        val node = reach(matcher).fetchSemanticsNode()
        val actions = node.config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        val action = actions.firstOrNull { it.label == label }
            ?: throw AssertionError(
                "TalkBack's actions for \"${spoken(node)}\" don't include $label: ${actions.map { it.label }}",
            )
        rule.runOnUiThread { action.action() }
        rule.waitForIdle()
    }

    /** The open menu or dialog, which is all TalkBack can reach while it is open, else the screen. */
    private fun onTop(matcher: SemanticsMatcher): SemanticsMatcher {
        val window = listOf(isPopup(), isDialog()).firstOrNull { exists(it) }
        val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }
        return if (window == null) matcher and placed else matcher and placed and hasAnyAncestor(window)
    }

    /** What TalkBack reads for a node: its description, or else its text and typed text. */
    private fun spoken(node: SemanticsNode): String {
        val config = node.config
        val description = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        val text = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)
        return description.ifEmpty { text }.joinToString(" ").trim()
    }

    private fun exists(matcher: SemanticsMatcher): Boolean = rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    // --- Steps and checks ---------------------------------------------------------------------------------------

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    /** In the picker: types [search], then opens [name] from the matches. */
    private fun openFromSearch(search: String, name: String) {
        type(hasSetTextAction(), search)
        activate(row(name))
        reach(hasText(str(R.string.track_save)))
    }

    /** The progress dialog while the work is paused: the bar says the title, and the status can be read. */
    private fun assertProgressAnnounced(@StringRes title: Int, @StringRes status: Int) {
        assertTrue("the work paused at its first file step", files.awaitPaused())
        reach(hasText(str(title)))
        reach(hasText(str(status)))
        val bar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        reach(hasContentDescription(str(title)) and bar)
    }

    /** An option card: one stop, a button, that says its title and then its text. */
    private fun optionCard(@StringRes title: Int, text: String): SemanticsMatcher =
        hasContentDescription(str(R.string.sentence_then, str(title), text)) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    /** A summary row: its label and its number are read together. */
    private fun summaryRow(@StringRes label: Int, count: Int): SemanticsMatcher =
        hasText(str(label)) and hasText(count.toString())

    /** A set row, by its spoken label: "Set 3, 80 kg, 5 reps". */
    private fun setRow(number: Int): SemanticsMatcher {
        val prefix = str(R.string.set_row_number, number) + ","
        return SemanticsMatcher("set row $number") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true
        }
    }

    /** A picker row: the search field holds the same text, but can't be a row. */
    private fun row(name: String): SemanticsMatcher = hasText(name) and hasClickAction() and !hasSetTextAction()

    private fun hasLongClickAction() = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun exerciseCard(name: String): SemanticsMatcher = hasText(name) and hasLongClickAction()

    private fun weightField() = hasContentDescription("${str(R.string.field_weight)} (kg)") and hasSetTextAction()

    private fun repsField() = hasContentDescription(str(R.string.field_reps)) and hasSetTextAction()

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)


    private fun answer(action: String, file: File) {
        intending(hasAction(action))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))))
    }

    // --- Data ---------------------------------------------------------------------------------------------------

    private fun benchSets() = log.daySets(today).filter { it.exerciseId == BENCH }

    private fun newExerciseSets() = log.daySets(today).filter {
        it.exerciseId == count("SELECT _id FROM exercise WHERE name = '$NEW_NAME'")
    }

    private fun dayOrder(): List<Long> = log.daySets(today).map { it.exerciseId }.distinct()

    private fun driver(): SqlDriver = koin.get()

    private fun count(sql: String): Long = FreshInstall.strings(driver(), sql).singleOrNull()?.toLong() ?: 0L

    /** Every table's rows as SQL literals, by rowid. */
    private fun rows(): Map<String, List<String>> =
        FreshInstall.strings(driver(), "SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")
            .associateWith { table ->
                val columns =
                    FreshInstall.strings(driver(), "SELECT name FROM pragma_table_info('$table') ORDER BY cid")
                val row = columns.joinToString(" || ',' || ") { "quote(\"$it\")" }
                FreshInstall.strings(driver(), "SELECT $row FROM \"$table\" ORDER BY rowid")
            }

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
        const val LONG_TIMEOUT = 20_000L

        // Seeded rows (docs/seed-data.md).
        const val BENCH = 37L
        const val SQUAT = 65L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val SQUAT_NAME = "Barbell Squat"
        const val CHEST = "Chest"
        const val NEW_NAME = "Cable Incline Fly"
    }
}
