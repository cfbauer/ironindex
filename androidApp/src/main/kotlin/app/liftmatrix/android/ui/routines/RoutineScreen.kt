package app.liftmatrix.android.ui.routines

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.EmptyState
import app.liftmatrix.android.ui.components.EmptyStateButton
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.WrappingTopAppBar
import app.liftmatrix.android.ui.theme.CompactLabelStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.withWeight
import app.liftmatrix.core.data.RoutineDay
import app.liftmatrix.core.data.RoutineEntry
import app.liftmatrix.core.platform.NumberFormatter
import org.koin.compose.koinInject

/**
 * A routine's view mode (Detail §6, design "Routines — states"): its days as cards, each with *Log all*, and their
 * exercises with what applying does ("3 sets", "Copy previous sets" or nothing) and a History menu. The app bar has
 * Notes (when the routine has notes) and Edit. Applying asks which sets first, in the set selection dialog. A routine
 * with no days shows the empty state, whose *Add day* opens edit mode asking for the first day. Leaves when the routine
 * is deleted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineScreen(viewModel: RoutineViewModel, actions: RoutineActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val confirming by viewModel.confirming.collectAsStateWithLifecycle()
    val numbers = koinInject<NumberFormatter>()
    var showNotes by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val current by rememberUpdatedState(actions)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is RoutineEvent.OpenExercise -> current.onOpenExercise(event.exerciseId)
                is RoutineEvent.Refused -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(state.loaded, state.routine) {
        if (state.loaded && state.routine == null) current.onBack()
    }
    val routine = state.routine

    Scaffold(
        topBar = {
            WrappingTopAppBar(
                title = routine?.name.orEmpty(),
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (routine?.notes != null) {
                        IconButton(onClick = { showNotes = true }) {
                            Icon(
                                painterResource(R.drawable.ic_description),
                                stringResource(R.string.routine_notes_action),
                            )
                        }
                    }
                    IconButton(onClick = actions.onEdit) {
                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.routine_edit_action))
                    }
                },
            )
        },
    ) { padding ->
        if (state.loaded && state.days.isEmpty()) {
            // Routines design: the shared empty state, centred, 32 dp from the sides and 60 dp up from the bottom.
            EmptyState(
                title = stringResource(R.string.routine_no_days_title),
                message = stringResource(R.string.routine_no_days_message),
                icon = R.drawable.ic_view_agenda,
                modifier = Modifier.padding(padding).fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 60.dp),
            ) { EmptyStateButton(stringResource(R.string.routine_add_day), actions.onAddDay, icon = R.drawable.ic_add) }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = IronTheme.spacing.screenMargin,
                end = IronTheme.spacing.screenMargin,
                bottom = IronTheme.spacing.screenMargin,
            ),
            verticalArrangement = Arrangement.spacedBy(IronTheme.spacing.cardGap),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            items(state.days, key = { it.id }) { day ->
                DayCard(
                    day = day,
                    labels = state.labels,
                    onLogAll = { viewModel.logAll(day) },
                    onTap = viewModel::tap,
                    onHistory = actions.onHistory,
                )
            }
        }
    }

    confirming?.let { request ->
        ApplyRoutineDialog(
            request = request,
            labels = state.labels,
            formats = state.formats,
            numbers = numbers,
            today = viewModel.today(),
            onLog = viewModel::applyPlan,
            onDismiss = viewModel::dismissPlan,
        )
    }
    if (showNotes && routine?.notes != null) {
        IronAlertDialog(
            onDismissRequest = { showNotes = false },
            title = { Text(stringResource(R.string.routine_notes)) },
            // The person's own words, in onSurface as the comp draws them.
            text = {
                Text(
                    routine.notes.orEmpty(),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                DialogConfirmButton(stringResource(R.string.action_ok), onClick = { showNotes = false })
            },
        )
    }
}

private val LOG_ALL_CORNER = 20.dp

@Composable
private fun DayCard(
    day: RoutineDay,
    labels: Map<Long, ExerciseLabel>,
    onLogAll: () -> Unit,
    onTap: (RoutineEntry) -> Unit,
    onHistory: (Long) -> Unit,
) {
    val logAllOf = stringResource(R.string.routine_log_all_of, day.name)
    Surface(color = IronTheme.colors.ironCard, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            ) {
                DayHeading(day.name, Modifier.weight(1f).padding(vertical = 12.dp))
                // Routines design: a 40 dp pill with 14 dp sides; Material's 4 dp margin makes the target 48 dp.
                FilledTonalButton(
                    onClick = onLogAll,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    shape = RoundedCornerShape(LOG_ALL_CORNER),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.semantics { contentDescription = logAllOf },
                ) {
                    Text(
                        stringResource(R.string.routine_log_all),
                        style = CompactLabelStyle.withWeight(FontWeight.ExtraBold),
                    )
                }
            }
            day.exercises.forEach { entry ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val label = labels[entry.exerciseId]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoutineExerciseText(
                        label = label,
                        type = entry.populateSetsType,
                        setCount = entry.sets.size,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 60.dp)
                            .clickable { onTap(entry) }
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    )
                    OverflowMenu(
                        description = stringResource(R.string.routine_exercise_options, label?.name.orEmpty()),
                        choices = listOf(
                            MenuChoice(stringResource(R.string.picker_history), R.drawable.ic_history) {
                                onHistory(entry.exerciseId)
                            },
                        ),
                    )
                }
            }
        }
    }
}
