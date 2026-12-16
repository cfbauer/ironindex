package app.ironindex.android.ui.training

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.format.dotText
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.model.LoggedSet
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * "2 of 4 complete · 1 planned" under the Track form (Detail §4.2, FR-015): completed counts appear with Mark Sets
 * Complete on, planned counts whenever the exercise has pending sets. Counts exclude all-zero placeholders.
 */
@Composable
fun CompletionCounts(sets: List<LoggedSet>, markSetsComplete: Boolean) {
    val real = sets.filterNot { it.isPlaceholder && !it.isPending }
    val planned = real.count { it.isPending }
    val parts = buildList {
        if (markSetsComplete && real.isNotEmpty()) {
            val complete = real.count { it.isComplete }
            add(pluralStringResource(R.plurals.track_counts_complete, real.size, complete, real.size))
        }
        if (planned > 0) add(pluralStringResource(R.plurals.track_counts_planned, planned, planned))
    }
    if (parts.isEmpty()) return
    Text(
        text = dotText(parts),
        style = MaterialTheme.typography.labelMedium,
        color = IronTheme.colors.plannedLabel,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/**
 * The Next Exercise prompt (Detail §4.2, FR-015): the day's exercises, preselected to [suggested], the next one after
 * the current (wrapping) that still has incomplete or pending sets. *Go* opens the chosen exercise.
 */
@Composable
fun NextExerciseDialog(viewModel: TrainingViewModel, suggested: Long, onGo: (Long) -> Unit, onDismiss: () -> Unit) {
    val daySets by viewModel.allDaySets.collectAsStateWithLifecycle()
    val order = daySets.sortedBy { it.id }.map { it.exerciseId }.distinct()
    var chosen by rememberSaveable(suggested) { mutableLongStateOf(suggested) }
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.next_exercise_title)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.next_exercise_message), style = MaterialTheme.typography.bodyMedium)
                order.forEach { id ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IronTheme.spacing.touchTarget)
                            .selectable(selected = id == chosen, role = Role.RadioButton, onClick = { chosen = id }),
                    ) {
                        RadioButton(selected = id == chosen, onClick = null, colors = IronComponentColors.radioButton())
                        Text(viewModel.exerciseName(id), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            DialogConfirmButton(stringResource(R.string.next_exercise_go), onClick = { onGo(chosen) })
        },
        dismissButton = {
            DialogDismissButton(onClick = onDismiss)
        },
    )
}
