package app.ironindex.android.ui.calendar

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.exercises.CategoryDot
import app.ironindex.android.ui.format.currentLocale
import app.ironindex.android.ui.format.skeletonDate
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.prefs.PrefKeys
import java.time.temporal.WeekFields
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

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
    val localeFirstDay = WeekFields.of(currentLocale()).firstDayOfWeek.value
    val firstDay = DayOfWeek(settings.firstDayOfWeek ?: PrefKeys.firstDayOfWeekFor(localeFirstDay))

    fun showMonthOf(date: LocalDate) {
        scope.launch { monthList.animateScrollToItem(monthIndex(date)) }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.nav_calendar)) },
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
                // The pill and the empty-state card sit below the grid, never over a day, so every day keeps its
                // whole touch target (SC-010).
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    MonthGrid(monthList, data.days, style, onDayClick, Modifier.weight(1f).fillMaxWidth())
                    when {
                        data.loaded && !data.hasHistory -> Box(Modifier.padding(16.dp)) {
                            EmptyCalendar { actions.onGoTo(viewModel.today) }
                        }
                        settings.navigationBar -> Box(Modifier.padding(vertical = 8.dp)) {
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

@Composable
private fun ViewToggle(viewModel: CalendarViewModel) {
    if (viewModel.view == CalendarView.MONTH) {
        IconButton(onClick = { viewModel.view = CalendarView.LIST }) {
            Icon(painterResource(R.drawable.ic_view_list), stringResource(R.string.calendar_list_view))
        }
    } else {
        IconButton(onClick = { viewModel.view = CalendarView.MONTH }) {
            Icon(painterResource(R.drawable.ic_calendar_month), stringResource(R.string.calendar_month_view))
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
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.calendar_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val items = if (viewModel.view == CalendarView.MONTH) {
                listOf(
                    Triple(R.string.calendar_workout_panel, settings.workoutPanel, viewModel::setWorkoutPanel),
                    Triple(R.string.calendar_category_dots, settings.categoryDots, viewModel::setCategoryDots),
                    Triple(R.string.calendar_navigation_bar, settings.navigationBar, viewModel::setNavigationBar),
                )
            } else {
                listOf(
                    Triple(R.string.calendar_category_dots, settings.listCategoryDots, viewModel::setListCategoryDots),
                    Triple(
                        R.string.calendar_category_names,
                        settings.listCategoryNames,
                        viewModel::setListCategoryNames,
                    ),
                    Triple(R.string.calendar_show_sets, settings.listSets, viewModel::setListSets),
                )
            }
            items.forEach { (label, checked, set) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    trailingIcon = {
                        Checkbox(checked = checked, onCheckedChange = null, colors = IronComponentColors.checkbox())
                    },
                    onClick = {
                        set(!checked)
                        open = false
                    },
                )
            }
        }
    }
}

/** "Filtered · Barbell Squat · weight ≥ 150 kg", with a clear button (tokens.md cal.filterActive). */
@Composable
private fun FilteredChip(text: String, onClear: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            Text(
                stringResource(R.string.calendar_filtered, text),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(onClick = onClear) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.calendar_filter_clear))
            }
        }
    }
}

/** ‹ N workouts ›: previous and next jump to the nearest date with events; the count opens the list (§7.1). */
@Composable
private fun NavigationPill(count: Int, onStep: (Int) -> Unit, onOpenWorkouts: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onStep(-1) }) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.calendar_previous_workout))
            }
            TextButton(
                onClick = onOpenWorkouts,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
            ) {
                Text(
                    pluralStringResource(R.plurals.calendar_workouts, count, count),
                    style = MaterialTheme.typography.titleSmall,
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
    Surface(
        color = IronTheme.colors.ironCard,
        shape = IronTheme.shapes.largeIncreased,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                stringResource(R.string.calendar_empty_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.calendar_empty_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onGoToToday,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
            ) { Text(stringResource(R.string.calendar_go_to_today)) }
        }
    }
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
    Surface(color = IronTheme.colors.ironCard, shape = IronTheme.shapes.largeIncreased, modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                skeletonDate(date, "EEEEMMMd"),
                style = MaterialTheme.typography.titleMedium,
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
                    exercise.category?.let { CategoryDot(it.colour, size = 10) }
                    Spacer(Modifier.size(10.dp))
                    Text(exercise.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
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
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = IronTheme.spacing.touchTarget),
            ) { Text(stringResource(R.string.calendar_go_to_selected)) }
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
