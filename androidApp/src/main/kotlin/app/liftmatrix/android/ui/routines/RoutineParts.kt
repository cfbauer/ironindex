package app.liftmatrix.android.ui.routines

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.IronDropdownMenu
import app.liftmatrix.android.ui.components.IronMenuItem
import app.liftmatrix.android.ui.components.MoreButton
import app.liftmatrix.android.ui.components.keepAboveKeyboard
import app.liftmatrix.android.ui.exercises.nameProblemText
import app.liftmatrix.android.ui.format.dotText
import app.liftmatrix.android.ui.theme.CompactLabelStyle
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.ListItemStyle
import app.liftmatrix.android.ui.theme.RoutineDayStyle
import app.liftmatrix.android.ui.theme.withWeight
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.data.NameProblem
import app.liftmatrix.core.domain.colour.DisplayColour
import app.liftmatrix.core.model.PopulateSetsType
import kotlinx.coroutines.launch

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

/** A day card's heading: the day's name in capitals, 13 sp at 800 in ultraviolet (design "Routines — states"). */
@Composable
fun DayHeading(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name.uppercase(),
        style = RoutineDayStyle,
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
        Text(label?.name.orEmpty(), style = ListItemStyle.withWeight(FontWeight.SemiBold))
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
    IronAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (message != null) Text(message)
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

/**
 * A text field under its label (Routines design): the label in labelMedium, onSurfaceVariant; the field at least
 * 52 dp, with 12 dp corners, a 1 dp `outline` border (2 dp `error` with [problem]) and 16 sp text inset 14 dp.
 * TalkBack reads the label as the field's name, and [problem] as its error.
 */
@Composable
fun LabelledField(
    label: String,
    state: TextFieldState,
    lineLimits: TextFieldLineLimits,
    problem: String? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(letterSpacing = 0.sp),
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(Modifier.keepAboveKeyboard(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
        BasicTextField(
            state = state,
            lineLimits = lineLimits,
            textStyle = textStyle.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FIELD_HEIGHT)
                .border(
                    width = if (problem != null) 2.dp else 1.dp,
                    color = if (problem != null) scheme.error else scheme.outline,
                    shape = shape,
                )
                .padding(14.dp)
                .semantics {
                    contentDescription = label
                    if (problem != null) error(problem)
                },
            decorator = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
        )
        if (problem != null) {
            Text(
                problem,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                modifier = Modifier.padding(horizontal = 4.dp).clearAndSetSemantics {},
            )
        }
    }
}

/** A full-width row in a day card that runs [onClick], such as *Add exercise* (14 sp, 700; Routines design). */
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
        Text(text, style = CompactLabelStyle.withWeight(FontWeight.Bold))
    }
}

private val FIELD_HEIGHT = 52.dp
