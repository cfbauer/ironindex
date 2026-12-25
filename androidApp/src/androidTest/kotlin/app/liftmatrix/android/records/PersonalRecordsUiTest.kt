package app.liftmatrix.android.records

import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * User Story 3 acceptance scenarios 1–5 through the real app: sets logged on the Track tab get the trophy and
 * "personal record" in their spoken description as records change, the History tab shows estimated 1RM, and Settings
 * recalculates records. The accessibility checks are on for every interaction (SC-010). Each test resets the debug
 * app's data to a fresh install first.
 */
@RunWith(AndroidJUnit4::class)
class PersonalRecordsUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()

    @Before
    fun reset() = FreshInstall.reset()

    /** Scenarios 1–3: a first set is a PR, a heavier one takes it, and deleting that hands it back. */
    @Test
    fun recordsFollowSavesAndDeletes() {
        launch()
        openFromPicker(BENCH_NAME)

        logWeightAndReps("100", "5")
        waitFor(record(1))

        logWeightAndReps("105", "5")
        waitFor(record(2))
        rule.onNode(record(1)).assertDoesNotExist()
        assertEquals(listOf(false, true), flags())

        rule.onNode(setRow(2)).performClick()
        rule.onNodeWithText(str(R.string.track_delete)).performClick()
        // The confirmation's Delete, not the training screen's, which has the same label.
        rule.onNode(hasText(str(R.string.track_delete)) and hasAnyAncestor(isDialog())).performClick()
        waitFor(record(1))
        assertEquals(listOf(true), flags())
    }

    /** Scenario 5: a longer time takes the record; an equal time logged later does not. */
    @Test
    fun aTimeOnlyRecordGoesToTheLongestEarliestSet() {
        launch()
        openFromPicker(PLANK_NAME)

        logTime(minutes = "1", seconds = "30")
        waitFor(record(1))
        logTime(minutes = "1", seconds = "35")
        waitFor(record(2))
        logTime(minutes = "1", seconds = "35")
        waitFor(setRow(3))

        rule.onNode(record(1)).assertDoesNotExist()
        rule.onNode(record(3)).assertDoesNotExist()
        assertEquals(listOf(false, true, false), flags())
    }

    /** Scenario 4: the History tab shows estimated 1RM for a set and the best one for the day. */
    @Test
    fun historyShowsEstimatedOneRepMax() {
        val lastWeek = today.minus(DatePeriod(days = 7))
        log.insert(BENCH, lastWeek, SetValues(100.0, 5)) // 100 / (1.0278 − 0.0278 × 5) = 112.51
        log.insert(BENCH, lastWeek, SetValues(90.0, 8)) // 90 / (1.0278 − 0.0278 × 8) = 111.66
        launch()
        openFromPicker(BENCH_NAME)
        rule.onNodeWithText(str(R.string.training_tab_history)).performClick()

        rule.onNode(setRow(1)).performClick()
        rule.onNodeWithText(str(R.string.stat_estimated_1rm)).assertExists()
        rule.onNodeWithText("112.5").assertExists()
        rule.onNodeWithText(str(R.string.action_close)).performClick()

        val locale = context.resources.configuration.locales[0]
        val date = formatLongDate(lastWeek, includeYear = lastWeek.year != today.year, locale)
        rule.onNodeWithContentDescription(
            str(R.string.history_day_description, date, plural(R.plurals.sets_count, 2)),
        ).performClick()
        rule.onNodeWithText(str(R.string.stat_best_estimated_1rm)).assertExists()
        rule.onNodeWithText("112.5").assertExists()
    }

    /** Turning Track Personal Records back on offers to calculate, and calculating fixes the flags (Detail §12). */
    @Test
    fun turningTrackingOnOffersToCalculateRecords() {
        runBlocking { preferences.set(PrefKeys.TRACK_PERSONAL_RECORDS, false) }
        val set = log.insert(BENCH, today.minus(DatePeriod(days = 1)), SetValues(100.0, 5)) // not flagged
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()

        rule.onNode(hasText(str(R.string.settings_track_records)) and isToggleable()).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.records_offer_confirm)).performClick()

        waitFor(hasText(str(R.string.records_calculated)))
        assertEquals(true, log.setById(set)!!.isPersonalRecord)
        assertEquals(true, runBlocking { preferences.get(PrefKeys.TRACK_PERSONAL_RECORDS) })
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    private fun openFromPicker(name: String) {
        rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        rule.onNode(hasScrollToNodeAction() and verticalList()).performScrollToNode(hasText(name))
        rule.onNodeWithText(name).performClick()
        waitFor(hasText(saveLabel()))
    }

    private fun logWeightAndReps(weight: String, reps: String) {
        rule.onNodeWithContentDescription("${str(R.string.field_weight)} (kg)").performTextReplacement(weight)
        rule.onNodeWithContentDescription(str(R.string.field_reps)).performTextReplacement(reps)
        save()
    }

    /** A part of the time card, by its spoken name ("Minutes"). */
    private fun timeField(@StringRes name: Int) = hasSetTextAction() and hasContentDescription(str(name))

    private fun logTime(minutes: String, seconds: String) {
        rule.onNode(timeField(R.string.field_minutes)).performTextReplacement(minutes)
        rule.onNode(timeField(R.string.field_seconds)).performTextReplacement(seconds)
        save()
    }

    private fun save() {
        val before = log.daySets(today).size
        // With the keyboard open the screen ends at its top, so Save may need a scroll first, as by hand (T294).
        rule.onNodeWithText(saveLabel()).performScrollTo().performClick()
        rule.waitUntil(TIMEOUT) { log.daySets(today).size == before + 1 }
    }

    /** Today's sets' PR flags, in order. */
    private fun flags(): List<Boolean> = log.daySets(today).sortedBy { it.id }.map { it.isPersonalRecord }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** A set row, by its spoken label: "Set 3, 80 kg, 5 reps". */
    private fun setRow(number: Int): SemanticsMatcher {
        val prefix = str(R.string.set_row_number, number) + ","
        return SemanticsMatcher("set row $number") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true
        }
    }

    /**
     * A set row marked as a record: "personal record" in its spoken description. The trophy, its only visible mark
     * besides the fill (spec.md Session 2026-12-16), is decorative and has no node of its own.
     */
    private fun record(number: Int): SemanticsMatcher {
        val spoken = str(R.string.set_row_pr_description)
        return setRow(number) and SemanticsMatcher("says $spoken") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains(spoken) } == true
        }
    }

    private fun verticalList(): SemanticsMatcher = SemanticsMatcher("vertical list") { node ->
        val info = node.config.getOrNull(SemanticsProperties.CollectionInfo)
        info != null && info.columnCount == 1 && info.rowCount > 1
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun saveLabel() = str(R.string.track_save)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    private companion object {
        const val TIMEOUT = 5_000L

        // Seeded exercises (docs/seed-data.md).
        const val BENCH = 37L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val PLANK_NAME = "Plank"
    }
}
