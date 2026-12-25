package app.liftmatrix.android.ui.calendar

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.EmptyState
import app.liftmatrix.android.ui.components.EmptyStateButton
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import app.liftmatrix.android.ui.exercises.CategoryDot
import app.liftmatrix.android.ui.format.longDate
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.CardTitleStyle
import app.liftmatrix.android.ui.theme.ChipLabelStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.withWeight
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * The Calendar tab (Detail §7, §7.1): the month grid or the history list, and the filter. Tapping a day selects it;
 * while the selected day has a workout that passes the filter, the workout panel shows it, with *Details* and *Go to
 * date*. The list view's day cards open workout detail.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: CalendarViewModel, actions: CalendarActions) {
    val data by viewModel.data.collectAsStateWithLifecycle()
    val weekStart by viewModel.firstDayOfWeek.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val reference by viewModel.days.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val monthList = rememberLazyListState(initialFirstVisibleItemIndex = monthIndex(viewModel.selected))
    var filtering by rememberSaveable { mutableStateOf(false) }
    val todaySelected = stringResource(R.string.calendar_today_selected)
    val removed = stringResource(R.string.filter_removed)
    val firstDay = firstDayOfWeek(weekStart)

    Column(Modifier.fillMaxSize()) {
        // Calendar design: the title, then Go to today, the Month / List toggle and Filter, last at the right.
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.nav_calendar),
                    modifier = Modifier.padding(start = IronTheme.spacing.topLevelTitleInset),
                )
            },
            actions = {
                IconButton(onClick = {
                    val today = viewModel.selectToday()
                    scope.launch { monthList.animateScrollToItem(monthIndex(today)) }
                    Toast.makeText(context, todaySelected, Toast.LENGTH_SHORT).show()
                }) {
                    Icon(painterResource(R.drawable.ic_today), stringResource(R.string.calendar_today))
                }
                ViewToggle(viewModel)
                FilterAction(active = filter.isActive, onClick = { filtering = true })
            },
        )
        if (filter.isActive) {
            FilteredChip(
                text = filterSummary(filter, reference, viewModel.numbers),
                onClear = {
                    viewModel.clearFilter()
                    Toast.makeText(context, removed, Toast.LENGTH_SHORT).show()
                },
            )
        }
        when (viewModel.view) {
            CalendarView.MONTH -> MonthContent(
                viewModel = viewModel,
                data = data,
                style = MonthGridStyle(
                    today = viewModel.today,
                    selected = viewModel.selected,
                    firstDayOfWeek = firstDay,
                    clickLabel = R.string.calendar_select_day,
                    categories = categories,
                ),
                monthList = monthList,
                actions = actions,
            )
            CalendarView.LIST -> CalendarListView(viewModel, data, onOpenDay = actions.onOpenDay)
        }
    }

    if (filtering) {
        FilterSheet(
            viewModel = viewModel,
            initial = filter,
            onApply = {
                viewModel.applyFilter(it)
                filtering = false
            },
            onReset = {
                viewModel.clearFilter()
                filtering = false
                Toast.makeText(context, removed, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { filtering = false },
        )
    }
}

/**
 * The month view: the grid, and the workout panel while the selected day has a workout that passes the filter (Detail
 * §7.1). In portrait the panel is pinned under the grid and takes at most [PANEL_MAX_SHARE] of the height; in
 * landscape it sits beside the grid. A day tap only selects the day.
 */
@Composable
private fun MonthContent(
    viewModel: CalendarViewModel,
    data: CalendarData,
    style: MonthGridStyle,
    monthList: LazyListState,
    actions: CalendarActions,
) {
    val newUser = data.loaded && !data.hasHistory
    val showPanel = !newUser && data.days[style.selected]?.hasSets == true
    // When the panel appears or the selection moves, the selected week is scrolled clear of the panel.
    var reveal by remember { mutableIntStateOf(0) }
    LaunchedEffect(showPanel, style.selected) { if (showPanel) reveal++ }
    val gridStyle = style.copy(revealRequest = reveal)

    Column(Modifier.fillMaxSize()) {
        WeekdayHeader(style.firstDayOfWeek)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val panelMaxHeight = maxHeight * PANEL_MAX_SHARE
            val besideMaxHeight = maxHeight - 32.dp
            // The empty-state card sits under today's month, never over a day, so every day keeps its whole touch
            // target (SC-010).
            val grid: @Composable (Modifier) -> Unit = { modifier ->
                MonthGrid(
                    monthList,
                    data.days,
                    gridStyle,
                    viewModel::select,
                    modifier,
                    belowToday = if (newUser) ({ EmptyCalendar { actions.onGoTo(viewModel.today) } }) else null,
                )
            }
            val panel: @Composable (Dp, Modifier) -> Unit = { limit, modifier ->
                WorkoutPanel(
                    viewModel = viewModel,
                    date = style.selected,
                    maxHeight = limit,
                    onDetails = { actions.onOpenDay(style.selected) },
                    onGoTo = { actions.onGoTo(style.selected) },
                    modifier = modifier,
                )
            }
            when {
                !showPanel -> grid(Modifier.fillMaxSize())
                landscape -> Row(Modifier.fillMaxSize()) {
                    grid(Modifier.weight(1f).fillMaxHeight())
                    panel(besideMaxHeight, Modifier.width(PANEL_WIDTH).padding(16.dp))
                }
                else -> Column(Modifier.fillMaxSize()) {
                    grid(Modifier.weight(1f).fillMaxWidth())
                    panel(
                        panelMaxHeight,
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

private val PANEL_WIDTH = 320.dp
private const val PANEL_MAX_SHARE = 0.4f

@Composable
private fun ViewToggle(viewModel: CalendarViewModel) {
    if (viewModel.view == CalendarView.MONTH) {
        IconButton(onClick = { viewModel.view = CalendarView.LIST }) {
            Icon(painterResource(R.drawable.ic_view_list), stringResource(R.string.calendar_list_view))
        }
    } else {
        IconButton(onClick = { viewModel.view = CalendarView.MONTH }) {
            // The grid glyph, so it doesn't look like the Today action's calendar beside it (tokens.md Icons).
            Icon(painterResource(R.drawable.ic_calendar_view_month), stringResource(R.string.calendar_month_view))
        }
    }
}

/** The filter action: when a filter is on, a filled Volt circle and a spoken "on", not colour alone (tokens.md). */
@Composable
private fun FilterAction(active: Boolean, onClick: () -> Unit) {
    val iron = IronTheme.colors
    IconButton(onClick = onClick) {
        val description = stringResource(if (active) R.string.calendar_filter_on else R.string.calendar_filter)
        if (active) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .background(iron.calFilterActive, CircleShape)
                    .border(1.dp, iron.onVolt, CircleShape),
            ) { Icon(painterResource(R.drawable.ic_filter_list), description, tint = iron.onVolt) }
        } else {
            Icon(painterResource(R.drawable.ic_filter_list), description)
        }
    }
}

/**
 * "Filtered · Barbell Squat · weight ≥ 150 kg", with a clear button (tokens.md cal.filterActive; Calendar design). The
 * chip looks 36 dp tall; its clear button is a whole 48 dp target that overhangs it by 6 dp above and below and 2 dp
 * at the end, as drawn.
 */
@Composable
private fun FilteredChip(text: String, onClear: () -> Unit) {
    val fill = MaterialTheme.colorScheme.secondaryContainer
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSecondaryContainer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, bottom = 2.dp)
                .heightIn(min = IronTheme.spacing.touchTarget)
                .drawBehind {
                    val overhang = CHIP_OVERHANG.toPx()
                    drawRoundRect(
                        color = fill,
                        topLeft = Offset(0f, overhang),
                        size = Size(size.width - CHIP_END_OVERHANG.toPx(), size.height - 2 * overhang),
                        cornerRadius = CornerRadius(CHIP_CORNER.toPx()),
                    )
                }
                .padding(start = 12.dp),
        ) {
            Text(
                stringResource(R.string.calendar_filtered, text),
                style = ChipLabelStyle.withWeight(FontWeight(FILTERED_CHIP_WEIGHT)),
                modifier = Modifier.weight(1f, fill = false).padding(vertical = CHIP_OVERHANG + 4.dp),
            )
            IconButton(onClick = onClear, modifier = Modifier.size(IronTheme.spacing.touchTarget)) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    stringResource(R.string.calendar_filter_clear),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private val CHIP_OVERHANG = 6.dp
private val CHIP_END_OVERHANG = 2.dp
private val CHIP_CORNER = 8.dp
private const val FILTERED_CHIP_WEIGHT = 650

/** The new-user state (Calendar design): no workout, comment or time anywhere yet. */
@Composable
private fun EmptyCalendar(onGoToToday: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.calendar_empty_title),
        message = stringResource(R.string.calendar_empty_message),
        card = true,
        modifier = Modifier.fillMaxWidth(),
    ) { EmptyStateButton(stringResource(R.string.calendar_go_to_today), onGoToToday) }
}

/**
 * The workout panel (Detail §7.1): the selected day's date, its exercises with their dots and set counts, then
 * *Details* (workout detail) and *Go to date* (Home on that date). The panel stays within [maxHeight] by scrolling its
 * exercises; the date and the buttons always show in full, even if at large text they alone are taller.
 */
@Suppress("LongParameterList") // The day, its height limit, its two actions and the modifier.
@Composable
private fun WorkoutPanel(
    viewModel: CalendarViewModel,
    date: LocalDate,
    maxHeight: Dp,
    onDetails: () -> Unit,
    onGoTo: () -> Unit,
    modifier: Modifier,
) {
    val day by remember(date) { viewModel.days.observe(date) }.collectAsStateWithLifecycle(initialValue = null)
    val title = longDate(date, includeYear = date.year != viewModel.today.year)
    Surface(color = IronTheme.colors.ironCard, shape = IronTheme.shapes.ironCard, modifier = modifier) {
        PanelColumn(
            maxHeight = maxHeight - PANEL_PADDING_VERTICAL * 2,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = PANEL_PADDING_VERTICAL),
        ) {
            Text(title, style = CardTitleStyle, modifier = Modifier.semantics { heading() })
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                day?.exercises.orEmpty().filter { it.countedSets.isNotEmpty() }.forEach { exercise ->
                    val count = exercise.countedSets.size
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        exercise.category?.let { CategoryDot(it.colour, size = 8) }
                        Spacer(Modifier.size(8.dp))
                        Text(
                            exercise.name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            pluralStringResource(R.plurals.sets_count, count, count),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            PanelButtons(
                modifier = Modifier.padding(top = 6.dp),
                first = {
                    PanelButton(
                        label = stringResource(R.string.calendar_workout_details),
                        spoken = stringResource(R.string.calendar_workout_details_spoken, title),
                        onClick = onDetails,
                    )
                },
                second = {
                    PanelButton(
                        label = stringResource(R.string.calendar_go_to_selected),
                        spoken = stringResource(R.string.calendar_go_to_date_spoken, title),
                        onClick = onGoTo,
                    )
                },
            )
        }
    }
}

/**
 * The panel's date, exercise list and buttons, 6 dp apart. The date and the buttons are measured first; the list gets
 * what is left of [maxHeight], but never less than [PANEL_LIST_MIN], and scrolls inside it.
 */
@Composable
private fun PanelColumn(maxHeight: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val (titleMeasurable, listMeasurable, buttonsMeasurable) = measurables
        val gap = PANEL_GAP.roundToPx()
        val free = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val title = titleMeasurable.measure(free)
        val buttons = buttonsMeasurable.measure(free)
        val fixed = title.height + buttons.height + gap * 2
        val listLimit = maxOf(maxHeight.roundToPx() - fixed, PANEL_LIST_MIN.roundToPx())
        val list = listMeasurable.measure(free.copy(maxHeight = listLimit))
        layout(constraints.maxWidth, fixed + list.height) {
            title.placeRelative(0, 0)
            list.placeRelative(0, title.height + gap)
            buttons.placeRelative(0, title.height + gap + list.height + gap)
        }
    }
}

private val PANEL_PADDING_VERTICAL = 14.dp
private val PANEL_GAP = 6.dp
private val PANEL_LIST_MIN = 48.dp

/** One of the panel's outlined buttons: at least 48 dp tall, 12 dp at the sides, its date in what TalkBack reads. */
@Composable
private fun PanelButton(label: String, spoken: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = outlinedButtonBorder(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier
            .heightIn(min = IronTheme.spacing.touchTarget)
            .semantics { contentDescription = spoken },
    ) { Text(label, style = ActionStyle, textAlign = TextAlign.Center) }
}

/**
 * The panel's two buttons side by side, equal in width and 8 dp apart, or stacked full width (first on top) when
 * either label won't fit on one line in half the width, as at large text.
 */
@Composable
private fun PanelButtons(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(content = { first(); second() }, modifier = modifier) { measurables, constraints ->
        val gap = PANEL_BUTTON_GAP.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap) / 2
        val sideBySide = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= half }
        if (sideBySide) {
            val height = measurables.maxOf { it.minIntrinsicHeight(half) }
            val placeables = measurables.map {
                it.measure(Constraints(minWidth = half, maxWidth = half, minHeight = height))
            }
            val rowHeight = placeables.maxOf { it.height }
            layout(width, rowHeight) {
                placeables[0].placeRelative(0, 0)
                placeables[1].placeRelative(width - half, 0)
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
            layout(width, placeables.sumOf { it.height } + gap) {
                placeables[0].placeRelative(0, 0)
                placeables[1].placeRelative(0, placeables[0].height + gap)
            }
        }
    }
}

private val PANEL_BUTTON_GAP = 8.dp
