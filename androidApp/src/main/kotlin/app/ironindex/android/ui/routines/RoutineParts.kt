package app.ironindex.android.ui.routines

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import app.ironindex.android.ui.components.MoreButton
import app.ironindex.android.ui.components.IronMenuItem
import app.ironindex.android.ui.components.IronDropdownMenu
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ironindex.android.R
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.exercises.nameProblemText
import app.ironindex.android.ui.format.dotText
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.withWeight
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.data.ExerciseInfo
import app.ironindex.core.data.NameProblem
import app.ironindex.core.domain.colour.DisplayColour
import app.ironindex.core.model.PopulateSetsType
import kotlinx.coroutines.launch
import app.ironindex.android.ui.components.dialogContainerColor

/** How a routine exercise is labelled: its shown name and its category's name and stored colour. */
data class ExerciseLabel(val name: String, val categoryName: String, val categoryColour: Int?)

/** Labels for every exercise, from the exercise and category lists. */
fun exerciseLabels(exercises: List<ExerciseInfo>, categories: List<CategoryInfo>): Map<Long, ExerciseLabel> {
    val byId = categories.associateBy { it.id }
    return exercises.associate { exercise ->
        val category = byId[exercise.categoryId]
        exercise.id to ExerciseLabel(exercise.displayName, category?.displayName.orEmpty(), category?.colour)
    }
}

/** A day card's heading: the day's name in capitals, Ultraviolet (design "Routines — states"). */
@Composable
fun DayHeading(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name.uppercase(),
        style = MaterialTheme.typography.labelLarge.withWeight(FontWeight.ExtraBold).copy(letterSpacing = 0.8.sp),
        color = IronTheme.colors.uvText,
        modifier = modifier.semantics { heading() },
    )
}

/**
 * A routine exercise's name over its category dot, category and what applying it does: "N sets" for predefined sets,
 * "Copy previous sets", or nothing for *Don't populate* (Detail §6).
 */
@Composable
fun RoutineExerciseText(label: ExerciseLabel?, type: PopulateSetsType, setCount: Int, modifier: Modifier = Modifier) {
    val how = when (type) {
        PopulateSetsType.PREDEFINED_SETS -> pluralStringResource(R.plurals.sets_count, setCount, setCount)
        PopulateSetsType.COPY_PREVIOUS_WORKOUT -> stringResource(R.string.routine_copy_previous_sets)
        PopulateSetsType.NONE -> null
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Text(label?.name.orEmpty(), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            label?.categoryColour?.let { colour ->
                Box(
                    Modifier
                        .size(8.dp)
                        .background(Color(DisplayColour.forTheme(colour, IronTheme.colors.isDark)), CircleShape),
                )
            }
            Text(
                text = dotText(listOfNotNull(label?.categoryName, how).filter { it.isNotEmpty() }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One choice in an overflow menu. */
data class MenuChoice(val label: String, val icon: Int?, val destructive: Boolean = false, val onClick: () -> Unit)

/** A ⋮ button named [description] that opens [choices]. */
@Composable
fun OverflowMenu(description: String, choices: List<MenuChoice>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        MoreButton(description = description, open = open, onClick = { open = true })
        IronDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                IronMenuItem(
                    text = choice.label,
                    icon = choice.icon,
                    destructive = choice.destructive,
                    onClick = {
                        open = false
                        choice.onClick()
                    },
                )
            }
        }
    }
}

/**
 * A dialog asking for one name: copying a routine, adding or renaming a day. [onSave] runs off the main thread and
 * returns a problem to show under the field, or null when the name was taken.
 */
@Composable
fun NameDialog(
    title: String,
    label: String,
    initial: String,
    onSave: suspend (String) -> NameProblem?,
    onDismiss: () -> Unit,
    emptyMessage: String? = null,
    message: String? = null,
) {
    val name = rememberTextFieldState(initial)
    var problem by rememberSaveable { mutableStateOf<NameProblem?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                state = name,
                label = { Text(label) },
                lineLimits = TextFieldLineLimits.SingleLine,
                isError = problem != null,
                supportingText = problem?.let { shown ->
                    val text = if (shown == NameProblem.EMPTY && emptyMessage != null) {
                        emptyMessage
                    } else {
                        nameProblemText(shown)
                    }
                    { Text(text) }
                },
                colors = IronComponentColors.outlinedTextField(),
                modifier = Modifier.fillMaxWidth(),
            )
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_save),
                onClick = { scope.launch { problem = onSave(name.text.toString()) } },
            )
        },
        dismissButton = { DialogDismissButton(onClick = onDismiss) },
    )
}

/** A full-width row in a day card that runs [onClick], such as *Add exercise*. */
@Composable
fun CardActionRow(text: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null)
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
