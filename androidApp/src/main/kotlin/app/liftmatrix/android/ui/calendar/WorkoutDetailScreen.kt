package app.liftmatrix.android.ui.calendar

import app.liftmatrix.android.ui.format.longDate
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.SetRow
import app.liftmatrix.android.ui.components.WrappingTopAppBar
import app.liftmatrix.android.ui.components.stepToPage
import app.liftmatrix.android.ui.format.setValues
import app.liftmatrix.android.ui.format.workoutTimeSpoken
import app.liftmatrix.android.ui.format.workoutTimeText
import app.liftmatrix.android.ui.home.WorkoutCommentDialog
import app.liftmatrix.android.ui.home.WorkoutTimeDialog
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.training.SetCommentDialog
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.liftmatrix.android.ui.theme.CardTitleStyle
import app.liftmatrix.android.ui.theme.LargeActionStyle
import app.liftmatrix.android.ui.theme.LargeMainActionStyle
import app.liftmatrix.android.ui.theme.withWeight
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * Workout detail (Detail §7.1, Workout detail design): one page per date, titled `EEEE, MMM d yyyy`, with the
 * workout time and comment at the top and every set grouped under its exercise. Swipe or use the arrows to move
 * between dates. The buttons depend on the mode: none when it is open only to look, one full-width *Go to this day*,
 * or *Cancel* and *Select*. The back arrow always closes it, so there is no *OK*.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(viewModel: WorkoutDetailViewModel, actions: WorkoutDetailActions) {
    val pages = viewModel.pages.collectAsStateWithLifecycle().value ?: return
    val pager = rememberPagerState(initialPage = pages.indexOf(viewModel.initialDate).coerceAtLeast(0)) { pages.size }
    val scope = rememberCoroutineScope()
    val date = pages[pager.currentPage]

    Column(Modifier.fillMaxSize()) {
        WrappingTopAppBar(
            title = longDate(date, includeYear = date.year != viewModel.today.year),
            // Between the back arrow and the two date arrows, "Wednesday," breaks inside itself at 200 % (T303).
            titleBelowAtLargeText = true,
            navigationIcon = {
                IconButton(onClick = actions.onClose) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                }
            },
            actions = {
                IconButton(
                    onClick = { scope.launch { pager.stepToPage(pager.currentPage - 1) } },
                    enabled = pager.currentPage > 0,
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.workout_detail_previous))
                }
                IconButton(
                    onClick = { scope.launch { pager.stepToPage(pager.currentPage + 1) } },
                    enabled = pager.currentPage < pages.lastIndex,
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.workout_detail_next))
                }
            },
        )
        HorizontalPager(state = pager, key = { pages[it].toString() }, modifier = Modifier.weight(1f)) { page ->
            DayPage(viewModel, pages[page])
        }
        if (viewModel.mode == WorkoutDetailMode.VIEW) {
            // No button row: keep the last card clear of the system navigation bar.
            Spacer(Modifier.navigationBarsPadding())
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailButtons(viewModel.mode, date, actions)
        }
    }
}

@Composable
private fun DayPage(viewModel: WorkoutDetailViewModel, date: LocalDate) {
    val day by remember(date) { viewModel.days.observe(date) }.collectAsStateWithLifecycle(initialValue = null)
    var editingComment by rememberSaveable(date) { mutableStateOf(false) }
    var editingTime by rememberSaveable(date) { mutableStateOf(false) }
    var commentFor by rememberSaveable(date) { mutableStateOf<Long?>(null) }
    val shown = day ?: return

    // Workout detail design: 4 dp above the first card, 16 dp at the sides and bottom, 10 dp between cards.
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        workoutTimeLine(shown, onEdit = { editingTime = true })
        item(key = "comment") {
            val comment = shown.comment
            InfoCard(
                icon = R.drawable.ic_chat_bubble,
                text = AnnotatedString(comment ?: stringResource(R.string.workout_detail_add_comment)),
                muted = comment == null,
                description = comment?.let { stringResource(R.string.workout_detail_comment, it) }
                    ?: stringResource(R.string.workout_detail_add_comment),
                onClick = { editingComment = true },
            )
        }
        if (shown.exercises.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.home_nothing_logged),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
        }
        items(shown.exercises, key = { it.exerciseId }) { exercise ->
            ExerciseCard(exercise, shown.setComments, viewModel, onComment = { commentFor = it })
        }
    }

    if (editingTime) WorkoutTimeDialog(date = date, onDismiss = { editingTime = false })
    if (editingComment) {
        WorkoutCommentDialog(
            date = date,
            load = { viewModel.workoutComment(date) },
            onSave = { viewModel.saveWorkoutComment(date, it) },
            onDelete = { viewModel.deleteWorkoutComment(date) },
            onDismiss = { editingComment = false },
        )
    }
    commentFor?.let { setId ->
        val number = shown.exercises.firstNotNullOfOrNull { exercise ->
            exercise.sets.indexOfFirst { it.id == setId }.takeIf { it >= 0 }?.plus(1)
        } ?: 1
        SetCommentDialog(
            setNumber = number,
            existing = shown.setComments[setId],
            onSave = { viewModel.saveSetComment(setId, it) },
            onDelete = { viewModel.deleteSetComment(setId) },
            onDismiss = { commentFor = null },
        )
    }
}

/**
 * The workout time card, shown only when the day has a time: "18:02 – 19:10 · 1 h 8 min", the duration in
 * onSurfaceVariant. It opens the workout time dialog for the page's date (Detail §7.1, §4.6). TalkBack reads it as
 * the design does: "Workout time 18:02 to 19:10, 1 hour 8 minutes. Edit".
 */
private fun LazyListScope.workoutTimeLine(day: WorkoutDay, onEdit: () -> Unit) {
    if (day.time == null) return
    item(key = "time") {
        val range = workoutTimeText(day.time, includeDuration = false) ?: return@item
        val full = workoutTimeText(day.time) ?: range
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val text = buildAnnotatedString {
            append(range)
            if (full.startsWith(range)) withStyle(SpanStyle(color = muted)) { append(full.removePrefix(range)) }
        }
        InfoCard(
            icon = R.drawable.ic_schedule,
            text = if (full.startsWith(range)) text else AnnotatedString(full),
            muted = false,
            description = stringResource(R.string.workout_detail_time, workoutTimeSpoken(day.time) ?: full),
            onClick = onEdit,
        )
    }
}

/**
 * A time or comment card (Workout detail design): one 48 dp target with 14 dp corners, an 18 dp icon, 14 sp text and
 * a decorative pencil. Its label names the action, so TalkBack reads one button ("Workout comment: … Edit").
 */
@Composable
private fun InfoCard(icon: Int, text: AnnotatedString, muted: Boolean, description: String, onClick: () -> Unit) {
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = IronTheme.shapes.notice,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description }
                .heightIn(min = IronTheme.spacing.touchTarget)
                .padding(horizontal = 14.dp),
        ) {
            Icon(painterResource(icon), null, tint = iconTint, modifier = Modifier.size(INFO_ICON))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (muted) iconTint else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp).clearAndSetSemantics {},
            )
            Icon(painterResource(R.drawable.ic_edit), null, tint = iconTint, modifier = Modifier.size(INFO_ICON))
        }
    }
}

@Composable
private fun ExerciseCard(
    exercise: DayExercise,
    setComments: Map<Long, String>,
    viewModel: WorkoutDetailViewModel,
    onComment: (Long) -> Unit,
) {
    // Workout detail design: 8 dp padding, the name 16 sp at 650 in a 40 dp row, then T230's set rows.
    Surface(color = IronTheme.colors.ironCard, shape = IronTheme.shapes.ironCard) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Text(
                exercise.name,
                style = CardTitleStyle.withWeight(FontWeight(EXERCISE_TITLE_WEIGHT)),
                modifier = Modifier
                    .heightIn(min = EXERCISE_TITLE_HEIGHT)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .semantics { heading() },
            )
            exercise.sets.forEachIndexed { index, set ->
                SetRow(
                    number = index + 1,
                    values = setValues(set.values, exercise.type, exercise.weightUnit, viewModel.numbers),
                    isPersonalRecord = set.isPersonalRecord,
                    isPlanned = set.isPending,
                    hasComment = set.id in setComments,
                    // Only sets with a comment show the icon here (Detail §7.1).
                    onCommentClick = if (set.id in setComments) ({ onComment(set.id) }) else null,
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun DetailButtons(mode: WorkoutDetailMode, date: LocalDate, actions: WorkoutDetailActions) {
    // Workout detail design: 12 dp above, 16 dp at the sides, 20 dp below, 8 dp between the buttons.
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp),
    ) {
        // Select mode keeps *Cancel* beside *Select*; Go to mode has only *Go to this day*, full width.
        if (mode == WorkoutDetailMode.SELECT) {
            OutlinedButton(
                onClick = actions.onClose,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                border = outlinedButtonBorder(),
                modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
            ) { Text(stringResource(R.string.action_cancel), style = LargeActionStyle) }
        }
        val (label, action) = if (mode == WorkoutDetailMode.SELECT) {
            R.string.workout_detail_select to actions.onSelect
        } else {
            R.string.workout_detail_go_to to actions.onGoTo
        }
        Button(
            onClick = { action(date) },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.weight(2f).heightIn(min = IronTheme.spacing.primaryButton),
        ) { Text(stringResource(label), style = LargeMainActionStyle) }
    }
}

private val INFO_ICON = 18.dp
private val EXERCISE_TITLE_HEIGHT = 40.dp
private const val EXERCISE_TITLE_WEIGHT = 650
