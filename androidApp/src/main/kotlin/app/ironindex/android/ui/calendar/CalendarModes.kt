package app.ironindex.android.ui.calendar

import app.ironindex.android.ui.format.formatShortDate
import app.ironindex.android.ui.format.shortDate
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ironindex.android.R
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.domain.history.CalendarDay
import app.ironindex.core.domain.history.CalendarQueries
import app.ironindex.core.domain.history.DateRange
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/**
 * The calendar's picking modes (Detail §7), each opened from Home for the date Home is showing:
 * - [COPY_TO]: copy that date's workout to the date tapped;
 * - [COPY_FROM]: copy the tapped date's workout to that date (Copy Previous Workout);
 * - [MOVE_TO]: move that date's workout to the date tapped;
 * - [SELECT]: pick a workout for another screen (Add From Workout, User Story 6), through workout detail's *Select*.
 */
enum class CalendarMode { COPY_TO, COPY_FROM, MOVE_TO, SELECT }

/** Where a picking calendar leads: closing, a finished copy or move, or workout detail to confirm a selection. */
data class CalendarPickActions(
    val onClose: () -> Unit,
    val onTransferred: (TransferRequest) -> Unit,
    val onOpenDay: (LocalDate) -> Unit,
)

/** The month grid's switches that apply while picking. */
data class PickSettings(val categoryDots: Boolean = true, val firstDayOfWeek: Int? = null)

/** A picking calendar for [date], the date Home is showing: every date with events, no filter. */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // The mode and date, then what dependency injection provides.
class CalendarPickViewModel(
    val mode: CalendarMode,
    val date: LocalDate,
    queries: CalendarQueries,
    preferences: PreferenceStore,
    private val currentDay: CurrentDay,
    val transfer: WorkoutTransfer,
) : ViewModel() {
    val today: LocalDate get() = currentDay.today()

    /** The tapped date, drawn as selected; starts on [date]. */
    var selected by mutableStateOf(date)

    val days: StateFlow<Map<LocalDate, CalendarDay>> = queries.changes()
        .mapLatest {
            withContext(Dispatchers.IO) {
                queries.days(DateRange.ALL.start, DateRange.ALL.end).associateBy { it.date }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val settings: StateFlow<PickSettings> = combine(
        preferences.observe(PrefKeys.CALENDAR_CATEGORY_DOTS_VISIBLE),
        preferences.observe(PrefKeys.FIRST_DAY_OF_WEEK),
    ) { dots, week -> PickSettings(dots, week) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PickSettings())

    val categories: StateFlow<List<CategoryInfo>> = transfer.days.reference.map { it.categories }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** After a copy or move, Home shows the date the sets went to. */
    fun showOnHome(date: LocalDate) = currentDay.set(date)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * A calendar in a picking mode (Detail §7, Copy: pick a date design): a close button and the mode's title, a notice
 * saying what to tap, and the month grid. Copy and move open the set selection dialog for the tapped date; Select
 * opens workout detail, whose *Select* hands the date back. Tapping Home's own date, or (to copy from or select) a
 * date with nothing logged, explains itself in a toast instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarPickScreen(viewModel: CalendarPickViewModel, actions: CalendarPickActions) {
    val days by viewModel.days.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val monthList = rememberLazyListState(initialFirstVisibleItemIndex = monthIndex(viewModel.date))
    var request by remember { mutableStateOf<TransferRequest?>(null) }
    val mode = viewModel.mode

    fun toast(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun onDayClick(tapped: LocalDate) {
        if (tapped == viewModel.date && mode != CalendarMode.SELECT) {
            toast(R.string.calendar_mode_same_date)
            return
        }
        viewModel.selected = tapped
        scope.launch {
            when (mode) {
                CalendarMode.COPY_TO -> request = TransferRequest(TransferKind.COPY, viewModel.date, tapped)
                CalendarMode.MOVE_TO -> request = TransferRequest(TransferKind.MOVE, viewModel.date, tapped)
                CalendarMode.COPY_FROM, CalendarMode.SELECT -> when {
                    !viewModel.transfer.hasSets(tapped) -> toast(R.string.calendar_mode_nothing_logged)
                    mode == CalendarMode.SELECT -> actions.onOpenDay(tapped)
                    else -> request = TransferRequest(TransferKind.COPY, tapped, viewModel.date)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(mode.title)) },
            navigationIcon = {
                IconButton(onClick = actions.onClose) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_close))
                }
            },
        )
        Notice(noticeText(mode, viewModel.date, viewModel.today))
        val firstDay = firstDayOfWeek(settings.firstDayOfWeek)
        WeekdayHeader(firstDay)
        MonthGrid(
            state = monthList,
            days = days,
            style = MonthGridStyle(
                today = viewModel.today,
                selected = viewModel.selected,
                firstDayOfWeek = firstDay,
                categoryDots = settings.categoryDots,
                categories = categories,
            ),
            onDayClick = ::onDayClick,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
    }

    request?.let { shown ->
        TransferDialogs(
            request = shown,
            onDone = {
                request = null
                actions.onTransferred(it)
            },
            onDismiss = { request = null },
        )
    }
}

/** What to tap in this mode, in a 48 dp card under the title (Calendar design, "Copy: pick a date"). */
@Composable
private fun Notice(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = IronTheme.shapes.notice,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = IronTheme.spacing.touchTarget)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.size(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun noticeText(mode: CalendarMode, date: LocalDate, today: LocalDate): String = when (mode) {
    CalendarMode.COPY_TO -> stringResource(R.string.calendar_mode_copy_to_notice)
    CalendarMode.COPY_FROM ->
        stringResource(R.string.calendar_mode_copy_from_notice, shortDate(date, includeYear = date.year != today.year))
    CalendarMode.MOVE_TO -> stringResource(R.string.calendar_mode_move_to_notice)
    CalendarMode.SELECT -> stringResource(R.string.calendar_mode_select_notice)
}

private val CalendarMode.title: Int
    get() = when (this) {
        CalendarMode.COPY_TO, CalendarMode.COPY_FROM -> R.string.transfer_copy_title
        CalendarMode.MOVE_TO -> R.string.transfer_move_title
        CalendarMode.SELECT -> R.string.calendar_mode_select_title
    }

/**
 * "Sets copied to Thu, Nov 26" or "Sets moved to …": the toast after a copy or move, with the year only when it
 * isn't [today]'s.
 */
internal fun transferredMessage(context: Context, request: TransferRequest, today: LocalDate): String {
    val date = formatShortDate(
        request.to,
        includeYear = request.to.year != today.year,
        locale = context.resources.configuration.locales[0],
    )
    return context.getString(
        if (request.kind == TransferKind.COPY) R.string.transfer_copied else R.string.transfer_moved,
        date,
    )
}
