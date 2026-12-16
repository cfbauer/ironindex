package app.ironindex.android.ui.home

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ReleaseFeatures
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.SelectableExercise
import app.ironindex.android.ui.components.SelectableSet
import app.ironindex.android.ui.components.SetSelection
import app.ironindex.android.ui.components.SetSelectionDialog
import app.ironindex.android.ui.format.setValues
import app.ironindex.android.ui.format.weightUnit
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.export.ShareExercise
import app.ironindex.core.export.ShareOptions
import app.ironindex.core.export.ShareSet
import app.ironindex.core.export.ShareTextFormatter
import app.ironindex.core.export.ShareTextLabels
import app.ironindex.core.export.ShareWorkout
import app.ironindex.core.export.WorkoutTimeRange
import app.ironindex.core.platform.NumberFormatter
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalDateTime
import org.koin.compose.koinInject
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * Share Workout (Detail §4.7, FR-016): pick sets (all ticked), optionally set Options, then hand plain text
 * (contracts/share-text.md) to the system share sheet. Only counted sets are offered, because only those are shared.
 * Options start off each time the dialog opens.
 */
@Composable
fun ShareWorkoutDialog(day: HomeDay, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val numbers = koinInject<NumberFormatter>()
    val scope = rememberCoroutineScope()
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val exercises = day.cards.map { card ->
        SelectableExercise(
            id = card.exerciseId,
            name = card.name,
            sets = card.sets.filter { it.set.isCounted }.mapIndexed { index, homeSet ->
                val values = setValues(homeSet.set.values, card.type, card.weightUnit, numbers)
                SelectableSet(homeSet.set.id, numberedSet(index, values))
            },
        )
    }.filter { it.sets.isNotEmpty() }
    var selection by remember(day.date) { mutableStateOf(SetSelection.allSelected(exercises)) }
    var options by remember(day.date) { mutableStateOf(ShareOptions()) }
    var optionsOpen by rememberSaveable { mutableStateOf(false) }

    SetSelectionDialog(
        title = stringResource(R.string.share_title),
        selection = selection,
        onSelectionChange = { selection = it },
        middleLabel = stringResource(R.string.share_options),
        onMiddle = { optionsOpen = true },
        actionLabel = stringResource(R.string.share_action),
        onAction = { ids ->
            scope.launch {
                val times = viewModel.workoutTimes(day.date)
                val comment = viewModel.workoutComment(day.date)
                val unit = viewModel.unitSystem.value.weightUnit()
                val workout = ShareWorkout(
                    date = day.date,
                    workoutUnit = unit,
                    workoutComment = comment,
                    workoutTime = times?.let { WorkoutTimeRange(it.start, it.end) },
                    exercises = day.cards.map { card ->
                        ShareExercise(
                            name = card.name,
                            type = card.type,
                            weightUnit = card.weightUnit,
                            sets = card.sets.filter { it.set.id in ids }.map { ShareSet(it.set, it.comment) },
                        )
                    },
                )
                val text = ShareTextFormatter(AndroidShareTextLabels(context), numbers).format(workout, options)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(send, chooserTitle))
                onDismiss()
            }
        },
        onDismiss = onDismiss,
    )

    if (optionsOpen) {
        ShareOptionsDialog(options = options, onChange = { options = it }, onDone = { optionsOpen = false })
    }
}

@Composable
private fun ShareOptionsDialog(options: ShareOptions, onChange: (ShareOptions) -> Unit, onDone: () -> Unit) {
    fun row(label: Int, checked: Boolean, update: ShareOptions.(Boolean) -> ShareOptions) =
        ShareOptionRow(label, checked) { options.update(it) }
    val rows = listOfNotNull(
        row(R.string.share_option_personal_records, options.personalRecords) { copy(personalRecords = it) },
        row(R.string.share_option_workout_comments, options.workoutComments) { copy(workoutComments = it) },
        row(R.string.share_option_workout_time, options.workoutTime) { copy(workoutTime = it) },
        // Body weight comes from the body tracker, which ships in a later update.
        row(R.string.share_option_body_weight, options.bodyWeight) { copy(bodyWeight = it) }
            .takeIf { ReleaseFeatures.BODY },
        row(R.string.share_option_total_workout_volume, options.totalWorkoutVolume) { copy(totalWorkoutVolume = it) },
        row(R.string.share_option_total_workout_sets, options.totalWorkoutSets) { copy(totalWorkoutSets = it) },
        row(R.string.share_option_total_workout_reps, options.totalWorkoutReps) { copy(totalWorkoutReps = it) },
        row(R.string.share_option_total_exercise_volume, options.totalExerciseVolume) {
            copy(totalExerciseVolume = it)
        },
        row(R.string.share_option_total_exercise_sets, options.totalExerciseSets) { copy(totalExerciseSets = it) },
        row(R.string.share_option_total_exercise_reps, options.totalExerciseReps) { copy(totalExerciseReps = it) },
    )
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.share_options_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { row ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IronTheme.spacing.touchTarget)
                            .toggleable(
                                value = row.checked,
                                role = Role.Checkbox,
                                onValueChange = { onChange(row.update(it)) },
                            ),
                    ) {
                        Checkbox(checked = row.checked, onCheckedChange = null, colors = IronComponentColors.checkbox())
                        Text(stringResource(row.label), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { DialogConfirmButton(stringResource(R.string.action_done), onDone) },
    )
}

private class ShareOptionRow(val label: Int, val checked: Boolean, val update: (Boolean) -> ShareOptions)

/** Share text words and formats from string resources and the device locale (FR-005). */
class AndroidShareTextLabels(private val context: Context) : ShareTextLabels {
    private val locale: Locale get() = context.resources.configuration.locales[0] ?: Locale.getDefault()

    override fun title(date: LocalDate): String {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMdy")
        val text = DateTimeFormatter.ofPattern(pattern, locale).format(date.toJavaLocalDate())
        return context.getString(R.string.share_text_title, text)
    }

    override fun time(dateTime: LocalDateTime, includeDate: Boolean): String {
        val clock = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
        val time = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, clock), locale)
            .format(dateTime.toJavaLocalDateTime())
        if (!includeDate) return time
        val day = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
            .format(dateTime.toJavaLocalDateTime())
        return context.getString(R.string.time_on_date, time, day)
    }

    override fun reps(count: Int): String = context.resources.getQuantityString(R.plurals.reps, count, count)

    override fun bodyWeight(value: String): String = context.getString(R.string.share_text_body_weight, value)

    override fun volume(value: String): String = context.getString(R.string.share_text_volume, value)

    override fun sets(count: Int): String = context.getString(R.string.share_text_sets, count)

    override fun totalReps(count: Int): String = context.getString(R.string.share_text_reps, count)

    override val personalRecord: String get() = context.getString(R.string.share_text_pr)
}
