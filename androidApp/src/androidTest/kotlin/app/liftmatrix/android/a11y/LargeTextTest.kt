package app.liftmatrix.android.a11y

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.testing.SoftKeyboard
import app.liftmatrix.android.testing.SystemFontScale
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.android.ui.format.formatWeekday
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.SetValues
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * FR-097 at 200 % text on the 360 dp emulators: Home, the training screen, Calendar, Routines, Settings, About, and
 * the rest timer, restore choice and summary dialogs. The system font scale is set, as a person would set it, so
 * dialogs, menus and sheets, which are windows of their own, are at 200 % too. On every screen, page by page down each
 * scrolling list:
 * - every piece of text is laid out at 200 %;
 * - no text is cut short: no ellipsis and no overflow of the space it was given;
 * - no two pieces of text overlap;
 * - the accessibility checks pass (touch targets, contrast, labels), as on every UI test (SC-010).
 *
 * In a dialog, the title, every choice and every button can also be scrolled to and then shows whole.
 *
 * Each page is also saved as a PNG for review (`connected_android_test_additional_output/`, uploaded by CI).
 */
@RunWith(AndroidJUnit4::class)
class LargeTextTest {
    @get:Rule(order = 0)
    val fontScale = SystemFontScale(FONT_SCALE)

    @get:Rule(order = 1)
    val intents = IntentsRule()

    @get:Rule(order = 2)
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val koin = GlobalContext.get()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val log: TrainingLogRepository = koin.get()
    private val comments: CommentRepository = koin.get()
    private val today: LocalDate = koin.get<CurrentDay>().today()
    private val documents = File(context.filesDir, "large-text-documents")

    @Before
    fun setUp() {
        FreshInstall.reset()
        documents.deleteRecursively()
        documents.mkdirs()
        // A full day: a weighted exercise with a personal record and comments, another, and a timed one.
        val lastWeek = today.minus(DatePeriod(days = 7))
        log.insert(BENCH, lastWeek, SetValues(95.0, 5))
        val heavy = log.insert(BENCH, today, SetValues(102.5, 5))
        log.insert(BENCH, today, SetValues(97.5, 8))
        log.insert(BENCH, today, SetValues(92.5, 10))
        log.insert(SQUAT, today, SetValues(140.0, 3))
        log.insert(SQUAT, today, SetValues(150.0, 2))
        log.insert(PLANK, today, SetValues(durationSeconds = 95))
        comments.saveSetComment(heavy, "Paused at the chest, felt strong")
        comments.saveWorkoutComment(today, "Push day after a long week")
        koin.get<Recompute>().all()
    }

    @Test
    fun home() {
        launch()
        assertTextFitsOnEveryPage("home")
    }

    /**
     * Home's date bar on the other kinds of day (T303): *Today* fits between the arrows at 200 %, but *Yesterday*,
     * *Tomorrow* and a weekday don't. Wednesday is the longest English weekday.
     */
    @Test
    fun homeOnOtherDays() {
        launch()
        rule.onNodeWithContentDescription(str(R.string.home_previous_day)).performClick()
        waitFor(hasText(str(R.string.yesterday)))
        assertTextFitsOnEveryPage("home-yesterday")

        repeat(2) { rule.onNodeWithContentDescription(str(R.string.home_next_day)).performClick() }
        waitFor(hasText(str(R.string.tomorrow)))
        assertTextFitsOnEveryPage("home-tomorrow")

        stepHomeBackTo(lastBefore(DayOfWeek.WEDNESDAY), from = today.plus(DatePeriod(days = 1)), Locale.getDefault())
        assertTextFitsOnEveryPage("home-weekday")
    }

    /** Home's date in German, whose weekdays are longer: *Donnerstag*, over "24. Dezember". */
    @Test
    fun homeInGerman() {
        rule.setAccessibleContent {
            val german = Configuration(LocalConfiguration.current).apply { setLocale(Locale.GERMANY) }
            CompositionLocalProvider(LocalConfiguration provides german) { AppNavHost() }
        }
        rule.waitForIdle()
        stepHomeBackTo(lastBefore(DayOfWeek.THURSDAY), from = today, Locale.GERMANY)
        assertTextFitsOnEveryPage("home-german")
    }

    /**
     * Workout detail's date wraps in the app bar (T303). On a Wednesday, the longest English weekday: the setup's
     * workouts are today and a week ago, so one on the latest Wednesday is the page before today's.
     */
    @Test
    fun workoutDetail() {
        val wednesday = generateSequence(today) { it.minus(DatePeriod(days = 1)) }
            .first { it.dayOfWeek == DayOfWeek.WEDNESDAY }
        if (wednesday != today) log.insert(SQUAT, wednesday, SetValues(120.0, 5))
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        waitFor(hasText(str(R.string.calendar_workout_details)))
        rule.onNodeWithText(str(R.string.calendar_workout_details)).performClick()
        if (wednesday != today) {
            waitFor(hasContentDescription(str(R.string.workout_detail_previous)))
            rule.onNodeWithContentDescription(str(R.string.workout_detail_previous)).performClick()
        }
        waitFor(hasText(formatLongDate(wednesday, wednesday.year != today.year, Locale.getDefault())))
        assertTextFitsOnEveryPage("workout-detail")
    }

    @Test
    fun trainingScreen() {
        launch()
        rule.onNodeWithText(BENCH_NAME).performScrollTo().performClick()
        waitFor(hasText(str(R.string.track_save)))
        assertTextFitsOnEveryPage("training")
    }

    /**
     * The rest timer dialog: − and + restack below the number, and the title and the play circle can be reached. On
     * Android 13 and later notifications start off, so its banner shows too.
     */
    @Test
    fun restTimerDialog() {
        launch()
        rule.onNodeWithText(BENCH_NAME).performScrollTo().performClick()
        waitFor(hasText(str(R.string.track_save)))
        rule.onNodeWithContentDescription(str(R.string.rest_timer_open)).performClick()
        waitFor(hasContentDescription(str(R.string.rest_timer_less)))
        assertTextFitsOnEveryPage("rest-timer")
        val play = context.getString(R.string.rest_timer_play, "\u0000").substringBefore("\u0000")
        assertReachable(
            "rest-timer",
            hasText(str(R.string.rest_timer_title)),
            hasContentDescription(str(R.string.rest_timer_less)),
            hasContentDescription(str(R.string.rest_timer_more)),
            hasContentDescription(play, substring = true),
        )
    }

    /**
     * A new set comment opens with the keyboard up (T296), which leaves the dialog little room at 200 %. Its title,
     * text box, Cancel and Save can still be reached.
     */
    @Test
    fun newSetCommentWithTheKeyboardOpen() {
        launch()
        rule.onNodeWithText(BENCH_NAME).performScrollTo().performClick()
        waitFor(hasText(str(R.string.track_save)))
        // Set 1 has a comment; set 2 is the first without one.
        val add = hasContentDescription(str(R.string.set_comment_add))
        val list = hasScrollToNodeAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        rule.onAllNodes(list).onFirst().performScrollToNode(add)
        rule.onAllNodes(add).onFirst().performClick()
        val box = hasSetTextAction() and hasAnyAncestor(isDialog())
        waitFor(box)
        SoftKeyboard.awaitShown(rule, SoftKeyboard.dialogWindow())

        assertTextFitsOnEveryPage("set-comment")
        assertReachable(
            "set-comment",
            hasText(str(R.string.set_comment_title, 2)),
            box,
            hasText(str(R.string.action_cancel)),
            hasText(str(R.string.action_save)),
        )
    }

    /** Today has a workout, so the panel shows, and its two buttons are checked at 200 % (they stack if need be). */
    @Test
    fun calendar() {
        launch()
        rule.onNode(hasText(str(R.string.nav_calendar)) and navigationItem()).performClick()
        waitFor(hasContentDescription(str(R.string.calendar_filter)))
        waitFor(hasText(str(R.string.calendar_workout_details)))
        assertTextFitsOnEveryPage("calendar")
    }

    @Test
    fun routines() {
        val routines = koin.get<RoutineRepository>()
        val routine = (routines.create("Upper / lower split", "Four days a week") as NameSaveResult.Saved).id
        val day = (routines.addDay(routine, "Upper body, heavy") as NameSaveResult.Saved).id
        routines.addExercises(day, listOf(BENCH, SQUAT, PLANK))
        launch()
        rule.onNodeWithContentDescription(str(R.string.home_day_options)).performClick()
        rule.onNodeWithText(str(R.string.day_menu_routines)).performClick()
        waitFor(hasText("Upper / lower split"))
        assertTextFitsOnEveryPage("routines")

        rule.onNodeWithText("Upper / lower split").performClick()
        waitFor(hasContentDescription(str(R.string.routine_edit_action)))
        assertTextFitsOnEveryPage("routine")
    }

    @Test
    fun settings() {
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        waitFor(hasText(str(R.string.settings_backup)))
        assertTextFitsOnEveryPage("settings")
    }

    @Test
    fun about() {
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.about_title)).performScrollTo().performClick()
        waitFor(hasText(str(R.string.about_license)))
        assertTextFitsOnEveryPage("about")
    }

    /** The restore choice's option cards, then the *Add workouts* summary with every count line. */
    @Test
    fun restoreChoiceAndSummaryDialogs() {
        val missing = log.insert(SQUAT, today.minus(DatePeriod(days = 2)), SetValues(130.0, 5))
        comments.saveSetComment(missing, "From the backup")
        val backup = File(documents, "LiftMatrix_Backup.liftmatrix").apply {
            writeBytes(runBlocking { koin.get<BackupCreator>().create(includeTimestamp = false) }.bytes)
        }
        log.delete(missing)
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(backup))))
        launch()
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        rule.onNodeWithText(str(R.string.settings_restore)).performScrollTo().performClick()

        waitFor(hasText(str(R.string.restore_choice_title)))
        assertTextFitsOnEveryPage("restore-choice")
        assertReachable(
            "restore-choice",
            str(R.string.restore_choice_title),
            str(R.string.restore_add),
            str(R.string.restore_replace),
            str(R.string.action_cancel),
        )

        rule.onNodeWithText(str(R.string.restore_add)).performScrollTo().performClick()
        rule.waitUntil(LONG_TIMEOUT) {
            rule.onAllNodes(hasText(str(R.string.import_added_title))).fetchSemanticsNodes().isNotEmpty()
        }
        assertTextFitsOnEveryPage("restore-summary")
        assertReachable("restore-summary", str(R.string.import_added_title), str(R.string.action_ok))
    }

    private fun launch() {
        rule.setAccessibleContent { AppNavHost() }
        rule.waitForIdle()
    }

    /** The latest [day] at least two days before today, so Home titles it with its weekday. */
    private fun lastBefore(day: DayOfWeek): LocalDate =
        generateSequence(today.minus(DatePeriod(days = 2))) { it.minus(DatePeriod(days = 1)) }
            .first { it.dayOfWeek == day }

    /** Taps Home's previous day arrow from the day shown, [from], back to [date], and waits for its weekday title. */
    private fun stepHomeBackTo(date: LocalDate, from: LocalDate, locale: Locale) {
        repeat(date.daysUntil(from)) {
            rule.onNodeWithContentDescription(str(R.string.home_previous_day)).performClick()
            rule.waitForIdle()
        }
        waitFor(hasText(formatWeekday(date, locale)))
    }

    /**
     * Checks the top window (a dialog when one is open), then scrolls its longest list a page at a time, through the
     * same scroll action TalkBack uses, and checks again, until the end.
     */
    private fun assertTextFitsOnEveryPage(screen: String) {
        var page = 0
        do {
            rule.waitForIdle()
            val problems = clippedText() + overlappingText(atEnd = longestScrollingList() == null)
            screenshot("$screen-$page")
            assertEquals("Text that doesn't fit at 200 % on $screen, page $page:\n", "", problems.joinToString("\n"))
            rule.assertAccessible()
            page++
        } while (page < MAX_PAGES && scrollOnePage())
    }

    /** The top window's root: a dialog's or sheet's when one is open, else the activity's. */
    private fun topRoot(unmerged: Boolean = false): SemanticsNode =
        rule.onAllNodes(isRoot(), useUnmergedTree = unmerged).fetchSemanticsNodes().last()

    /** Every text node in the top window, with its unclipped layout. */
    private fun textNodes(): List<Pair<SemanticsNode, TextLayoutResult>> =
        descendants(topRoot(unmerged = true)).mapNotNull { node ->
            val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return@mapNotNull null
            val layouts = mutableListOf<TextLayoutResult>()
            if (action(layouts) && layouts.isNotEmpty()) node to layouts.first() else null
        }

    /**
     * Text cut short by an ellipsis, by its line limit, by the height it was given, or by a line wider than its box.
     * The layout from the semantics action is laid out at the full width it may take, so its own overflow-width flag
     * is always set and isn't used; each line's width is compared with the box instead.
     */
    private fun clippedText(): List<String> = textNodes().mapNotNull { (node, layout) ->
        val lines = 0 until layout.lineCount
        val widest = lines.maxOfOrNull { layout.getLineRight(it) - layout.getLineLeft(it) } ?: 0f
        val scale = layout.layoutInput.density.fontScale
        when {
            scale != FONT_SCALE -> "laid out at ${scale * PERCENT} % text: ${describe(node)}"
            lines.any { layout.isLineEllipsized(it) } -> "cut short with an ellipsis: ${describe(node)}"
            layout.multiParagraph.didExceedMaxLines -> "more lines than it may show: ${describe(node)}"
            layout.didOverflowHeight -> "taller than its space: ${describe(node)}"
            widest > layout.size.width + 1 -> "wider than its space: ${describe(node)}"
            splitsAWord(layout) -> "breaks inside a word: ${describe(node)}"
            else -> null
        }
    }

    /**
     * A line that starts inside a word: "Yesterd / ay", or a comma pushed onto a line of its own ("Wednesday / ,"). A
     * break after a space, a slash or a hyphen is fine.
     */
    private fun splitsAWord(layout: TextLayoutResult): Boolean {
        val text = layout.layoutInput.text.text
        return (1 until layout.lineCount).any { line ->
            val start = layout.getLineStart(line)
            start in 1 until text.length && text[start - 1].isLetterOrDigit() && !text[start].isWhitespace()
        }
    }

    /**
     * Pairs of text fully on screen whose bounds overlap by more than a pixel each way. Text partly scrolled out of
     * view, or not placed yet, isn't compared. A floating control over a list (Home's *Add exercise*)
     * is fine while the list can still scroll clear of it, so text in different scrolling layers is compared only
     * once [atEnd], when nothing can move out from under it any more.
     */
    private fun overlappingText(atEnd: Boolean): List<String> {
        // A list composes its next items before they scroll in, and a pager its neighbouring pages: not placed yet.
        val visible = textNodes().map { it.first }.filter { node ->
            val shown = node.boundsInRoot
            val whole = abs(shown.width - node.size.width) <= 1f && abs(shown.height - node.size.height) <= 1f
            node.layoutInfo.isPlaced && shown.width > 1f && whole
        }
        return visible.flatMapIndexed { i, a ->
            visible.drop(i + 1).mapNotNull { b ->
                val overlap = a.boundsInRoot.intersect(b.boundsInRoot)
                val related = isAncestor(a, b) || isAncestor(b, a)
                val sameLayer = scrollingAncestor(a)?.id == scrollingAncestor(b)?.id
                val compared = !related && (sameLayer || atEnd)
                if (compared && overlap.overlapsMoreThan(1f)) "overlap: ${describe(a)} and ${describe(b)}" else null
            }
        }
    }

    /**
     * Scrolls to each of [texts] in the top window, as TalkBack does when it moves to them, and checks each then shows
     * whole. Text that nothing scrolls must already show whole where it is.
     */
    private fun assertReachable(screen: String, vararg texts: String) =
        assertReachable(screen, *texts.map { hasText(it) }.toTypedArray())

    /** [assertReachable] for nodes found by [targets], such as a button known only by its label. */
    private fun assertReachable(screen: String, vararg targets: SemanticsMatcher) {
        val problems = targets.mapNotNull { matcher ->
            val target = rule.onNode(matcher and inTopWindow())
            if (scrollingAncestor(target.fetchSemanticsNode()) != null) target.performScrollTo()
            rule.waitForIdle()
            val node = target.fetchSemanticsNode()
            val shown = node.boundsInRoot
            val whole = abs(shown.width - node.size.width) <= 1f && abs(shown.height - node.size.height) <= 1f
            if (whole) null else "can't be scrolled into view: ${describe(node)}"
        }
        assertEquals("Out of reach at 200 % on $screen:\n", "", problems.joinToString("\n"))
    }

    private fun inTopWindow(): SemanticsMatcher {
        val top = topRoot().id
        return SemanticsMatcher("is in the top window") { node ->
            generateSequence(node) { it.parent }.last().id == top
        }
    }

    private fun scrollingAncestor(node: SemanticsNode): SemanticsNode? =
        generateSequence(node.parent) { it.parent }.firstOrNull {
            SemanticsProperties.VerticalScrollAxisRange in it.config ||
                SemanticsProperties.HorizontalScrollAxisRange in it.config
        }

    private fun Rect.overlapsMoreThan(pixels: Float) = width > pixels && height > pixels

    private fun isAncestor(ancestor: SemanticsNode, node: SemanticsNode): Boolean =
        generateSequence(node.parent) { it.parent }.any { it.id == ancestor.id }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        node.children.flatMap { listOf(it) + descendants(it) }

    /** The top window's longest list that can still scroll down, or null. */
    private fun longestScrollingList(): SemanticsNode? = (listOf(topRoot()) + descendants(topRoot()))
        .filter { node ->
            val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            range != null && range.value() < range.maxValue() && SemanticsActions.ScrollBy in node.config
        }
        .maxByOrNull { it.boundsInRoot.height }

    /** Scrolls the top window's longest list on by most of its height; false at the end or with no list. */
    private fun scrollOnePage(): Boolean {
        val list = longestScrollingList() ?: return false
        val range = list.config[SemanticsProperties.VerticalScrollAxisRange]
        val before = range.value()
        val scrollBy = checkNotNull(list.config[SemanticsActions.ScrollBy].action)
        rule.runOnUiThread { scrollBy(0f, list.boundsInRoot.height * PAGE_FRACTION) }
        rule.waitForIdle()
        return range.value() > before
    }

    private fun describe(node: SemanticsNode): String {
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
            ?: node.config.getOrNull(SemanticsProperties.EditableText)?.text
            ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        return "\"$text\" at ${node.boundsInRoot}"
    }

    /**
     * Saves the screen as a PNG for review; a failure to save is logged, not a test failure. A whole-screen shot, since
     * `captureToImage` on a dialog's root copies the activity's pixels instead of the dialog's.
     */
    private fun screenshot(name: String) {
        runCatching {
            val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?.let { File(it, "large-text") }
                ?: File(context.getExternalFilesDir(null), "large-text")
            folder.mkdirs()
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { Log.w(TAG, "Couldn't save the screenshot $name", it) }
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        rule.waitUntil(TIMEOUT) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private companion object {
        const val TAG = "LargeTextTest"
        const val FONT_SCALE = 2f
        const val PERCENT = 100
        const val PAGE_FRACTION = 0.8f
        const val MAX_PAGES = 12
        const val TIMEOUT = 5_000L
        const val LONG_TIMEOUT = 15_000L
        const val BENCH = 37L
        const val SQUAT = 65L
        const val PLANK = 92L
        const val BENCH_NAME = "Barbell Flat Bench Press"
    }
}
