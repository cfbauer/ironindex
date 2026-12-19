package app.ironindex.android.ui.calendar

import app.ironindex.android.ui.format.longDate
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.ironindex.android.ui.components.EmptyState
import app.ironindex.android.ui.components.EmptyStateButton
import app.ironindex.android.ui.components.MoreButton
import app.ironindex.android.ui.components.IronMenuItem
import app.ironindex.android.ui.components.IronDropdownMenu
import app.ironindex.android.ui.components.outlinedButtonBorder
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.exercises.CategoryDot
import app.ironindex.android.ui.theme.IronTheme
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.PaddingValues
import app.ironindex.android.ui.theme.withWeight
import app.ironindex.android.ui.theme.ChipLabelStyle
import app.ironindex.android.ui.theme.CompactLabelStyle
import app.ironindex.android.ui.theme.CardTitleStyle
import app.ironindex.android.ui.theme.ActionStyle

/**
 * The Calendar tab (Detail §7, §7.1): the month grid or the history list, the filter, the navigation bar with the
 * workout count, and the optional workout panel. Tapping a day selects it; with the panel off it also opens the day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: CalendarViewModel, actions: CalendarActions) {
    val data by viewModel.data.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val reference by viewModel.days.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val monthList = rememberLazyListState(initialFirstVisibleItemIndex = monthIndex(viewModel.selected))
    var filtering by rememberSaveable { mutableStateOf(false) }
    var workoutsOpen by rememberSaveable { mutableStateOf(false) }
    val todaySelected = stringResource(R.string.calendar_today_selected)
    val removed = stringResource(R.string.filter_removed)
    val firstDay = firstDayOfWeek(settings.firstDayOfWeek)

    fun showMonthOf(date: LocalDate) {
        scope.launch { monthList.animateScrollToItem(monthIndex(date)) }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.nav_calendar),
                    modifier = Modifier.padding(start = IronTheme.spacing.topLevelTitleInset),
                )
            },
            actions = {
                IconButton(onClick = {
                    showMonthOf(viewModel.selectToday())
                    Toast.makeText(context, todaySelected, Toast.LENGTH_SHORT).show()
                }) {
                    Icon(painterResource(R.drawable.ic_today), stringResource(R.string.calendar_today))
                }
                ViewToggle(viewModel)
                FilterAction(active = filter.isActive, onClick = { filtering = true })
                CalendarOverflow(viewModel, settings)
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
                    categoryDots = settings.categoryDots,
                    categories = categories,
                ),
                settings = settings,
                monthList = monthList,
                onDayClick = { date ->
                    viewModel.select(date)
                    if (!settings.workoutPanel) actions.onOpenDay(date)
                },
                onStep = { step ->
                    val date = if (step < 0) viewModel.selectPrevious() else viewModel.selectNext()
                    if (date == null) {
                        Toast.makeText(context, R.string.calendar_no_more, Toast.LENGTH_SHORT).show()
                    } else {
                        showMonthOf(date)
                    }
                },
                onOpenWorkouts = { workoutsOpen = true },
                actions = actions,
            )
            CalendarView.LIST -> CalendarListView(viewModel, data, settings, onOpenDay = actions.onOpenDay)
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
    if (workoutsOpen) {
        WorkoutsDialog(viewModel, data, settings, onOpenDay = actions.onOpenDay, onDismiss = { workoutsOpen = false })
    }
}

@Suppress("LongParameterList")
@Composable
private fun MonthContent(
    viewModel: CalendarViewModel,
    data: CalendarData,
    style: MonthGridStyle,
    settings: CalendarSettings,
    monthList: androidx.compose.foundation.lazy.LazyListState,
    onDayClick: (LocalDate) -> Unit,
    onStep: (Int) -> Unit,
    onOpenWorkouts: () -> Unit,
    actions: CalendarActions,
) {
    Column(Modifier.fillMaxSize()) {
        WeekdayHeader(style.firstDayOfWeek)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val grid: @Composable (Modifier) -> Unit = { modifier ->
                // The pill sits below the grid and the empty-state card under today's month, never over a day, so
                // every day keeps its whole touch target (SC-010).
                val newUser = data.loaded && !data.hasHistory
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    MonthGrid(
                        monthList,
                        data.days,
                        style,
                        onDayClick,
                        Modifier.weight(1f).fillMaxWidth(),
                        belowToday = if (newUser) ({ EmptyCalendar { actions.onGoTo(viewModel.today) } }) else null,
                    )
                    if (settings.navigationBar && !newUser) {
                        Box(Modifier.padding(vertical = 8.dp)) {
                            NavigationPill(data.workoutCount, onStep, onOpenWorkouts)
                        }
                    }
                }
            }
            val panel: @Composable (Modifier) -> Unit = { modifier ->
                WorkoutPanel(viewModel, viewModel.selected, onGoTo = { actions.onGoTo(viewModel.selected) }, modifier)
            }
            when {
                !settings.workoutPanel -> grid(Modifier.fillMaxSize())
                landscape -> Row(Modifier.fillMaxSize()) {
                    grid(Modifier.weight(1f).fillMaxHeight())
                    panel(Modifier.width(PANEL_WIDTH).padding(16.dp))
                }
                else -> Column(Modifier.fillMaxSize()) {
                    grid(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
        }
    }
}

private val PANEL_WIDTH = 320.dp
private val STRIP_HEIGHT = 52.dp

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

@Composable
private fun CalendarOverflow(viewModel: CalendarViewModel, settings: CalendarSettings) {
    var open by remember { mutableStateOf(false) }
    Box {
        MoreButton(description = stringResource(R.string.calendar_more), open = open, onClick = { open = true })
        IronDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // Each item leads with its icon (tokens.md Conventions, Menus; the round 6 Calendar ⋮ frames).
            val items = if (viewModel.view == CalendarView.MONTH) {
                listOf(
                    ViewOption(
                        R.string.calendar_workout_panel,
                        R.drawable.ic_bottom_panel_open,
                        settings.workoutPanel,
                        viewModel::setWorkoutPanel,
                    ),
                    ViewOption(
                        R.string.calendar_category_dots,
                        R.drawable.ic_more_horiz,
                        settings.categoryDots,
                        viewModel::setCategoryDots,
                    ),
                    ViewOption(
                        R.string.calendar_navigation_bar,
                        R.drawable.ic_arrow_range,
                        settings.navigationBar,
                        viewModel::setNavigationBar,
                    ),
                )
            } else {
                listOf(
                    ViewOption(
                        R.string.calendar_category_dots,
                        R.drawable.ic_more_horiz,
                        settings.listCategoryDots,
                        viewModel::setListCategoryDots,
                    ),
                    ViewOption(
                        R.string.calendar_category_names,
                        R.drawable.ic_label,
                        settings.listCategoryNames,
                        viewModel::setListCategoryNames,
                    ),
                    ViewOption(
                        R.string.calendar_show_sets,
                        R.drawable.ic_format_list_bulleted,
                        settings.listSets,
                        viewModel::setListSets,
                    ),
                )
            }
            items.forEach { option ->
                IronMenuItem(
                    text = stringResource(option.label),
                    icon = option.icon,
                    // Calendar design: a plain 20 dp ✓ in a 24 dp slot while the option is on, an empty slot while
                    // it is off. TalkBack reads the item as a checkbox with its state.
                    trailingIcon = {
                        Box(Modifier.size(CHECK_SLOT), contentAlignment = Alignment.Center) {
                            if (option.checked) {
                                Icon(
                                    painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(CHECK_ICON),
                                )
                            }
                        }
                    },
                    onClick = {
                        option.set(!option.checked)
                        open = false
                    },
                    modifier = Modifier.semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(option.checked)
                    },
                )
            }
        }
    }
}

private val CHECK_SLOT = 24.dp
private val CHECK_ICON = 20.dp

/** One of the ⋮ menu's display options: its label, its leading icon, whether it is on, and how to change it. */
private data class ViewOption(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val checked: Boolean,
    val set: (Boolean) -> Unit,
)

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

/** ‹ N workouts ›: previous and next jump to the nearest date with events; the count opens the list (§7.1). */
@Composable
private fun NavigationPill(count: Int, onStep: (Int) -> Unit, onOpenWorkouts: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (IronTheme.colors.isDark) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = STRIP_HEIGHT).padding(horizontal = 2.dp),
        ) {
            IconButton(onClick = { onStep(-1) }) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.calendar_previous_workout))
            }
            TextButton(
                onClick = onOpenWorkouts,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
            ) {
                Text(
                    pluralStringResource(R.plurals.calendar_workouts, count, count),
                    style = CompactLabelStyle.withWeight(FontWeight.Bold),
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(onClick = { onStep(1) }) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.calendar_next_workout))
            }
        }
    }
}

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

/** The workout panel (Detail §7.1, `calendar_detail_visible`): the selected day's exercises and set counts. */
@Composable
private fun WorkoutPanel(
    viewModel: CalendarViewModel,
    date: LocalDate,
    onGoTo: () -> Unit,
    modifier: Modifier,
) {
    val day by remember(date) { viewModel.days.observe(date) }.collectAsStateWithLifecycle(initialValue = null)
    Surface(color = IronTheme.colors.ironCard, shape = IronTheme.shapes.ironCard, modifier = modifier) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                longDate(date, includeYear = date.year != viewModel.today.year),
                style = CardTitleStyle,
                modifier = Modifier.semantics { heading() },
            )
            val exercises = day?.exercises.orEmpty().filter { it.countedSets.isNotEmpty() }
            if (exercises.isEmpty()) {
                Text(
                    stringResource(R.string.home_nothing_logged),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            exercises.forEach { exercise ->
                val count = exercise.countedSets.size
                Row(verticalAlignment = Alignment.CenterVertically) {
                    exercise.category?.let { CategoryDot(it.colour, size = 8) }
                    Spacer(Modifier.size(8.dp))
                    Text(exercise.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        pluralStringResource(R.plurals.sets_count, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(
                onClick = onGoTo,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                border = outlinedButtonBorder(),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = IronTheme.spacing.touchTarget),
            ) { Text(stringResource(R.string.calendar_go_to_selected), style = ActionStyle) }
        }
    }
}

/** The navigation bar's *Workouts* dialog: the history list (Detail §7.1). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutsDialog(
    viewModel: CalendarViewModel,
    data: CalendarData,
    settings: CalendarSettings,
    onOpenDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.calendar_workouts_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_close))
                        }
                    },
                )
                CalendarListView(viewModel, data, settings, onOpenDay = {
                    onDismiss()
                    onOpenDay(it)
                })
            }
        }
    }
}
