package app.liftmatrix.android.ui.training

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.perf.BenchmarkTags
import app.liftmatrix.android.perf.Interaction
import app.liftmatrix.android.perf.endsInteractionWhenDrawn
import app.liftmatrix.android.ui.components.WrappingTopAppBar
import app.liftmatrix.android.ui.components.keyboardPadding
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.withWeight

/**
 * The training screen for one exercise on the current date (Detail §4.1): app bar (back, exercise name, exercise notes
 * and the rest timer, whose pill fills as the rest runs; no ⋮ in release 1), Track and History tabs, and the workout
 * bar pinned to the bottom. The navigation bar is hidden here.
 */
@Suppress("LongParameterList", "LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingScreen(
    viewModel: TrainingViewModel,
    onBack: () -> Unit,
    onSwitchExercise: (exerciseId: Long) -> Unit,
    onAddExercise: () -> Unit,
    onGoToDayView: () -> Unit,
    initialTab: TrainingTab = TrainingTab.TRACK,
) {
    val exercise by viewModel.exercise.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val opened by viewModel.opened.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var savedSetId by remember { mutableStateOf<Long?>(null) }
    var saveCount by remember { mutableIntStateOf(0) }
    var offerNext by remember { mutableStateOf<Long?>(null) }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val savedText = stringResource(R.string.track_saved)
    val updatedText = stringResource(R.string.track_updated)
    val refusedText = stringResource(R.string.track_refused)
    val copiedTemplate = stringResource(R.string.history_copied)
    val locale = currentLocale()

    // Keep Screen On applies while logging (Detail §4.2).
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TrainingEvent.Saved -> {
                    savedSetId = event.setId
                    saveCount++
                    Toast.makeText(context, if (event.updated) updatedText else savedText, Toast.LENGTH_SHORT).show()
                }
                TrainingEvent.Refused -> Toast.makeText(context, refusedText, Toast.LENGTH_SHORT).show()
                is TrainingEvent.OfferNext -> offerNext = event.exerciseId
                is TrainingEvent.Copied -> {
                    val date = formatLongDate(event.date, includeYear = false, locale)
                    val text = String.format(locale, copiedTemplate, date)
                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            WrappingTopAppBar(
                title = exercise?.name.orEmpty(),
                titleBelowAtLargeText = true,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back),
                            stringResource(R.string.training_back_to_day),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showNotes = true }) {
                        Icon(painterResource(R.drawable.ic_description), stringResource(R.string.notes_open))
                    }
                    RestTimerAction(viewModel)
                },
            )
        },
        bottomBar = {
            WorkoutBar(
                viewModel = viewModel,
                onSwitchExercise = onSwitchExercise,
                onAddExercise = onAddExercise,
                onGoToDayView = onGoToDayView,
            )
        },
    ) { padding ->
        // The workout bar stays behind the keyboard; the tabs above it end at the keyboard's top (T294).
        Column(
            Modifier
                .keyboardPadding(padding)
                .fillMaxSize()
                .endsInteractionWhenDrawn(Interaction.EXERCISE_OPEN, opened),
        ) {
            TrainingTabs(selected = tab, onSelect = { tab = it })
            Box(Modifier.weight(1f)) {
                val current = exercise ?: return@Box
                when (tab) {
                    TrainingTab.TRACK -> TrackTab(
                        viewModel = viewModel,
                        exercise = current,
                        settings = settings,
                        scrollToSetId = savedSetId,
                        scrollRequest = saveCount,
                    )
                    TrainingTab.HISTORY -> HistoryTab(
                        viewModel = viewModel,
                        exercise = current,
                        onGoToTrack = { tab = TrainingTab.TRACK },
                    )
                }
            }
        }
    }

    offerNext?.let { next ->
        NextExerciseDialog(
            viewModel = viewModel,
            suggested = next,
            onGo = {
                offerNext = null
                onSwitchExercise(it)
            },
            onDismiss = { offerNext = null },
        )
    }
    val current = exercise
    if (showNotes && current != null) {
        ExerciseNotesDialog(exercise = current, viewModel = viewModel, onDismiss = { showNotes = false })
    }
}

@Composable
private fun TrainingTabs(selected: TrainingTab, onSelect: (TrainingTab) -> Unit) {
    val indicator = IronTheme.colors.tabIndicator
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(selected.ordinal, matchContentSize = false),
                width = 48.dp,
                height = 3.dp,
                color = indicator,
            )
        },
        // At least 48 dp, growing with large text so the indicator and divider stay inside the row.
        modifier = Modifier.fillMaxWidth().heightIn(min = IronTheme.spacing.tabRow),
    ) {
        TrainingTab.entries.forEach { entry ->
            Tab(
                selected = entry == selected,
                onClick = { onSelect(entry) },
                text = {
                    Text(
                        stringResource(entry.label),
                        style = MaterialTheme.typography.titleSmall.withWeight(
                            if (entry == selected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    )
                },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (entry == TrainingTab.HISTORY) Modifier.testTag(BenchmarkTags.HISTORY_TAB) else Modifier,
            )
        }
    }
}
