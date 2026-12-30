package app.liftmatrix.android.ui.home

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.activity.compose.ReportDrawnWhen
import app.liftmatrix.android.R
import app.liftmatrix.android.perf.BenchmarkTags
import app.liftmatrix.android.perf.Interaction
import app.liftmatrix.android.perf.Interactions
import app.liftmatrix.android.perf.endsInteractionWhenDrawn
import app.liftmatrix.android.ui.calendar.CalendarMode
import app.liftmatrix.android.ui.calendar.TransferDialogs
import app.liftmatrix.android.ui.calendar.TransferRequest
import app.liftmatrix.android.ui.calendar.transferredMessage
import app.liftmatrix.android.ui.components.stepToPage
import app.liftmatrix.android.ui.format.dayTitle
import app.liftmatrix.android.ui.theme.DayTitleStyle
import app.liftmatrix.android.ui.theme.IronTheme
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

private const val PAGE_COUNT = 1000
private const val MIDDLE_PAGE = PAGE_COUNT / 2
private const val JUMP_DAYS = 7

/** What the pager pages through: every day around [anchor], or only dates with data (Detail §4.1). */
private class DayPages(val anchor: LocalDate, val skipDates: List<LocalDate>?) {
    val count: Int get() = skipDates?.size ?: PAGE_COUNT

    fun dateFor(page: Int): LocalDate =
        skipDates?.getOrNull(page) ?: anchor.plus(DatePeriod(days = page - MIDDLE_PAGE))

    fun pageFor(date: LocalDate): Int =
        skipDates?.indexOf(date)?.takeIf { it >= 0 }
            ?: (MIDDLE_PAGE + anchor.daysUntil(date)).coerceIn(0, PAGE_COUNT - 1)
}

/**
 * Home (Detail §4.1, FR-010, US1): a day pager around the global current date. Each page shows the summary row and one
 * card per exercise with every set; the whole card opens the exercise, a long press starts selection mode.
 */
@Suppress("LongMethod", "LongParameterList")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    todayReselections: Int,
    onOpenExercise: (exerciseId: Long) -> Unit,
    onAddExercise: () -> Unit,
    onPickReplacement: (fromExerciseId: Long) -> Unit,
    replacement: ReplacementRequest?,
    onReplacementHandled: () -> Unit,
    onOpenCalendarMode: (CalendarMode, LocalDate) -> Unit,
    onOpenRoutines: () -> Unit,
) {
    val date by viewModel.date.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var transfer by remember { mutableStateOf<TransferRequest?>(null) }
    val skipEmpty by viewModel.skipEmptyDates.collectAsStateWithLifecycle()
    val dataDates by viewModel.datesWithData.collectAsStateWithLifecycle()
    val today = viewModel.today()
    val scope = rememberCoroutineScope()

    // Skip mode pages through dates with data, plus today and the date shown when the mode started.
    val entryDate = remember(skipEmpty) { date }
    val pages = remember(skipEmpty, dataDates, today) {
        DayPages(
            anchor = viewModel.anchor,
            skipDates = if (skipEmpty) (dataDates + today + entryDate).sorted() else null,
        )
    }
    val pagerState = rememberPagerState(initialPage = pages.pageFor(date)) { pages.count }
    val selection = rememberHomeSelection()
    val currentDay by remember(date) { viewModel.day(date) }.collectAsStateWithLifecycle(initialValue = null)
    // A cold start is done once the day's log shows (SC-002): Macrobenchmark reads it as time to full display.
    ReportDrawnWhen { currentDay != null }
    // The day a Previous or Next tap is heading for, until its page is drawn (T181).
    var switchTarget by remember { mutableStateOf<LocalDate?>(null) }
    val switchDay: (Int) -> Unit = { step ->
        switchTarget = pages.dateFor(pagerState.currentPage + step)
        Interactions.begin(Interaction.DAY_SWITCH)
        scope.launch { pagerState.stepToPage(pagerState.currentPage + step) }
    }
    val openExercise: (Long) -> Unit = { exerciseId ->
        Interactions.begin(Interaction.EXERCISE_OPEN)
        onOpenExercise(exerciseId)
    }

    LaunchedEffect(todayReselections) { if (todayReselections > 0) viewModel.goToToday() }
    LaunchedEffect(pages, date) {
        val target = pages.pageFor(date)
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
    }
    LaunchedEffect(pagerState, pages) {
        snapshotFlow { pagerState.settledPage }.collect { page -> viewModel.setDate(pages.dateFor(page)) }
    }
    LaunchedEffect(date) { selection.clear() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            if (selection.active) {
                SelectionTopBar(
                    selection = selection,
                    day = currentDay,
                    onDelete = { ids -> viewModel.deleteExercises(date, ids) },
                    onReorder = { order -> viewModel.reorderExercises(date, order) },
                    onReplace = onPickReplacement,
                )
            } else {
                // No app bar and no badge (spec.md Session 2026-12-16): the date bar is the top row and holds ⋮.
                DateBar(
                    date = date,
                    today = today,
                    onPrevious = { switchDay(-1) },
                    onNext = { switchDay(1) },
                    onJumpBack = { jump(pagerState, pages, scope, date, -1, skipEmpty, viewModel) },
                    onJumpForward = { jump(pagerState, pages, scope, date, 1, skipEmpty, viewModel) },
                    onToday = viewModel::goToToday,
                ) {
                    DayMenuButton(
                        date = date,
                        day = currentDay,
                        viewModel = viewModel,
                        onCalendarMode = { mode -> onOpenCalendarMode(mode, date) },
                        onRoutines = onOpenRoutines,
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !selection.active,
                beyondViewportPageCount = 0,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val pageDate = pages.dateFor(page)
                val day by remember(pageDate) { viewModel.day(pageDate) }
                    .collectAsStateWithLifecycle(initialValue = null)
                day?.let {
                    Box(Modifier.endsInteractionWhenDrawn(Interaction.DAY_SWITCH, ready = pageDate == switchTarget)) {
                        DayPage(
                            day = it,
                            viewModel = viewModel,
                            selection = selection.takeIf { pageDate == date },
                            onOpenExercise = openExercise,
                            onAddExercise = onAddExercise,
                            onReorder = { order -> viewModel.reorderExercises(pageDate, order) },
                            onCopyPrevious = { transfer = it },
                        )
                    }
                }
            }
        }
        if (!selection.active && currentDay?.isEmpty == false) {
            val fabLabel = stringResource(R.string.home_add_exercise)
            ExtendedFloatingActionButton(
                onClick = onAddExercise,
                // The extended FAB hides its text from TalkBack and is announced by the icon's description.
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = fabLabel) },
                text = { Text(fabLabel) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.align(Alignment.BottomEnd).padding(IronTheme.spacing.screenMargin),
            )
        }
    }

    ReplaceSetsDialog(
        request = replacement,
        day = currentDay,
        viewModel = viewModel,
        onDone = {
            selection.clear()
            onReplacementHandled()
        },
    )
    transfer?.let { request ->
        TransferDialogs(
            request = request,
            onDone = {
                transfer = null
                Toast.makeText(context, transferredMessage(context, it, viewModel.today()), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { transfer = null },
        )
    }
}

@Suppress("LongParameterList")
private fun jump(
    pagerState: PagerState,
    pages: DayPages,
    scope: kotlinx.coroutines.CoroutineScope,
    date: LocalDate,
    direction: Int,
    skipEmpty: Boolean,
    viewModel: HomeViewModel,
) {
    // Press and hold jumps 7 days, or 1 date in skip mode (Detail §4.1).
    if (skipEmpty) {
        scope.launch { pagerState.stepToPage(pagerState.currentPage + direction) }
    } else {
        viewModel.setDate(date.plus(DatePeriod(days = JUMP_DAYS * direction)))
        scope.launch { pagerState.scrollToPage(pages.pageFor(date.plus(DatePeriod(days = JUMP_DAYS * direction)))) }
    }
}

@Suppress("LongParameterList")
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DateBar(
    date: LocalDate,
    today: LocalDate,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpBack: () -> Unit,
    onJumpForward: () -> Unit,
    onToday: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val title = dayTitle(date, today)
    val description = stringResource(R.string.home_date_description, title.spoken)
    // Home design: at least 64 dp, 4 dp all round, five 48 dp columns with the date in the middle one. The empty slot
    // balances ⋮ so the date stays centred between the arrows.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.appBar)
            .padding(4.dp),
    ) {
        Spacer(Modifier.size(IronTheme.spacing.touchTarget))
        RoundArrow(
            icon = R.drawable.ic_chevron_left,
            description = stringResource(R.string.home_previous_day),
            longPressLabel = stringResource(R.string.home_jump_back),
            onClick = onPrevious,
            onLongClick = onJumpBack,
            modifier = Modifier.testTag(BenchmarkTags.PREVIOUS_DAY),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = IronTheme.spacing.touchTarget)
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(role = Role.Button, onClick = onToday)
                // The screen's heading for TalkBack, now that Home has no app bar title.
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    heading()
                }
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(title.title, style = DayTitleStyle, textAlign = TextAlign.Center)
            Text(
                title.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        RoundArrow(
            icon = R.drawable.ic_chevron_right,
            description = stringResource(R.string.home_next_day),
            longPressLabel = stringResource(R.string.home_jump_forward),
            onClick = onNext,
            onLongClick = onJumpForward,
            modifier = Modifier.testTag(BenchmarkTags.NEXT_DAY),
        )
        menu()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoundArrow(
    icon: Int,
    description: String,
    longPressLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(IronTheme.spacing.touchTarget)
            .clip(IronTheme.shapes.full)
            .background(IronTheme.colors.ironCard)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = longPressLabel,
            )
            .semantics { contentDescription = description },
    ) {
        Icon(painterResource(icon), contentDescription = null)
    }
}
