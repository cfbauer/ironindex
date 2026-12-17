package app.ironindex.android.ui.calendar

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.ironindex.android.ui.components.outlinedButtonBorder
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
import app.ironindex.android.R
import app.ironindex.android.ui.components.SetRow
import app.ironindex.android.ui.components.WrappingTopAppBar
import app.ironindex.android.ui.format.setValues
import app.ironindex.android.ui.format.skeletonDate
import app.ironindex.android.ui.format.workoutTimeSpoken
import app.ironindex.android.ui.format.workoutTimeText
import app.ironindex.android.ui.home.WorkoutCommentDialog
import app.ironindex.android.ui.home.WorkoutTimeDialog
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.training.SetCommentDialog
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * Workout detail (Detail §7.1, Workout detail design): one page per date, titled `EEEE, MMM d yyyy`, with the
 * workout time and comment at the top and every set grouped under its exercise. Swipe or use the arrows to move
 * between dates. The buttons depend on the mode: OK; OK and Go to; or Cancel and Select.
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
            title = skeletonDate(date, "EEEEMMMdy"),
            navigationIcon = {
                IconButton(onClick = actions.onClose) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                }
            },
            actions = {
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                    enabled = pager.currentPage > 0,
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.workout_detail_previous))
                }
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    enabled = pager.currentPage < pages.lastIndex,
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.workout_detail_next))
                }
            },
        )
        HorizontalPager(state = pager, key = { pages[it].toString() }, modifier = Modifier.weight(1f)) { page ->
            DayPage(viewModel, pages[page])
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailButtons(viewModel.mode, date, actions)
    }
}

@Composable
private fun DayPage(viewModel: WorkoutDetailViewModel, date: LocalDate) {
    val day by remember(date) { viewModel.days.observe(date) }.collectAsStateWithLifecycle(initialValue = null)
    var editingComment by rememberSaveable(date) { mutableStateOf(false) }
    var editingTime by rememberSaveable(date) { mutableStateOf(false) }
    var commentFor by rememberSaveable(date) { mutableStateOf<Long?>(null) }
    val shown = day ?: return

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(IronTheme.spacing.cardGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        workoutTimeLine(shown, onEdit = { editingTime = true })
        item(key = "comment") {
            InfoCard(
                icon = R.drawable.ic_chat_bubble,
                text = shown.comment ?: stringResource(R.string.workout_detail_add_comment),
                muted = shown.comment == null,
                editLabel = stringResource(R.string.workout_detail_edit_comment),
                onEdit = { editingComment = true },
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
 * The workout time card, shown only when the day has a time. It and its pencil open the workout time dialog for the
 * page's date (Detail §7.1, §4.6). TalkBack reads it as the design does: "Workout time, 18:02 to 19:10, 1 hour 8
 * minutes", then the edit action.
 */
private fun LazyListScope.workoutTimeLine(day: WorkoutDay, onEdit: () -> Unit) {
    if (day.time == null) return
    item(key = "time") {
        val text = workoutTimeText(day.time) ?: return@item
        val description = stringResource(R.string.workout_detail_time, workoutTimeSpoken(day.time) ?: text)
        InfoCard(
            icon = R.drawable.ic_schedule,
            text = text,
            muted = false,
            editLabel = stringResource(R.string.workout_detail_edit_time),
            onEdit = onEdit,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        )
    }
}

@Composable
private fun InfoCard(
    icon: Int,
    text: String,
    muted: Boolean,
    modifier: Modifier = Modifier,
    editLabel: String? = null,
    onEdit: (() -> Unit)? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = IronTheme.shapes.largeIncreased,
        modifier = modifier
            .fillMaxWidth()
            .then(if (onEdit != null) Modifier.clickable(onClickLabel = editLabel, onClick = onEdit) else Modifier),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget).padding(start = 16.dp, end = 4.dp),
        ) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            if (onEdit != null) {
                IconButton(onClick = onEdit) { Icon(painterResource(R.drawable.ic_edit), editLabel) }
            } else {
                Spacer(Modifier.size(12.dp))
            }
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
    Surface(color = IronTheme.colors.ironCard, shape = IronTheme.shapes.largeIncreased) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp)) {
            Text(
                exercise.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { heading() },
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
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
    ) {
        val secondary = stringResource(
            if (mode == WorkoutDetailMode.SELECT) R.string.action_cancel else R.string.action_ok,
        )
        OutlinedButton(
            onClick = actions.onClose,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            border = outlinedButtonBorder(),
            modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
        ) { Text(secondary) }
        if (mode != WorkoutDetailMode.OK) {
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
            ) { Text(stringResource(label)) }
        }
    }
}
