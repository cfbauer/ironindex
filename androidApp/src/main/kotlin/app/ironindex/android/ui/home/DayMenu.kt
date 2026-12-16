package app.ironindex.android.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.calendar.CalendarMode
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.theme.IronTheme
import kotlinx.datetime.LocalDate
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * The ⋮ button, its menu, and the dialogs it opens. *Copy* offers the calendar's copy and move modes for [date]
 * ([onCalendarMode]); *Routines* opens the routine list, which applies to [date] ([onRoutines]); *Workout time* opens
 * the date's workout time and timer.
 */
@Composable
fun DayMenuButton(
    date: LocalDate,
    day: HomeDay?,
    viewModel: HomeViewModel,
    onAddExercise: () -> Unit,
    onCalendarMode: (CalendarMode) -> Unit,
    onRoutines: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var commentOpen by rememberSaveable { mutableStateOf(false) }
    var shareOpen by rememberSaveable { mutableStateOf(false) }
    var copyOpen by rememberSaveable { mutableStateOf(false) }
    var timeOpen by rememberSaveable { mutableStateOf(false) }
    val hasCountedSets = day?.cards?.any { card -> card.sets.any { it.set.isCounted } } == true

    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.home_day_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DayMenuAction.entries.filter { it.available }.forEach { action ->
                DropdownMenuItem(
                    text = { Text(stringResource(action.label)) },
                    leadingIcon = { Icon(painterResource(action.icon), contentDescription = null) },
                    enabled = action != DayMenuAction.SHARE || hasCountedSets,
                    onClick = {
                        open = false
                        when (action) {
                            DayMenuAction.ADD -> onAddExercise()
                            DayMenuAction.WORKOUT_COMMENT -> commentOpen = true
                            DayMenuAction.SHARE -> shareOpen = true
                            DayMenuAction.COPY -> copyOpen = true
                            DayMenuAction.ROUTINES -> onRoutines()
                            DayMenuAction.WORKOUT_TIME -> timeOpen = true
                        }
                    },
                )
            }
        }
    }

    if (commentOpen) {
        WorkoutCommentDialog(
            date = date,
            load = { viewModel.workoutComment(date) },
            onSave = { viewModel.saveWorkoutComment(date, it) },
            onDelete = { viewModel.deleteWorkoutComment(date) },
            onDismiss = { commentOpen = false },
        )
    }
    if (timeOpen) WorkoutTimeDialog(date = date, onDismiss = { timeOpen = false })
    if (shareOpen && day != null) {
        ShareWorkoutDialog(day = day, viewModel = viewModel, onDismiss = { shareOpen = false })
    }
    if (copyOpen) {
        CopyMenuDialog(
            hasSets = day?.isEmpty == false,
            onChoose = { mode ->
                copyOpen = false
                onCalendarMode(mode)
            },
            onDismiss = { copyOpen = false },
        )
    }
}

/**
 * *Copy* (Detail §7): Copy This Workout and Move This Workout (only when the day has sets) and Copy Previous Workout,
 * each opening the calendar in its mode.
 */
@Composable
private fun CopyMenuDialog(hasSets: Boolean, onChoose: (CalendarMode) -> Unit, onDismiss: () -> Unit) {
    val choices = buildList {
        if (hasSets) {
            add(Triple(R.string.copy_menu_copy_this, R.drawable.ic_content_copy, CalendarMode.COPY_TO))
            add(Triple(R.string.copy_menu_move_this, R.drawable.ic_calendar_month, CalendarMode.MOVE_TO))
        }
        add(Triple(R.string.copy_menu_copy_previous, R.drawable.ic_history, CalendarMode.COPY_FROM))
    }
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.day_menu_copy)) },
        text = {
            Column {
                choices.forEach { (label, icon, mode) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IronTheme.spacing.touchTarget)
                            .clickable(role = Role.Button) { onChoose(mode) },
                    ) {
                        Icon(
                            painterResource(icon),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.size(16.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { DialogDismissButton(onClick = onDismiss) },
    )
}
