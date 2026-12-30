package app.liftmatrix.android.calendar

import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * User Story 4 acceptance scenarios 1–4 through the real app: copy a past workout, move one whole or in part, filter
 * the calendar by exercise, and delete a date range of history. The accessibility checks are on for every interaction
 * (SC-010). Each test resets the debug app's data to a fresh install first.
 */
@RunWith(AndroidJUnit4::class)
class HistoryTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = context.resources.configuration.locales[0]
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val database: LiftMatrixDb = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val currentDay: CurrentDay = koin.get()
    private val today: LocalDate = currentDay.today()

    @Before
    fun reset() = FreshInstall.reset()

    /** Scenario 1: copies are planned sets, records are rechecked, and only the chosen extras come along. */
    @Test
    fun copyingAPastWorkoutAddsPlannedSetsAndOnlyTheChosenExtras() {
        val yesterday = today.minus(DatePeriod(days = 1))
        val heavy = log.insert(BENCH, yesterday, SetValues(100.0, 5))
        log.insert(BENCH, yesterday, SetValues(90.0, 5))
        koin.get<Recompute>().exercise(BENCH)
        comments.saveSetComment(heavy, "Paused")
        comments.saveWorkoutComment(yesterday, "Grip held")
        workoutTime(yesterday)
        comments.saveWorkoutComment(today, "Old note") // Today has no sets, so Home shows Copy Previous Workout.
        launch()

        rule.onNodeWithText(str(R.string.home_copy_previous)).performClick()
        rule.onNodeWithText(str(R.string.transfer_copy)).performClick()
        rule.onNode(hasText(str(R.string.transfer_option_workout_comment)) and isToggleable()).performClick()
        rule.onNodeWithText(str(R.string.transfer_copy)).performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(today).size == 2 }
        val copies = log.daySets(today).sortedBy { it.id }
        assertEquals(listOf(100.0, 90.0), copies.map { it.values.metricWeight })
        assertTrue("copies are planned", copies.all { it.isPending })
        assertFalse("planned sets are never records", copies.any { it.isPersonalRecord })
        assertTrue("the original keeps its record", log.setById(heavy)!!.isPersonalRecord)
        assertEquals("Grip held", comments.workoutComment(today))
        assertTrue("set comments weren't chosen", comments.setCommentsOnDate(today).isEmpty())
        assertNull("the time wasn't chosen", time(today))
        assertTrue("the choice is remembered", runBlocking { preferences.get(PrefKeys.COPY_WORKOUT_COMMENTS) })
    }

    /** Scenario 2: a whole workout keeps its sets' ids and takes its comment and time to the new date. */
    @Test
    fun movingAWholeWorkoutCarriesItsCommentAndTime() {
        val (from, to) = moveDates()
        val ids = listOf(log.insert(BENCH, from, SetValues(100.0, 5)), log.insert(BENCH, from, SetValues(90.0, 5)))
        comments.saveWorkoutComment(from, "Grip held")
        workoutTime(from)
        currentDay.set(from)
        launch()

        openMove(to)
        rule.onNodeWithText(str(R.string.transfer_move)).performClick()
        waitFor(hasText(str(R.string.transfer_option_workout_comment)))
        rule.onNodeWithText(str(R.string.transfer_move)).performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(to).size == 2 }
        assertEquals(ids, log.daySets(to).map { it.id }.sorted())
        assertTrue(log.daySets(from).isEmpty())
        assertEquals("Grip held", comments.workoutComment(to))
        assertNull(comments.workoutComment(from))
        assertEquals("$to 18:00:00", time(to))
        assertNull(time(from))
    }

    /** Scenario 2: when sets stay behind, so do the workout comment and time. */
    @Test
    fun movingPartOfAWorkoutLeavesItsCommentAndTime() {
        val (from, to) = moveDates()
        val moved = log.insert(BENCH, from, SetValues(100.0, 5))
        val stays = log.insert(BENCH, from, SetValues(90.0, 5))
        comments.saveWorkoutComment(from, "Grip held")
        workoutTime(from)
        currentDay.set(from)
        launch()

        openMove(to)
        rule.onNode(hasText("90", substring = true) and isToggleable()).performClick()
        rule.onNodeWithText(str(R.string.transfer_move)).performClick()
        waitFor(hasText(str(R.string.transfer_move_message, longDate(to, includeYear = to.year != today.year))))
        rule.onNode(hasText(str(R.string.transfer_option_workout_comment))).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.transfer_move)).performClick()

        rule.waitUntil(TIMEOUT) { log.daySets(to).size == 1 }
        assertEquals(listOf(moved), log.daySets(to).map { it.id })
        assertEquals(listOf(stays), log.daySets(from).map { it.id })
        assertEquals("Grip held", comments.workoutComment(from))
        assertNull(comments.workoutComment(to))
        assertEquals("$from 18:00:00", time(from))
        assertNull(time(to))
    }

    /** Scenario 3: a day matching the exercise filter still shows every category trained that day. */
    @Test
    fun anExerciseFilterStillShowsEveryCategoryTrainedThatDay() {
        val matching = today
        val other = today.minus(DatePeriod(days = 1))
        log.insert(BENCH, matching, SetValues(100.0, 5))
        log.insert(SQUAT, matching, SetValues(140.0, 5))
        log.insert(SQUAT, other, SetValues(140.0, 5))
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()

        rule.onNodeWithContentDescription(str(R.string.calendar_filter)).performClick()
        rule.onNodeWithContentDescription(
            "${str(R.string.filter_exercise)}, ${str(R.string.filter_any_exercise)}",
        ).performScrollTo().performClick()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("flat bench")
        // The workout panel behind the picker may show the same name.
        rule.onNode(hasText(BENCH_NAME) and hasAnyAncestor(isDialog())).performClick()
        // The count is read on Dispatchers.IO, which Compose's idling doesn't wait for; until it arrives the button
        // reads *Filter*.
        waitFor(hasText(plural(R.plurals.filter_show, 1)))
        rule.onNodeWithText(plural(R.plurals.filter_show, 1)).performClick()

        waitFor(hasText(str(R.string.calendar_filtered, ""), substring = true))
        assertTrue(dayDescription(matching).let { CHEST_NAME in it && QUADS_NAME in it })
        assertFalse("a day the filter hides shows no dots", QUADS_NAME in dayDescription(other))
    }

    /**
     * T290: tapping a day only selects it. The workout panel shows for a workout day, with *Details* (workout detail)
     * and *Go to date* (Home on that date), each a 48 dp target; an empty day, a comment-only day and the list view
     * show none.
     */
    @Test
    fun thePanelShowsOnlyForAWorkoutDay() {
        val workout = today.minus(DatePeriod(days = 3))
        val empty = today.minus(DatePeriod(days = 2))
        val commentOnly = today.minus(DatePeriod(days = 1))
        log.insert(BENCH, workout, SetValues(100.0, 5))
        comments.saveWorkoutComment(commentOnly, "Rest day")
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()

        select(workout)
        waitFor(details(workout))
        rule.onNodeWithText(BENCH_NAME).assertExists()
        rule.onNode(details(workout)).assertIsTouchTarget()
        rule.onNode(goToDate(workout)).assertIsTouchTarget()
        val label = rule.onNode(dayCell(workout)).fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertEquals("a browsing tap selects", str(R.string.calendar_select_day), label)

        rule.onNode(details(workout)).performClick()
        waitFor(hasText(str(R.string.workout_detail_go_to)))
        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        waitFor(details(workout))

        for (date in listOf(empty, commentOnly)) {
            select(date)
            rule.onAllNodes(hasText(str(R.string.calendar_workout_details))).assertCountEquals(0)
        }

        select(workout)
        waitFor(details(workout))
        rule.onNodeWithContentDescription(str(R.string.calendar_list_view)).performClick()
        rule.onAllNodes(hasText(str(R.string.calendar_workout_details))).assertCountEquals(0)
        rule.onNodeWithContentDescription(str(R.string.calendar_month_view)).performClick()

        rule.onNode(goToDate(workout)).performClick()
        rule.waitUntil(TIMEOUT) { currentDay.date.value == workout }
    }

    /** T290: with a filter applied, the panel shows only while the selected day passes it. */
    @Test
    fun aDayTheFilterHidesHasNoPanel() {
        val squatDay = today.minus(DatePeriod(days = 1))
        log.insert(BENCH, today, SetValues(100.0, 5))
        log.insert(SQUAT, squatDay, SetValues(140.0, 5))
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        select(squatDay)
        waitFor(details(squatDay))

        rule.onNodeWithContentDescription(str(R.string.calendar_filter)).performClick()
        rule.onNodeWithContentDescription(
            "${str(R.string.filter_exercise)}, ${str(R.string.filter_any_exercise)}",
        ).performScrollTo().performClick()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("flat bench")
        // The workout panel behind the picker may show the same name.
        rule.onNode(hasText(BENCH_NAME) and hasAnyAncestor(isDialog())).performClick()
        waitFor(hasText(plural(R.plurals.filter_show, 1)))
        rule.onNodeWithText(plural(R.plurals.filter_show, 1)).performClick()

        waitFor(hasText(str(R.string.calendar_filtered, ""), substring = true))
        rule.onAllNodes(hasText(str(R.string.calendar_workout_details))).assertCountEquals(0)
        select(today)
        waitFor(details(today))
    }

    /** T290: a day with more exercises than fit keeps the panel at its limit; its exercises scroll, the grid stays. */
    @Test
    fun aLongWorkoutScrollsInsideThePanel() {
        (1L..PANEL_OVERFLOW_EXERCISES).forEach { log.insert(it, today, SetValues(10.0, 5)) }
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        waitFor(details(today))

        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val sets = hasText(plural(R.plurals.sets_count, 1))
        val list = rule.onNode(hasScrollAction() and hasAnyDescendant(sets)).fetchSemanticsNode().boundsInRoot
        assertTrue("the exercises scroll in a short box ($list)", list.height < root.height * PANEL_MAX_SHARE)
        rule.onNode(details(today)).assertIsDisplayed()
        rule.onNode(dayCell(today)).assertIsDisplayed()
    }

    /** T290: when the panel appears under the tapped day's week, the grid scrolls so that week stays in view. */
    @Test
    fun theSelectedWeekIsScrolledClearOfThePanel() {
        val ahead = (1..REVEAL_DAYS_AHEAD).map { today.plus(DatePeriod(days = it)) }
        ahead.forEach { log.insert(BENCH, it, SetValues(100.0, 5)) }
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        waitFor(dayCell(today))

        // The lowest day on screen: with no panel yet, the panel will cover where it is.
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val lowest = ahead.mapNotNull { date ->
            rule.onAllNodes(dayCell(date)).fetchSemanticsNodes().singleOrNull()
                ?.boundsInRoot?.takeIf { it.bottom < screen.bottom * VISIBLE_SHARE }?.let { date to it.bottom }
        }.maxBy { it.second }.first
        rule.onNode(dayCell(lowest)).performClick()
        waitFor(details(lowest))
        rule.waitForIdle()

        val cell = rule.onNode(dayCell(lowest)).fetchSemanticsNode().boundsInRoot
        val title = hasText(longDate(lowest, includeYear = lowest.year != today.year)) and isHeading()
        val panelTop = rule.onNode(title).fetchSemanticsNode().boundsInRoot.top
        assertTrue("the day ($cell) sits above the panel (from $panelTop)", cell.bottom <= panelTop)
    }

    /**
     * T260: every control in the filter sheet, and the "Filtered" chip's clear button, is at least a 48 dp target
     * (constitution, SC-010), though the chips look 32 dp tall and the filtered chip 36 dp.
     */
    @Test
    fun theFilterSheetsTargetsAreAtLeast48Dp() {
        log.insert(BENCH, today, SetValues(100.0, 5))
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        rule.onNodeWithContentDescription(str(R.string.calendar_filter)).performClick()

        val chips = rule.onAllNodes(hasRole(Role.Checkbox))
        waitFor(hasRole(Role.Checkbox))
        val chipCount = chips.fetchSemanticsNodes().size
        assertTrue("the sheet shows the categories", chipCount > 0)
        repeat(chipCount) { chips[it].assertIsTouchTarget() }
        val options = rule.onAllNodes(hasRole(Role.RadioButton))
        assertEquals(2, options.fetchSemanticsNodes().size)
        repeat(2) { options[it].assertIsTouchTarget() }

        rule.onNodeWithContentDescription(
            "${str(R.string.filter_exercise)}, ${str(R.string.filter_any_exercise)}",
        ).performScrollTo().assertIsTouchTarget().performClick()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("flat bench")
        // The workout panel behind the picker may show the same name.
        rule.onNode(hasText(BENCH_NAME) and hasAnyAncestor(isDialog())).performClick()
        val weight = str(R.string.filter_weight)
        rule.onNodeWithContentDescription(str(R.string.filter_comparison_description, weight), substring = true)
            .performScrollTo().assertIsTouchTarget().performClick()
        rule.onNodeWithText(str(R.string.filter_compare_at_least)).performClick()
        rule.onNodeWithContentDescription(str(R.string.filter_value_description, weight))
            .performScrollTo().assertIsTouchTarget().performTextInput("90")
        waitFor(hasText(plural(R.plurals.filter_show, 1)))
        rule.onNodeWithText(plural(R.plurals.filter_show, 1)).performClick()

        waitFor(hasContentDescription(str(R.string.calendar_filter_clear)))
        rule.onNodeWithContentDescription(str(R.string.calendar_filter_clear)).assertIsTouchTarget()
    }

    /**
     * Workout detail's time card is one button: it reads the time in words, ends in the action ("Workout time 18:02 to
     * 19:10, 1 hour. Edit") and opens the workout time dialog for its date (Detail §7.1, Workout detail design).
     */
    @Test
    fun theWorkoutTimeCardOpensTheWorkoutTimeDialog() {
        val day = today.minus(DatePeriod(days = 3))
        log.insert(BENCH, day, SetValues(100.0, 5))
        workoutTime(day)
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(dayCell(day))
        rule.onNode(dayCell(day)).performClick()
        rule.onNode(details(day)).performClick()

        val (prefix, suffix) = str(R.string.workout_detail_time, "|").split("|")
        val card = hasContentDescription(prefix, substring = true) and hasClickAction()
        waitFor(card)
        val node = rule.onNode(card).fetchSemanticsNode()
        val label = node.config[SemanticsProperties.ContentDescription].joinToString()
        val hour = context.resources.getQuantityString(R.plurals.duration_hours_spoken, 1, 1)
        assertTrue("\"$label\" reads the time", label.startsWith(prefix))
        assertTrue("\"$label\" ends with the duration, then the action", label.endsWith(hour + suffix))
        assertEquals(Role.Button, node.config[SemanticsProperties.Role])
        // The pencil is decorative: the card is the only target.
        assertEquals(0, rule.onAllNodes(hasClickAction() and hasAnyAncestor(card)).fetchSemanticsNodes().size)

        rule.onNode(card).performClick()
        waitFor(hasText(str(R.string.workout_time_title)) and hasAnyAncestor(isDialog()))
    }

    /**
     * A new user's Calendar shows *No workouts yet* in a card under today's month, below its last week, so it covers
     * no day (Calendar design, SC-010).
     */
    @Test
    fun aNewUsersCardSitsUnderTodaysMonth() {
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        val title = hasText(str(R.string.calendar_empty_title))
        waitFor(title)

        val lastDay = LocalDate(today.year, today.month, 1).plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(title)
        val week = rule.onNode(dayCell(lastDay)).fetchSemanticsNode().boundsInRoot
        val card = rule.onNode(title).fetchSemanticsNode().boundsInRoot
        assertTrue("the card ($card) is below the month's last week ($week)", card.top > week.bottom)
        rule.onNodeWithText(str(R.string.calendar_go_to_today)).assertExists()
    }

    /**
     * Scenario 4: deleting a date range for every exercise removes those dates' sets, comments and times, and only
     * those. The delete took a record, so Settings offers to calculate every record (Detail §14.1).
     */
    @Test
    fun deletingADateRangeRemovesThoseDatesSetsCommentsAndTimes() {
        val yesterday = today.minus(DatePeriod(days = 1))
        val kept = log.insert(BENCH, yesterday, SetValues(100.0, 5))
        comments.saveWorkoutComment(yesterday, "Kept")
        log.insert(BENCH, today, SetValues(110.0, 5))
        koin.get<Recompute>().exercise(BENCH) // Today's heavier set is the record.
        comments.saveWorkoutComment(today, "Gone")
        workoutTime(today)
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()

        rule.onNodeWithText(str(R.string.delete_history_title)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.delete_history_date_range)).performClick() // From and To start on today.
        waitFor(hasText(summary(sets = 1, dates = 1)))
        rule.onNodeWithText(str(R.string.delete_history_delete)).performScrollTo().performClick()
        rule.onNode(hasText(str(R.string.delete_cannot_be_undone)) and isToggleable()).performClick()
        rule.onNode(hasText(str(R.string.delete_history_delete)) and hasAnyAncestor(isDialog())).performClick()

        waitFor(hasText(str(R.string.delete_history_recalculate_title)))
        assertTrue(log.daySets(today).isEmpty())
        assertNull(comments.workoutComment(today))
        assertNull(time(today))
        assertEquals(listOf(kept), log.daySets(yesterday).map { it.id })
        assertEquals("Kept", comments.workoutComment(yesterday))
        assertTrue("the remaining set is the record again", log.setById(kept)!!.isPersonalRecord)

        rule.onNodeWithText(str(R.string.records_offer_confirm)).performClick()
        waitFor(hasText(str(R.string.records_calculated)))
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    /** Home's ⋮ › Copy › Move This Workout, then [to] in the picking calendar. */
    private fun openMove(to: LocalDate) {
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_copy)).performClick()
        rule.onNodeWithText(str(R.string.copy_menu_move_this)).performClick()
        val day = dayCell(to)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(day)
        rule.onNode(day).performClick()
    }

    /** Taps [date] in the month grid, scrolling to it first. */
    private fun select(date: LocalDate) {
        val day = dayCell(date)
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(day)
        rule.onNode(day).performClick()
        rule.waitForIdle()
    }

    /** The workout panel's *Details* for [date], by what TalkBack reads. */
    private fun details(date: LocalDate) = hasContentDescription(
        str(R.string.calendar_workout_details_spoken, longDate(date, includeYear = date.year != today.year)),
    )

    /** The workout panel's *Go to date* for [date]. */
    private fun goToDate(date: LocalDate) = hasContentDescription(
        str(R.string.calendar_go_to_date_spoken, longDate(date, includeYear = date.year != today.year)),
    )

    /** Two days in the past, ten and nine days ago, so the move never involves today. */
    private fun moveDates(): Pair<LocalDate, LocalDate> =
        today.minus(DatePeriod(days = 10)) to today.minus(DatePeriod(days = 9))

    private fun workoutTime(date: LocalDate) =
        database.workoutTimeQueries.upsert(date.toString(), "$date 18:00:00", "$date 19:00:00")

    /** The date's stored workout start, or null. */
    private fun time(date: LocalDate): String? =
        database.workoutTimeQueries.selectForDate(date.toString()).executeAsOneOrNull()?.start_date_time

    /** A month grid day, by its spoken label: "Thursday, November 19, 2026, Chest, Quads, today". */
    private fun dayCell(date: LocalDate): SemanticsMatcher {
        val prefix = formatLongDate(date, includeYear = true, locale)
        return SemanticsMatcher("day $date") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true &&
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button
        }
    }

    private fun dayDescription(date: LocalDate): String {
        val day = dayCell(date)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(day)
        return rule.onNode(day).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
    }

    private fun summary(sets: Int, dates: Int) = str(
        R.string.delete_history_summary,
        plural(R.plurals.sets_count, sets),
        plural(R.plurals.delete_history_dates, dates),
    )

    private fun longDate(date: LocalDate, includeYear: Boolean) = formatLongDate(date, includeYear, locale)

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun hasRole(role: Role): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    private fun SemanticsNodeInteraction.assertIsTouchTarget(): SemanticsNodeInteraction =
        assertWidthIsAtLeast(TOUCH_TARGET).assertHeightIsAtLeast(TOUCH_TARGET)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    private companion object {
        const val TIMEOUT = 5_000L
        const val PANEL_OVERFLOW_EXERCISES = 12L
        const val REVEAL_DAYS_AHEAD = 42

        /** Above the navigation bar: day cells lower than this share of the screen are hidden behind it. */
        const val VISIBLE_SHARE = 0.85f

        /** The panel's height limit: a share of the space below the weekday header, so less of the screen. */
        const val PANEL_MAX_SHARE = 0.4f
        val TOUCH_TARGET = 48.dp

        // Seeded exercises and categories (docs/seed-data.md).
        const val BENCH = 37L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val SQUAT = 65L
        const val CHEST_NAME = "Chest"
        const val QUADS_NAME = "Quads"
    }
}
