package app.ironindex.android.design

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.ironindex.android.R
import app.ironindex.android.testing.FitNotesFiles
import app.ironindex.android.testing.FreshInstall
import app.ironindex.android.testing.PausingDatabaseFiles
import app.ironindex.android.testing.SystemFontScale
import app.ironindex.android.ui.AppNavHost
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.format.formatLongDate
import app.ironindex.android.ui.theme.IronIndexTheme
import app.ironindex.core.backup.BackupCreator
import app.ironindex.core.backup.RestoreService
import app.ironindex.core.data.CommentRepository
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.data.NameSaveResult
import app.ironindex.core.data.RoutineRepository
import app.ironindex.core.data.RoutineSetDraft
import app.ironindex.core.data.TrainingLogRepository
import app.ironindex.core.data.WorkoutTimeRepository
import app.ironindex.core.data.WorkoutTimes
import app.ironindex.core.domain.records.Recompute
import app.ironindex.core.domain.timers.RestTimer
import app.ironindex.core.domain.timers.RestTimerState
import app.ironindex.core.domain.timers.StartedBy
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.model.SetValues
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.dsl.module
import java.io.File

/**
 * Captures the app in the states the design comps show (docs/design/IronIndex-png/, the "IronIndex screens" canvas
 * page), with the comps' own data, for a side-by-side design review (Phase 15c). It asserts nothing: each state is
 * saved as `design-review/<board>-<state>.png` in `connected_android_test_additional_output/`. It runs only with the
 * runner argument `designReview=true`, so CI's full run skips it.
 */
@RunWith(AndroidJUnit4::class)
@Suppress("LargeClass") // One test per comp board, sharing the launch and capture helpers; T227 replaces it.
class DesignReviewCapture {
    @get:Rule(order = 0)
    val systemFontScale = SystemFontScale { test ->
        DOUBLE_TEXT.takeIf { test == "restoreAtDoubleText" && reviewing() }
    }

    @get:Rule(order = 1)
    val intents = IntentsRule()

    @get:Rule(order = 2)
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val restTimer: RestTimer = koin.get()
    private val preferences: PreferenceStore = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()

    @Before
    fun setUp() {
        // A review tool, not a test: CI's full run skips it unless the runner argument asks for it.
        assumeTrue(reviewing())
        restTimer.cancel()
        FreshInstall.reset()
    }

    @After
    fun tearDown() {
        restTimer.cancel()
        pausableFiles?.release()
    }

    /**
     * The comps' day (HomeScreen.dc.html): Barbell Squat (8 sets, set 5 with a comment, set 7 a PR), Barbell Flat Bench
     * Press (4 sets, set 2 with a comment, set 3 a PR) and Cable Rope Pushdown (3 sets): 15 sets, 4,560 kg. Last week's
     * sets keep every other set from being a record.
     */
    private fun seedLoggingDay(withTreadmill: Boolean = false) {
        val lastWeek = today.minus(DatePeriod(days = 7))
        log.insert(SQUAT, lastWeek, SetValues(150.0, 5))
        log.insert(BENCH, lastWeek, SetValues(95.0, 3))
        log.insert(PUSHDOWN, lastWeek, SetValues(30.0, 12))
        val squat = listOf(60.0 to 5, 80.0 to 3, 100.0 to 3, 120.0 to 3, 130.0 to 3, 150.0 to 2, 160.0 to 1, 140.0 to 5)
            .map { (weight, reps) -> log.insert(SQUAT, today, SetValues(weight, reps)) }
        log.insert(BENCH, today, SetValues(80.0, 3))
        val second = log.insert(BENCH, today, SetValues(90.0, 3))
        log.insert(BENCH, today, SetValues(100.0, 2))
        log.insert(BENCH, today, SetValues(100.0, 2))
        repeat(3) { log.insert(PUSHDOWN, today, SetValues(25.0, 12)) }
        comments.saveSetComment(squat[4], "Felt heavy")
        comments.saveSetComment(second, "Slow on the way down")
        if (withTreadmill) {
            val km = DistanceUnit.KILOMETRES
            log.insert(TREADMILL, today, SetValues(distance = 1.0, distanceUnit = km, durationSeconds = 390))
            log.insert(TREADMILL, today, SetValues(distance = 5.0, distanceUnit = km, durationSeconds = 1650))
        }
        koin.get<Recompute>().all()
    }

    @Test
    fun logging() {
        seedLoggingDay()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openFromHome(BENCH_NAME)
            capture("log-$theme-track")

            rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
            settle()
            capture("log-$theme-rest-timer-dialog")
            rule.onNode(hasText(str(R.string.rest_timer_start)) and hasAnyAncestor(isDialog())).performClick()
            settle()
            capture("log-$theme-rest-timer-running")
            restTimer.cancel()

            rule.onNodeWithContentDescription(str(R.string.workout_bar_description, 2, 3)).performClick()
            settle()
            capture("log-$theme-workout-sheet")
            Espresso.pressBack()
            settle()

            rule.onAllNodes(setRow(2))[0].performClick()
            waitFor(hasText(str(R.string.track_update)))
            capture("log-$theme-editing-set-2")
        }
    }

    /**
     * The rest-timer pill board (TimerStates.dc.html): 2:55, 1:24 and 0:12 of 3:00 in dark, 1:24 in light. A 30 s rest
     * is a sixth of it, so 0:29, 0:14 and 0:02 show the same share gone without waiting three minutes.
     */
    @Test
    fun restTimerPill() {
        seedLoggingDay()
        val states = mapOf(true to listOf(29 to "start", 14 to "halfway", 2 to "end"), false to listOf(14 to "halfway"))
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openFromHome(BENCH_NAME)
            runBlocking { restTimer.start(BENCH, PILL_REST_SECONDS, StartedBy.AUTOMATIC) }
            states.getValue(dark).forEach { (left, state) ->
                rule.waitUntil(PILL_REST_SECONDS * 1_000L) {
                    (restTimer.state.value as? RestTimerState.Running)?.let { it.remainingSeconds <= left } == true
                }
                capture("log-$theme-timer-$state")
            }
            restTimer.cancel()
        }
    }

    @Test
    fun loggingDistanceAndTime() {
        seedLoggingDay(withTreadmill = true)
        for (dark in listOf(false, true)) {
            launch(dark)
            openFromHome(TREADMILL_NAME)
            settle()
            capture("log-${if (dark) "dark" else "light"}-distance-time")
        }
    }

    /** The "Logging at 200% text" board: the top of the screen, then a page further down. */
    @Test
    fun loggingAtDoubleText() {
        seedLoggingDay()
        fontScale = 2f
        launch(dark = true)
        openFromHome(BENCH_NAME)
        capture("log-dark-200-top")
        rule.onAllNodes(verticalList())[0].performScrollToNode(setRow(2))
        settle()
        capture("log-dark-200-sets")
    }

    /** The Home boards: today in both themes, the ⋮ day options, an empty day, and selection mode with its ⋮ menu. */
    @Test
    fun home() {
        seedLoggingDay()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            // The day's page loads after the date bar: wait for its summary row, or the capture shows an empty day.
            waitFor(hasText(str(R.string.home_summary_total_weight)))
            settle()
            capture("home-$theme-day")

            rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
            settle()
            capture("home-$theme-day-options")
            Espresso.pressBack()
            settle()

            rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(BENCH_NAME))
            rule.onNodeWithText(BENCH_NAME).performTouchInput { longClick() }
            waitFor(hasContentDescription(str(R.string.selection_exit)))
            settle()
            capture("home-$theme-selection")
            rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(BENCH_NAME))
            settle()
            capture("home-$theme-selection-card")
            rule.onNodeWithContentDescription(str(R.string.selection_more)).performClick()
            settle()
            capture("home-$theme-selection-menu")
            Espresso.pressBack()
            rule.onNodeWithContentDescription(str(R.string.selection_exit)).performClick()
            settle()

            rule.onNodeWithContentDescription(str(R.string.home_next_day)).performClick()
            waitFor(hasText(str(R.string.home_nothing_logged)))
            settle()
            capture("home-$theme-empty")
            koin.get<CurrentDay>().goToToday()
        }
    }

    /**
     * The "Set list — Mark sets complete on + routine" board: Bench Press set 1 logged and ticked, set 2 logged, sets 3
     * and 4 planned by a routine.
     */
    @Test
    fun setListMarks() {
        runBlocking { preferences.set(PrefKeys.MARK_SETS_COMPLETE, true) }
        log.insert(BENCH, today.minus(DatePeriod(days = 7)), SetValues(95.0, 3))
        log.setComplete(log.insert(BENCH, today, SetValues(80.0, 3)), complete = true)
        log.insert(BENCH, today, SetValues(90.0, 3))
        repeat(2) { log.insert(BENCH, today, SetValues(100.0, 2), isPending = true) }
        koin.get<Recompute>().all()
        for (dark in listOf(false, true)) {
            launch(dark)
            openFromHome(BENCH_NAME)
            settle()
            val theme = if (dark) "dark" else "light"
            capture("marks-$theme-track")
            rule.onAllNodes(verticalList())[0].performScrollToNode(setRow(4))
            settle()
            capture("marks-$theme-sets")
        }
    }

    /**
     * The Selection boards (SelectScreen.dc.html): browse, search "bench inc", no results for "cable incline fly", and
     * Barbell Squat's row menu. Squat and Bench Press are favourites, and the comps' exercises were last used on the
     * comps' dates.
     */
    @Test
    fun selection() {
        seedSelection()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openPicker()
            capture("select-$theme-browse")

            rule.onNode(hasSetTextAction()).performTextInput("bench inc")
            waitFor(hasText(plural(R.plurals.picker_matches, 2)))
            closeKeyboard()
            capture("select-$theme-search")

            rule.onNode(hasSetTextAction()).performTextReplacement("cable incline fly")
            waitFor(hasText(str(R.string.picker_no_matches_title)))
            closeKeyboard()
            capture("select-$theme-no-results")

            rule.onNode(hasSetTextAction()).performTextClearance()
            closeKeyboard()
            rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(SQUAT_NAME))
            rule.onNodeWithContentDescription(str(R.string.picker_row_options, SQUAT_NAME)).performClick()
            settle()
            capture("select-$theme-row-menu")
            Espresso.pressBack()
        }
    }

    private fun seedSelection() {
        val exercises = koin.get<ExerciseRepository>()
        exercises.setFavourite(SQUAT, true)
        exercises.setFavourite(BENCH, true)
        fun on(daysAgo: Int, id: Long, values: SetValues) =
            log.insert(id, today.minus(DatePeriod(days = daysAgo)), values)
        on(0, SQUAT, SetValues(160.0, 1))
        on(0, BENCH, SetValues(100.0, 2))
        on(2, DEADLIFT, SetValues(180.0, 3))
        on(2, LATERAL_RAISE, SetValues(12.0, 15))
        on(2, PLANK, SetValues(durationSeconds = 90))
        on(3, TREADMILL, SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES, durationSeconds = 1650))
        on(4, PUSHDOWN, SetValues(25.0, 12))
        on(4, HAMMER_CURL, SetValues(16.0, 12))
        on(5, HANGING_LEG_RAISE, SetValues(reps = 15))
        on(6, ROMANIAN_DEADLIFT, SetValues(120.0, 8))
        on(7, HACK_SQUAT, SetValues(120.0, 10))
        on(9, SEATED_CALF_RAISE, SetValues(60.0, 15))
        on(11, INCLINE_BENCH, SetValues(80.0, 6))
        on(12, KETTLEBELL_SWING, SetValues(32.0, 20))
        koin.get<Recompute>().all()
    }

    /**
     * The History boards (HistoryScreen.dc.html): Bench Press's history list, a date's statistics, a set's 1RM and
     * volume, and an exercise never logged (Dumbbell Incline Bench Press).
     */
    @Test
    fun history() {
        seedLoggingDay()
        fun on(daysAgo: Int, vararg sets: Pair<Double, Int>) =
            sets.map { (weight, reps) ->
                log.insert(BENCH, today.minus(DatePeriod(days = daysAgo)), SetValues(weight, reps))
            }
        comments.saveSetComment(on(4, 85.0 to 3, 92.5 to 3, 97.5 to 2, 97.5 to 2, 95.0 to 3).last(), "Paused reps")
        on(7, 80.0 to 5, 90.0 to 4)
        comments.saveSetComment(on(11, 85.0 to 3, 92.5 to 2, 97.5 to 1).last(), "Belt on")
        on(YEAR_AGO_DAYS, 80.0 to 3, 90.0 to 2)
        koin.get<Recompute>().all()
        val todayLong = formatLongDate(today, includeYear = false, locale())
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openFromHome(BENCH_NAME)
            rule.onNodeWithText(str(R.string.training_tab_history)).performClick()
            settle()
            capture("history-$theme-list")

            rule.onNode(hasContentDescription("$todayLong, ", substring = true) and hasClickAction()).performClick()
            settle()
            capture("history-$theme-day-stats")
            rule.onNodeWithText(str(R.string.action_close)).performClick()

            rule.onAllNodes(setRow(3))[0].performClick()
            settle()
            capture("history-$theme-set-detail")
            rule.onNodeWithText(str(R.string.action_close)).performClick()

            Espresso.pressBack()
            waitFor(hasText(str(R.string.home_summary_total_weight)))
            openPicker()
            rule.onNode(hasSetTextAction()).performTextInput("dumbbell incline bench")
            rule.onNodeWithText(INCLINE_DUMBBELL_NAME).performClick()
            waitFor(hasText(str(R.string.track_save)))
            rule.onNodeWithText(str(R.string.training_tab_history)).performClick()
            settle()
            capture("history-$theme-never-logged")
        }
    }

    /**
     * The Calendar boards (CalendarScreen.dc.html): the month, the workout panel, rings without category dots, the
     * list view with sets, the filter sheet and its result, and a workout's detail.
     */
    @Test
    fun calendar() {
        seedCalendar()
        val detailDay = today.minus(DatePeriod(days = DETAIL_DAYS_AGO))
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
            waitFor(hasContentDescription(str(R.string.calendar_filter)))
            settle()
            capture("calendar-$theme-month")
            captureCalendarMenu("calendar-$theme-month-menu")

            calendarOption(R.string.calendar_workout_panel)
            rule.onAllNodes(verticalList())[0].performScrollToNode(dayCell(detailDay))
            rule.onNode(dayCell(detailDay)).performClick()
            settle()
            capture("calendar-$theme-panel")
            calendarOption(R.string.calendar_workout_panel)

            calendarOption(R.string.calendar_category_dots)
            capture("calendar-$theme-rings")
            calendarOption(R.string.calendar_category_dots)

            // Show Sets is on by default.
            rule.onNodeWithContentDescription(str(R.string.calendar_list_view)).performClick()
            settle()
            capture("calendar-$theme-list-sets")
            captureCalendarMenu("calendar-$theme-list-menu")
            rule.onNodeWithContentDescription(str(R.string.calendar_month_view)).performClick()

            captureFilter(theme)

            rule.onAllNodes(verticalList())[0].performScrollToNode(dayCell(detailDay))
            rule.onNode(dayCell(detailDay)).performClick()
            waitFor(hasText(DEADLIFT_NAME))
            settle()
            capture("calendar-$theme-detail")
        }
    }

    /** The filter sheet, with an exercise condition, its result and the sheet reopened with *Reset*; then clears it. */
    private fun captureFilter(theme: String) {
        rule.onNodeWithContentDescription(str(R.string.calendar_filter)).performClick()
        settle()
        capture("calendar-$theme-filter-sheet")
        rule.onNode(hasText("Quads") and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithContentDescription(
            "${str(R.string.filter_exercise)}, ${str(R.string.filter_any_exercise)}",
        ).performScrollTo().performClick()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("barbell squat")
        rule.onNodeWithText(SQUAT_NAME).performClick()
        settle()
        val weight = str(R.string.filter_weight)
        rule.onNodeWithContentDescription(str(R.string.filter_comparison_description, weight), substring = true)
            .performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.filter_compare_at_least)).performClick()
        rule.onNodeWithContentDescription(str(R.string.filter_value_description, weight)).performTextInput("150")
        closeKeyboard()
        capture("calendar-$theme-filter-exercise")
        val showLabel = plural(R.plurals.filter_show, 2).substringBefore("2")
        val show = hasText(showLabel, substring = true) and hasClickAction()
        waitFor(show)
        rule.onNode(show).performClick()
        waitFor(hasText(str(R.string.calendar_filtered, ""), substring = true))
        settle()
        capture("calendar-$theme-filtered")
        // Reopened on an active filter, the sheet offers *Reset*.
        rule.onNodeWithContentDescription(str(R.string.calendar_filter_on)).performClick()
        waitFor(hasText(str(R.string.filter_reset)))
        settle()
        capture("calendar-$theme-filter-reset")
        Espresso.pressBack()
        settle()
        rule.onNodeWithContentDescription(str(R.string.calendar_filter_clear)).performClick()
    }

    /** The calendar's "new user, no workouts" frame. */
    @Test
    fun calendarEmpty() {
        for (dark in listOf(false, true)) {
            launch(dark)
            rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
            waitFor(hasText(str(R.string.calendar_empty_title)))
            settle()
            capture("calendar-${if (dark) "dark" else "light"}-empty")
        }
    }

    /** The "copy: pick a date" frame and the set selection dialog, from Home's Copy this workout. */
    @Test
    fun calendarCopy() {
        seedLoggingDay()
        val target = today.plus(DatePeriod(days = 2))
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            waitFor(hasText(str(R.string.home_summary_total_weight)))
            rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
            rule.onNodeWithText(str(R.string.day_menu_copy)).performClick()
            rule.onNodeWithText(str(R.string.copy_menu_copy_this)).performClick()
            waitFor(hasText(str(R.string.calendar_mode_copy_to_notice)))
            settle()
            capture("calendar-$theme-copy-pick")

            rule.onAllNodes(verticalList())[0].performScrollToNode(dayCell(target))
            rule.onNode(dayCell(target)).performClick()
            waitFor(hasText(str(R.string.transfer_copy)))
            settle()
            capture("calendar-$theme-set-selection")
            Espresso.pressBack()
            settle()
            Espresso.pressBack()
            settle()
        }
    }

    /**
     * Fifteen workouts over this month and last, with the comps' categories, and the comps' workout detail
     * ([DETAIL_DAYS_AGO]: Deadlift with a PR, Hammer Curl with a comment, Romanian Deadlift, a time and a comment).
     */
    private fun seedCalendar() {
        seedLoggingDay()
        val detail = today.minus(DatePeriod(days = DETAIL_DAYS_AGO))
        listOf(140.0 to 5, 160.0 to 3, 180.0 to 3, 180.0 to 3)
            .forEach { (weight, reps) -> log.insert(DEADLIFT, detail, SetValues(weight, reps)) }
        log.insert(HAMMER_CURL, detail, SetValues(16.0, 12))
        log.insert(HAMMER_CURL, detail, SetValues(16.0, 12))
        comments.saveSetComment(log.insert(HAMMER_CURL, detail, SetValues(18.0, 10)), "Grip gave out")
        log.insert(ROMANIAN_DEADLIFT, detail, SetValues(100.0, 8))
        log.insert(ROMANIAN_DEADLIFT, detail, SetValues(110.0, 8))
        comments.saveWorkoutComment(detail, "Grip held on the 180s.")
        val start = LocalDateTime(detail.year, detail.month, detail.day, WORKOUT_START_HOUR, 2)
        val end = LocalDateTime(detail.year, detail.month, detail.day, WORKOUT_START_HOUR + 1, WORKOUT_END_MINUTE)
        koin.get<WorkoutTimeRepository>().save(detail, WorkoutTimes(start, end))
        val pattern = listOf(
            listOf(SQUAT, HACK_SQUAT, PLANK), listOf(BENCH, PUSHDOWN), listOf(DEADLIFT, HAMMER_CURL),
            listOf(BENCH, LATERAL_RAISE), listOf(TREADMILL),
        )
        listOf(1, 3, 7, 9, 10, 12, 14, 16, 17, 19, 21, 24, 26, 30).forEachIndexed { index, daysAgo ->
            val date = today.minus(DatePeriod(days = daysAgo))
            pattern[index % pattern.size].forEach { id ->
                val values = when (id) {
                    PLANK -> SetValues(durationSeconds = 60)
                    TREADMILL ->
                        SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES, durationSeconds = 1650)
                    else -> SetValues(100.0, 5)
                }
                log.insert(id, date, values)
            }
        }
        koin.get<Recompute>().all()
    }

    /** Calendar's ⋮ menu open, in whichever view is showing (round 6 Calendar ⋮ frames); then closes it. */
    private fun captureCalendarMenu(name: String) {
        rule.onNodeWithContentDescription(str(R.string.calendar_more)).performClick()
        settle()
        capture(name)
        Espresso.pressBack()
        settle()
    }

    /** Ticks or unticks a toggle in the calendar's ⋮ menu, and closes the menu if it stays open. */
    private fun calendarOption(@StringRes option: Int) {
        rule.onNodeWithContentDescription(str(R.string.calendar_more)).performClick()
        rule.onNodeWithText(str(option)).performClick()
        rule.waitForIdle()
        if (rule.onAllNodesWithText(str(option)).fetchSemanticsNodes().isNotEmpty()) Espresso.pressBack()
        settle()
    }

    /**
     * The Routines boards, states 1 (RoutinesScreen.dc.html): no routines yet, the list and its row menu, view mode,
     * routine notes, Log all's set selection, view mode with no days, and a new routine.
     */
    @Test
    fun routines() {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openRoutines()
            waitFor(hasText(str(R.string.routines_empty_title)))
            settle()
            capture("routines-$theme-empty")
        }
        seedRoutines()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openRoutines()
            waitFor(hasText(MEET_PREP))
            settle()
            capture("routines-$theme-list")

            rule.onNodeWithContentDescription(str(R.string.routine_more, MEET_PREP)).performClick()
            settle()
            capture("routines-$theme-row-menu")
            Espresso.pressBack()

            rule.onNodeWithText(MEET_PREP).performClick()
            waitFor(hasContentDescription(str(R.string.routine_edit_action)))
            settle()
            capture("routines-$theme-view")

            rule.onNodeWithContentDescription(str(R.string.routine_notes_action)).performClick()
            settle()
            capture("routines-$theme-notes")
            Espresso.pressBack()

            rule.onNodeWithContentDescription(str(R.string.routine_log_all_of, DAY_SQUAT)).performClick()
            waitFor(hasText(str(R.string.routine_log)))
            settle()
            capture("routines-$theme-log-all")
            Espresso.pressBack()
            Espresso.pressBack()

            rule.onNodeWithText(PUSH_PULL_LEGS).performClick()
            waitFor(hasText(str(R.string.routine_no_days_title)))
            settle()
            capture("routines-$theme-view-no-days")
            Espresso.pressBack()

            rule.onNode(hasContentDescription(str(R.string.routines_new)) or hasText(str(R.string.routines_new)))
                .performClick()
            waitFor(hasText(str(R.string.routine_new_title)))
            closeKeyboard()
            settle()
            capture("routines-$theme-new")
        }
    }

    /**
     * The Routines boards, states 1 and 2: edit mode, its day menu, the delete-day confirmation, Edit sets
     * (predefined, a set selected, copy previous, no sets) and Move to another day.
     */
    @Test
    fun routineEditing() {
        seedRoutines()
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            launch(dark)
            openRoutines()
            rule.onNodeWithContentDescription(str(R.string.routine_more, MEET_PREP)).performClick()
            rule.onNodeWithText(str(R.string.action_edit)).performClick()
            waitFor(hasText(str(R.string.routine_edit_title)))
            settle()
            capture("routines-$theme-edit")

            rule.onAllNodes(verticalList())[0].performScrollToNode(hasContentDescription(dayOptions(DAY_BENCH)))
            rule.onNodeWithContentDescription(dayOptions(DAY_BENCH)).performClick()
            settle()
            capture("routines-$theme-edit-day-menu")
            rule.onNodeWithText(str(R.string.routine_delete_day)).performClick()
            settle()
            capture("routines-$theme-delete-day")
            Espresso.pressBack()

            rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(SQUAT_NAME))
            rule.onNodeWithText(SQUAT_NAME).performClick()
            waitFor(hasText(str(R.string.routine_edit_sets_title, SQUAT_NAME)))
            settle()
            capture("routines-$theme-edit-sets")
            rule.onAllNodes(setRow(1))[0].performClick()
            settle()
            capture("routines-$theme-edit-sets-selected")
            rule.onAllNodes(setRow(1))[0].performClick()
            rule.onNodeWithText(str(R.string.routine_populate_copy)).performClick()
            settle()
            capture("routines-$theme-edit-sets-copy")
            rule.onNodeWithText(str(R.string.routine_move_to_day)).performScrollTo().performClick()
            settle()
            capture("routines-$theme-move")
            Espresso.pressBack()
            rule.onNodeWithContentDescription(str(R.string.routine_close_without_saving)).performClick()
            settle()
            if (rule.onAllNodesWithText(str(R.string.discard_changes_discard)).fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithText(str(R.string.discard_changes_discard)).performClick()
            }

            rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(KETTLEBELL_SWING_NAME))
            rule.onNodeWithText(KETTLEBELL_SWING_NAME).performClick()
            waitFor(hasText(str(R.string.routine_edit_sets_title, KETTLEBELL_SWING_NAME)))
            rule.onNodeWithText(str(R.string.routine_populate_predefined)).performClick()
            rule.onNodeWithText(str(R.string.action_done)).performClick()
            waitFor(hasText(str(R.string.routine_sets_required)))
            settle()
            capture("routines-$theme-edit-sets-empty")
        }
    }

    /**
     * The comps' routines: Meet Prep · Block 2 (notes "Peak week"; Squat, Bench and Deadlift days with predefined,
     * copy-previous and empty entries), GZCL 4-Day, Hotel Gym, and Push Pull Legs with no days.
     */
    private fun seedRoutines() {
        val routines = koin.get<RoutineRepository>()
        fun routine(name: String, notes: String? = null) = (routines.create(name, notes) as NameSaveResult.Saved).id
        fun day(routine: Long, name: String) = (routines.addDay(routine, name) as NameSaveResult.Saved).id
        fun planned(entry: Long, count: Int, values: SetValues) = routines.saveSets(
            entry, PopulateSetsType.PREDEFINED_SETS, List(count) { RoutineSetDraft(values = values) },
        )
        fun copyPrevious(entry: Long) = routines.saveSets(entry, PopulateSetsType.COPY_PREVIOUS_WORKOUT, emptyList())

        val meetPrep = routine(MEET_PREP, "Peak week")
        val squatDay =
            routines.addExercises(day(meetPrep, DAY_SQUAT), listOf(SQUAT, HACK_SQUAT, KETTLEBELL_SWING, PLANK))
        planned(squatDay[0], 3, SetValues(140.0, 5))
        copyPrevious(squatDay[1])
        planned(squatDay[3], 3, SetValues(durationSeconds = 60))
        val benchDay = routines.addExercises(day(meetPrep, DAY_BENCH), listOf(BENCH, INCLINE_BENCH, PUSHDOWN))
        planned(benchDay[0], 4, SetValues(100.0, 3))
        copyPrevious(benchDay[1])
        planned(benchDay[2], 3, SetValues(25.0, 12))
        val deadliftDay = routines.addExercises(
            day(meetPrep, "Day 3 · Deadlift"), listOf(DEADLIFT, ROMANIAN_DEADLIFT, LATERAL_RAISE),
        )
        planned(deadliftDay[0], 3, SetValues(180.0, 3))
        copyPrevious(deadliftDay[1])
        val gzcl = routine("GZCL 4-Day")
        listOf(SQUAT, BENCH, DEADLIFT, INCLINE_BENCH).forEachIndexed { index, main ->
            routines.addExercises(day(gzcl, "Day ${index + 1}"), listOf(main, PUSHDOWN, HAMMER_CURL, PLANK))
        }
        val hotelGym = day(routine("Hotel Gym"), "Full body")
        routines.addExercises(hotelGym, listOf(BENCH, SQUAT, HAMMER_CURL, PLANK, PUSHDOWN))
        routine(PUSH_PULL_LEGS)
        log.insert(HACK_SQUAT, today.minus(DatePeriod(days = 7)), SetValues(120.0, 10))
        log.insert(HACK_SQUAT, today.minus(DatePeriod(days = 7)), SetValues(120.0, 10))
    }

    private fun openRoutines() {
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_routines)).performClick()
        waitFor(hasText(str(R.string.routines_title)))
    }

    private fun dayOptions(day: String) = str(R.string.routine_day_options, day)

    /**
     * The Settings › Data and Restore / Import boards (RestoreScreen.dc.html): Settings, the choice for an IronIndex
     * and a FitNotes backup, both replace confirmations, the progress while adding, the typical and "nothing new"
     * summaries, and the refusal of a file that isn't a backup. One theme per test, so each adds the FitNotes file to
     * fresh data. The 200 % frames are in [restoreAtDoubleText].
     */
    @Test
    fun restoreLight() = restore(dark = false)

    @Test
    fun restoreDark() = restore(dark = true)

    private fun restore(dark: Boolean) {
        val files = useRestoreWithPausableFiles()
        seedLoggingDay()
        val ironIndex = ironIndexBackup()
        val fitNotes = FitNotesFiles.write(File(documents, "FitNotes_Backup.fitnotes"))
        val notABackup = File(documents, "notes.txt").apply { writeText("Not a backup") }
        val theme = if (dark) "dark" else "light"
        launch(dark)
        openSettings()
        rule.onNodeWithText(str(R.string.settings_restore)).performScrollTo()
        settle()
        capture("restore-$theme-settings")

        pickAndWait(ironIndex, R.string.restore_choice_title)
        settle()
        capture("restore-$theme-choice-ironindex")
        rule.onNodeWithText(str(R.string.restore_replace)).performScrollTo().performClick()
        waitFor(hasText(str(R.string.restore_confirm_title)))
        settle()
        capture("restore-$theme-confirm-ironindex")
        rule.onNodeWithText(str(R.string.action_cancel)).performClick()
        settle()

        pickAndWait(ironIndex, R.string.restore_choice_title)
        rule.onNodeWithText(str(R.string.restore_add)).performScrollTo().performClick()
        waitFor(hasText(str(R.string.import_nothing_title)))
        settle()
        capture("restore-$theme-nothing-new")
        rule.onNodeWithText(str(R.string.action_ok)).performClick()

        pickAndWait(fitNotes, R.string.import_choice_title)
        settle()
        capture("restore-$theme-choice-fitnotes")
        rule.onNodeWithText(str(R.string.restore_replace)).performScrollTo().performClick()
        waitFor(hasText(str(R.string.import_confirm_title)))
        settle()
        capture("restore-$theme-confirm-fitnotes")
        rule.onNodeWithText(str(R.string.action_cancel)).performClick()
        settle()

        pickAndWait(fitNotes, R.string.import_choice_title)
        files.pauseNextStep()
        rule.onNodeWithText(str(R.string.restore_add)).performScrollTo().performClick()
        files.awaitPaused()
        waitFor(hasText(str(R.string.restore_adding)))
        settle()
        capture("restore-$theme-progress")
        files.release()
        rule.waitUntil(LONG_TIMEOUT) {
            rule.onAllNodes(hasText(str(R.string.import_added_title))).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
        capture("restore-$theme-summary")
        rule.onNodeWithText(str(R.string.action_ok)).performClick()

        pickAndWait(notABackup, R.string.restore_failed_title)
        settle()
        capture("restore-$theme-refusal")
        rule.onNodeWithText(str(R.string.action_ok)).performClick()
    }

    /**
     * The two 200 % frames: the choice for an IronIndex backup and the typical *Add workouts* summary, in dark. A
     * dialog is its own window and ignores [DeviceConfigurationOverride], so [SystemFontScale] sets the system font
     * scale.
     */
    @Test
    fun restoreAtDoubleText() {
        seedLoggingDay()
        val ironIndex = ironIndexBackup()
        val fitNotes = FitNotesFiles.write(File(documents, "FitNotes_Backup.fitnotes"))
        launch(dark = true)
        openSettings()
        pick(ironIndex)
        waitFor(hasText(str(R.string.restore_choice_title)))
        settle()
        capture("restore-dark-200-choice")
        rule.onNodeWithText(str(R.string.action_cancel)).performScrollTo().performClick()
        settle()

        pick(fitNotes)
        waitFor(hasText(str(R.string.import_choice_title)))
        rule.onNodeWithText(str(R.string.restore_add)).performScrollTo().performClick()
        rule.waitUntil(LONG_TIMEOUT) {
            rule.onAllNodes(hasText(str(R.string.import_added_title))).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
        capture("restore-dark-200-summary")
    }

    /** Restore's database steps can be held part-way, so the progress dialog can be captured (as in ImportTest). */
    private fun useRestoreWithPausableFiles(): PausingDatabaseFiles {
        val files = PausingDatabaseFiles(koin.get())
        koin.loadModules(
            listOf(module { single { RestoreService(files, get(), get(), get(), get(), get()) } }),
            allowOverride = true,
        )
        pausableFiles = files
        return files
    }

    private var pausableFiles: PausingDatabaseFiles? = null

    private val documents by lazy {
        File(context.filesDir, "design-review-documents").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    /** A backup of the current data, as Save Backup writes it, named as in the comp. */
    private fun ironIndexBackup(): File = File(documents, "IronIndex_Backup_2026_12_01.ironindex").apply {
        writeBytes(runBlocking { koin.get<BackupCreator>().create(includeTimestamp = false) }.bytes)
    }

    private fun openSettings() {
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        waitFor(hasText(str(R.string.settings_backup)))
    }

    /** Restore / Import, with the system file picker answering [file]. */
    /** Picks [file] for Restore / Import and waits for the dialog titled [title]. */
    private fun pickAndWait(file: File, @StringRes title: Int) {
        pick(file)
        waitFor(hasText(str(title)))
    }

    private fun pick(file: File) {
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))))
        rule.onNodeWithText(str(R.string.settings_restore)).performScrollTo().performClick()
    }

    private var fontScale = 1f
    private var launched = false
    private var darkTheme by mutableStateOf(false)

    /** Sets the content once; later calls switch the theme and go back to Home by recreating the content. */
    private fun launch(dark: Boolean) {
        darkTheme = dark
        if (!launched) {
            rule.setContent {
                val key = darkTheme
                key(key) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
                        IronIndexTheme(darkTheme = key) { AppNavHost() }
                    }
                }
            }
            launched = true
        }
        rule.waitForIdle()
    }

    private fun openFromHome(name: String) {
        rule.onAllNodes(verticalList())[0].performScrollToNode(hasText(name))
        // The name, not the card's centre: scrolled into view, the day's last card sits under Home's FAB, which would
        // take a tap in the middle of the card.
        rule.onNodeWithText(name, useUnmergedTree = true).performClick()
        waitFor(hasText(str(R.string.track_save)) or hasText(str(R.string.track_update)))
    }

    /** Saves the whole device screen (status bar, dialogs, sheets and scrims included) as a PNG. */
    private fun capture(name: String) {
        rule.waitForIdle()
        runCatching {
            val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?.let { File(it, "design-review") }
                ?: File(context.getExternalFilesDir(null), "design-review")
            folder.mkdirs()
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { Log.w(TAG, "Couldn't save $name", it) }
    }

    /** Lets animations (sheets, dialogs, the timer pill) finish before a capture. */
    private fun settle() {
        rule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        rule.waitForIdle()
    }

    /** A vertical lazy list; Home's day pager is a horizontal one. */
    private fun verticalList() = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(VerticalScrollAxisRange)

    /** A set row, by the start of its spoken description ("Set 2, …"). */
    private fun setRow(number: Int) =
        hasContentDescription(str(R.string.set_row_number, number) + ",", substring = true)

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The exercise list, from Home's *Add exercise* (a day with sets) or *Start New Workout* (an empty day). */
    private fun openPicker() {
        rule.waitForIdle()
        val add = hasContentDescription(str(R.string.home_add_exercise))
        if (rule.onAllNodes(add).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNode(add).performClick()
        } else {
            rule.onNodeWithText(str(R.string.home_start_new_workout)).performClick()
        }
        waitFor(hasText(str(R.string.picker_section_all)))
        settle()
    }

    private fun closeKeyboard() {
        Espresso.closeSoftKeyboard()
        settle()
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** A month grid day, by the start of its spoken label: "Thursday, November 19, 2026, …". */
    private fun dayCell(date: LocalDate): SemanticsMatcher {
        val prefix = formatLongDate(date, includeYear = true, locale())
        return SemanticsMatcher("day $date") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true &&
                node.config.getOrNull(SemanticsProperties.Role) == Role.Button
        }
    }

    private fun locale() = context.resources.configuration.locales[0]

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)

    /** True when the runner was given `designReview=true`; CI's full run isn't. */
    private fun reviewing(): Boolean = InstrumentationRegistry.getArguments().getString("designReview") == "true"

    private companion object {
        const val DOUBLE_TEXT = 2f
        const val TAG = "DesignReviewCapture"
        const val TIMEOUT = 5_000L
        const val LONG_TIMEOUT = 15_000L
        const val SETTLE_MS = 600L
        const val PILL_REST_SECONDS = 30
        const val BENCH = 37L
        const val SQUAT = 65L
        const val PUSHDOWN = 21L
        const val TREADMILL = 99L
        const val LATERAL_RAISE = 3L
        const val HAMMER_CURL = 32L
        const val INCLINE_BENCH = 39L
        const val DEADLIFT = 48L
        const val HACK_SQUAT = 68L
        const val ROMANIAN_DEADLIFT = 73L
        const val KETTLEBELL_SWING = 79L
        const val SEATED_CALF_RAISE = 82L
        const val HANGING_LEG_RAISE = 91L
        const val PLANK = 92L
        const val BENCH_NAME = "Barbell Flat Bench Press"
        const val SQUAT_NAME = "Barbell Squat"
        const val DEADLIFT_NAME = "Barbell Deadlift"
        const val KETTLEBELL_SWING_NAME = "Kettlebell Swing"
        const val INCLINE_DUMBBELL_NAME = "Dumbbell Incline Bench Press"
        const val TREADMILL_NAME = "Treadmill Running"
        const val MEET_PREP = "Meet Prep · Block 2"
        const val PUSH_PULL_LEGS = "Push Pull Legs"
        const val DAY_SQUAT = "Day 1 · Squat"
        const val DAY_BENCH = "Day 2 · Bench"
        const val YEAR_AGO_DAYS = 362
        const val DETAIL_DAYS_AGO = 5
        const val WORKOUT_START_HOUR = 18
        const val WORKOUT_END_MINUTE = 10
    }
}
