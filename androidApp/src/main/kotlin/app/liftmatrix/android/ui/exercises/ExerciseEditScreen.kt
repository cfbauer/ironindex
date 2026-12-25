package app.liftmatrix.android.ui.exercises

import androidx.compose.runtime.setValue
import app.liftmatrix.android.ui.components.IronMenuItem
import app.liftmatrix.android.ui.components.IronExposedDropdownMenu
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.categories.CategoryEditDialog
import app.liftmatrix.android.ui.components.DiscardChangesDialog
import app.liftmatrix.android.ui.components.keepAboveKeyboard
import app.liftmatrix.android.ui.components.keyboardPadding
import app.liftmatrix.android.ui.format.weightUnit
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.NameProblem
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnitChoice
import kotlinx.coroutines.launch

/**
 * New Exercise / Update Exercise (Detail §5): name, category (with Add category), type, weight unit (types with
 * weight only) and notes; Save, plus Save and New when adding. Leaving with unsaved changes asks to keep editing or
 * discard.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseEditScreen(viewModel: ExerciseEditViewModel, onDone: () -> Unit) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val leave = { if (viewModel.hasChanges) askDiscard = true else onDone() }
    val context = LocalContext.current
    val savedText = stringResource(R.string.exercise_saved)
    val scroll = rememberScrollState()

    // Errors show under the name and category fields, so bring them into view on a short screen.
    LaunchedEffect(viewModel.nameProblem, viewModel.categoryMissing) {
        if (viewModel.nameProblem != null || viewModel.categoryMissing) scroll.animateScrollTo(0)
    }

    BackHandler(enabled = viewModel.loaded, onBack = leave)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is EditEvent.Saved -> if (event.another) {
                    Toast.makeText(context, savedText, Toast.LENGTH_SHORT).show()
                } else {
                    onDone()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (viewModel.isNew) R.string.exercise_new else R.string.exercise_update))
                },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .keyboardPadding(padding)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = IronTheme.spacing.screenMargin, vertical = 8.dp),
        ) {
            OutlinedTextField(
                state = viewModel.name,
                label = { Text(stringResource(R.string.exercise_name)) },
                lineLimits = TextFieldLineLimits.SingleLine,
                isError = viewModel.nameProblem != null,
                supportingText = viewModel.nameProblem?.let { { Text(nameProblemText(it)) } },
                colors = IronComponentColors.outlinedTextField(),
                modifier = Modifier.fillMaxWidth(),
            )
            CategoryField(viewModel, categories)
            TypeField(type = viewModel.type, onPick = { viewModel.type = it })
            if (viewModel.type.hasWeight) UnitField(viewModel)
            OutlinedTextField(
                state = viewModel.notes,
                label = { Text(stringResource(R.string.exercise_notes)) },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3),
                colors = IronComponentColors.outlinedTextField(),
                modifier = Modifier.fillMaxWidth().keepAboveKeyboard(),
            )
            Actions(viewModel)
        }
    }

    if (askDiscard) {
        DiscardChangesDialog(onKeepEditing = { askDiscard = false }, onDiscard = onDone)
    }
    when (val prompt = viewModel.prompt) {
        is EditPrompt.Type -> TypeChangeDialog(prompt, viewModel::confirmType, viewModel::dismissPrompt)
        is EditPrompt.Unit -> UnitChangeDialog(prompt.preview, viewModel::confirmUnit, viewModel::dismissPrompt)
        null -> Unit
    }
}

@Composable
fun nameProblemText(problem: NameProblem): String = stringResource(
    when (problem) {
        NameProblem.EMPTY -> R.string.name_problem_empty
        NameProblem.DUPLICATE -> R.string.name_problem_duplicate
    },
)

@Composable
fun exerciseTypeLabel(type: ExerciseType): String = stringResource(
    when (type) {
        ExerciseType.WEIGHT_AND_REPS -> R.string.type_weight_and_reps
        ExerciseType.DISTANCE_AND_TIME -> R.string.type_distance_and_time
        ExerciseType.WEIGHT_AND_DISTANCE -> R.string.type_weight_and_distance
        ExerciseType.WEIGHT_AND_TIME -> R.string.type_weight_and_time
        ExerciseType.REPS_AND_DISTANCE -> R.string.type_reps_and_distance
        ExerciseType.REPS_AND_TIME -> R.string.type_reps_and_time
        ExerciseType.WEIGHT -> R.string.type_weight
        ExerciseType.REPS -> R.string.type_reps
        ExerciseType.DISTANCE -> R.string.type_distance
        ExerciseType.TIME -> R.string.type_time
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryField(viewModel: ExerciseEditViewModel, categories: List<CategoryInfo>) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var defaultColour by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val chosen = categories.firstOrNull { it.id == viewModel.categoryId }
    Column {
        Dropdown(
            label = stringResource(R.string.exercise_category),
            value = chosen?.displayName.orEmpty(),
            options = categories.map { it.id to it.displayName },
            isError = viewModel.categoryMissing,
            error = stringResource(R.string.exercise_category_required),
            onPick = { viewModel.categoryId = it },
        )
        TextButton(
            onClick = {
                scope.launch {
                    defaultColour = viewModel.defaultCategoryColour()
                    adding = true
                }
            },
            colors = IronComponentColors.textButton(),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(stringResource(R.string.exercise_add_category), modifier = Modifier.padding(start = 8.dp))
        }
    }
    val colour = defaultColour
    if (adding && colour != null) {
        CategoryEditDialog(
            existing = null,
            others = categories,
            defaultColour = colour,
            onSave = viewModel::createCategory,
            onSaved = { id ->
                viewModel.categoryId = id
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun TypeField(type: ExerciseType, onPick: (ExerciseType) -> Unit) {
    val labels = ExerciseType.entries.associateWith { exerciseTypeLabel(it) }
    Dropdown(
        label = stringResource(R.string.exercise_type),
        value = labels.getValue(type),
        options = ExerciseType.entries.map { it to labels.getValue(it) },
        onPick = onPick,
    )
}

/** Default, Metric (kg), Imperial (lbs); Default names the app-wide unit it follows (Detail §3.2). */
@Composable
private fun UnitField(viewModel: ExerciseEditViewModel) {
    val system by viewModel.unitSystem.collectAsStateWithLifecycle()
    val options = listOf(
        WeightUnitChoice.DEFAULT to stringResource(R.string.exercise_unit_default, system.weightUnit().symbol),
        WeightUnitChoice.METRIC to stringResource(R.string.settings_unit_metric),
        WeightUnitChoice.IMPERIAL to stringResource(R.string.settings_unit_imperial),
    )
    Column(Modifier.selectableGroup()) {
        Text(stringResource(R.string.exercise_weight_unit), style = MaterialTheme.typography.labelLarge)
        options.forEach { (choice, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IronTheme.spacing.touchTarget)
                    .selectable(
                        selected = viewModel.weightUnit == choice,
                        role = Role.RadioButton,
                        onClick = { viewModel.weightUnit = choice },
                    ),
            ) {
                RadioButton(
                    selected = viewModel.weightUnit == choice,
                    onClick = null,
                    colors = IronComponentColors.radioButton(),
                )
                Text(label, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@Suppress("LongParameterList")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Dropdown(
    label: String,
    value: String,
    options: List<Pair<T, String>>,
    onPick: (T) -> Unit,
    isError: Boolean = false,
    error: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            isError = isError,
            supportingText = if (isError && error != null) ({ Text(error) }) else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = IronComponentColors.outlinedTextField(),
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        IronExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (option, text) ->
                IronMenuItem(
                    text = text,
                    onClick = {
                        onPick(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun Actions(viewModel: ExerciseEditViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)) {
        Button(
            onClick = { viewModel.save() },
            enabled = viewModel.loaded,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
        ) { Text(stringResource(R.string.action_save)) }
        if (viewModel.isNew) {
            OutlinedButton(
                onClick = { viewModel.save(another = true) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                border = outlinedButtonBorder(),
                modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
            ) { Text(stringResource(R.string.exercise_save_and_new)) }
        }
    }
}
