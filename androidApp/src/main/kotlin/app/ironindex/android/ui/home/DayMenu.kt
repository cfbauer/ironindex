package app.ironindex.android.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import app.ironindex.android.R
import kotlinx.datetime.LocalDate

/** The ⋮ button, its menu, and the dialogs it opens. */
@Composable
fun DayMenuButton(date: LocalDate, day: HomeDay?, viewModel: HomeViewModel, onAddExercise: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var commentOpen by rememberSaveable { mutableStateOf(false) }
    var shareOpen by rememberSaveable { mutableStateOf(false) }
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
                            DayMenuAction.ROUTINES, DayMenuAction.WORKOUT_TIME, DayMenuAction.COPY -> Unit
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
    if (shareOpen && day != null) {
        ShareWorkoutDialog(day = day, viewModel = viewModel, onDismiss = { shareOpen = false })
    }
}
