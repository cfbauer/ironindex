package app.liftmatrix.android.ui.home

import app.liftmatrix.android.ui.format.shortDate
import androidx.compose.runtime.getValue
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.perf.BenchmarkTags
import app.liftmatrix.android.ui.calendar.PreviousWorkout
import app.liftmatrix.android.ui.calendar.TransferKind
import app.liftmatrix.android.ui.calendar.TransferRequest
import app.liftmatrix.android.ui.calendar.WorkoutTransfer
import app.liftmatrix.android.ui.components.SetRow
import app.liftmatrix.android.ui.format.dayTitle
import app.liftmatrix.android.ui.format.setValues
import app.liftmatrix.android.ui.format.totalWeight
import app.liftmatrix.android.ui.format.weightIn
import app.liftmatrix.android.ui.format.weightUnit
import app.liftmatrix.android.ui.format.wholeNumber
import app.liftmatrix.android.ui.theme.CardTitleStyle
import app.liftmatrix.android.ui.theme.DayTitleStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.liftmatrix.android.ui.theme.SummaryLabelStyle
import app.liftmatrix.core.platform.NumberFormatter
import kotlinx.datetime.LocalDate
import org.koin.compose.koinInject

// A day's page on Home: summary row, exercise cards and the empty state (Detail §4.1, design brief).

@Composable
internal fun DayPage(
    day: HomeDay,
    viewModel: HomeViewModel,
    selection: HomeSelection?,
    onOpenExercise: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onReorder: (List<Long>) -> Unit,
    onCopyPrevious: (TransferRequest) -> Unit,
) {
    if (day.isEmpty) {
        EmptyDay(day.date, viewModel.today(), onAddExercise, onCopyPrevious)
        return
    }
    Column(Modifier.fillMaxSize()) {
        SummaryRow(day, viewModel)
        if (selection?.active == true) {
            SelectableCards(day = day, selection = selection, onReorder = onReorder)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = IronTheme.spacing.screenMargin,
                    end = IronTheme.spacing.screenMargin,
                    bottom = IronTheme.spacing.homeListBottomSpace,
                ),
                verticalArrangement = Arrangement.spacedBy(IronTheme.spacing.cardGap),
            ) {
                items(day.cards, key = { it.exerciseId }) { card ->
                    ExerciseCardView(
                        card = card,
                        onClick = { onOpenExercise(card.exerciseId) },
                        onLongClick = { selection?.start(card.exerciseId) },
                        modifier = Modifier.testTag(BenchmarkTags.EXERCISE_CARD),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(day: HomeDay, viewModel: HomeViewModel) {
    val units by viewModel.unitSystem.collectAsStateWithLifecycle()
    val unit = units.weightUnit()
    val exercises: @Composable (Modifier) -> Unit = {
        SummaryTile(wholeNumber(day.summary.exerciseCount), null, stringResource(R.string.home_summary_exercises), it)
    }
    val sets: @Composable (Modifier) -> Unit = {
        SummaryTile(wholeNumber(day.summary.countedSets), null, stringResource(R.string.home_summary_sets), it)
    }
    val total: @Composable (Modifier) -> Unit = {
        SummaryTile(
            totalWeight(weightIn(day.summary.totalWeightKg, unit)),
            unit.symbol,
            stringResource(R.string.home_summary_total_weight),
            it,
        )
    }
    val gap = Arrangement.spacedBy(8.dp)
    val padding = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
    if (LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE) {
        // Large text: three tiles across would break words, so total weight takes its own row (FR-097).
        Column(verticalArrangement = gap, modifier = padding) {
            Row(horizontalArrangement = gap) {
                exercises(Modifier.weight(1f))
                sets(Modifier.weight(1f))
            }
            total(Modifier.fillMaxWidth())
        }
    } else {
        // Equal heights: on a narrow screen the total's unit wraps below its number (FR-097) and its tile grows.
        Row(horizontalArrangement = gap, modifier = padding.height(IntrinsicSize.Min)) {
            exercises(Modifier.weight(1f).fillMaxHeight())
            sets(Modifier.weight(1f).fillMaxHeight())
            total(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun SummaryTile(value: String, unit: String?, label: String, modifier: Modifier) {
    // Three equal tiles, filled with ironCard and no outline (Home design; tokens.md Elevation, Number tiles).
    Surface(
        color = IronTheme.colors.ironCard,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            // The unit wraps below a long number instead of breaking it (FR-097: reflow, never clip).
            FlowRow(itemVerticalAlignment = Alignment.Bottom) {
                Text(value, style = IronTheme.numerals.summary, softWrap = false)
                if (unit != null) {
                    Text(
                        " $unit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(text = label, style = SummaryLabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * One exercise and every one of its sets, in order: no category, no set count, no "+N more" (Detail §4.1, US1
 * scenario 7). The whole card is the target; TalkBack reads the name and every set.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExerciseCardView(
    card: ExerciseCard,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    handle: (@Composable () -> Unit)? = null,
) {
    val numbers = koinInject<NumberFormatter>()
    Surface(
        color = IronTheme.colors.ironCard,
        shape = IronTheme.shapes.ironCard,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    Modifier.border(2.dp, IronTheme.colors.rowSelectedOutline, IronTheme.shapes.ironCard)
                } else {
                    Modifier
                },
            )
            .clip(IronTheme.shapes.ironCard)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onClickLabel = stringResource(R.string.home_open_exercise),
                onLongClickLabel = stringResource(R.string.home_select_exercise),
            ),
    ) {
        Column(Modifier.padding(bottom = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget).padding(start = 6.dp, end = 8.dp),
            ) {
                handle?.invoke()
                Text(
                    text = card.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                if (selected) SelectedTick()
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                card.sets.forEachIndexed { index, homeSet ->
                    SetRow(
                        number = index + 1,
                        values = setValues(homeSet.set.values, card.type, card.weightUnit, numbers),
                        isPersonalRecord = homeSet.set.isPersonalRecord,
                        isPlanned = homeSet.set.isPending,
                        hasComment = homeSet.hasComment,
                        compact = true,
                    )
                }
            }
        }
    }
}

/**
 * An empty date (Detail §4.1, Empty day design): *Start New Workout*, and *Copy Previous Workout* when an earlier
 * workout exists. That button names the workout ("Tue, Nov 24 · 3 exercises · 15 sets") and opens its set selection
 * dialog straight away; Home's ⋮ *Copy* › Copy Previous Workout picks any date from the calendar instead.
 */
@Composable
private fun EmptyDay(
    date: LocalDate,
    today: LocalDate,
    onAddExercise: () -> Unit,
    onCopyPrevious: (TransferRequest) -> Unit,
) {
    val title = dayTitle(date, today)
    val transfer = koinInject<WorkoutTransfer>()
    val previous by remember(date) { transfer.previousWorkout(date) }.collectAsStateWithLifecycle(initialValue = null)
    // Centred in the page; at large text it scrolls instead, so *Copy Previous Workout* isn't pushed off the bottom
    // (T303). The scroll keeps the page's height as the column's least, so the centring is unchanged when it fits.
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .clip(IronTheme.shapes.ironCard)
                .background(IronTheme.colors.ironCard),
        ) {
            Icon(
                painterResource(R.drawable.ic_fitness_center),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
        }
        // Empty day design: 14 dp between the icon, the title and the date, 26 dp before the buttons, 14 between them.
        Spacer(Modifier.height(EMPTY_DAY_GAP))
        Text(stringResource(R.string.home_nothing_logged), style = DayTitleStyle, textAlign = TextAlign.Center)
        Spacer(Modifier.height(EMPTY_DAY_GAP))
        Text(
            text = title.fullDate,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(EMPTY_DAY_BUTTONS_GAP))
        Button(
            onClick = onAddExercise,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = IronTheme.spacing.primaryButton),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.home_start_new_workout), style = IronTheme.numerals.saveLabel)
        }
        previous?.let { workout ->
            Spacer(Modifier.height(EMPTY_DAY_GAP))
            CopyPreviousButton(workout, today) {
                onCopyPrevious(TransferRequest(TransferKind.COPY, from = workout.date, to = date))
            }
        }
    }
}

@Composable
private fun CopyPreviousButton(workout: PreviousWorkout, today: LocalDate, onClick: () -> Unit) {
    val detail = stringResource(
        R.string.home_copy_previous_detail,
        shortDate(workout.date, includeYear = workout.date.year != today.year),
        pluralStringResource(R.plurals.exercises_count, workout.exercises, workout.exercises),
        pluralStringResource(R.plurals.sets_count, workout.sets, workout.sets),
    )
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = outlinedButtonBorder(),
        modifier = Modifier.fillMaxWidth().heightIn(min = COPY_PREVIOUS_MIN_HEIGHT),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null, Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.home_copy_previous), style = CardTitleStyle)
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val EMPTY_DAY_GAP = 14.dp
private val EMPTY_DAY_BUTTONS_GAP = 26.dp
private val COPY_PREVIOUS_MIN_HEIGHT = 64.dp

@Composable
private fun SelectedTick() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(IronTheme.shapes.full)
            .background(IronTheme.colors.tickFill)
            .border(1.5.dp, IronTheme.colors.tickOutline, IronTheme.shapes.full),
    ) {
        Icon(
            painterResource(R.drawable.ic_check),
            contentDescription = stringResource(R.string.selection_selected),
            tint = IronTheme.colors.tickCheck,
            modifier = Modifier.size(18.dp),
        )
    }
}
