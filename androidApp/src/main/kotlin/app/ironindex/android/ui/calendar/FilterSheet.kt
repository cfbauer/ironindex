package app.ironindex.android.ui.calendar

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.ironindex.android.ui.components.IronMenuItem
import app.ironindex.android.ui.components.IronExposedDropdownMenu
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.exercises.CategoryDot
import app.ironindex.android.ui.format.listText
import app.ironindex.android.ui.format.resolve
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.domain.exercises.ExerciseSearch
import app.ironindex.core.domain.history.CalendarFilter
import app.ironindex.core.domain.history.Comparison
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.WeightUnit
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.UnitSystem

/**
 * The calendar's filter sheet (Detail §7, Calendar design): categories with match any / all, then one exercise with
 * optional criteria on the same set. *Show N workouts* applies it and shows the live count; *Reset* (while a filter is
 * on) removes it. Closing the sheet another way keeps the filter as it was.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
@Suppress("LongMethod")
fun FilterSheet(
    viewModel: CalendarViewModel,
    initial: CalendarFilter,
    onApply: (CalendarFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ref by viewModel.days.reference.collectAsStateWithLifecycle()
    val numbers = viewModel.numbers
    var categoryIds by remember { mutableStateOf(initial.categoryIds) }
    var matchAll by remember { mutableStateOf(initial.matchAllCategories) }
    var exerciseId by remember { mutableStateOf(initial.exercise?.exerciseId) }
    val exercise = exerciseId?.let { ref.exercises[it] }
    val units = ShownUnits(
        weight = exercise?.weightUnit?.resolve(ref.unitSystem) ?: WeightUnit.KG,
        distance = if (ref.unitSystem == UnitSystem.IMPERIAL) DistanceUnit.MILES else DistanceUnit.KILOMETRES,
    )
    val drafts = remember {
        mutableStateMapOf<Field, Draft>().apply { putAll(drafts(initial.exercise, units, numbers)) }
    }

    val criteria = exercise?.let { chosen ->
        toCriteria(chosen.id, Field.entries.filter { it.shownFor(chosen.type) }, drafts, units, numbers)
    }
    val valid = exercise == null || criteria != null
    val draft = CalendarFilter(categoryIds, matchAll, criteria)
    val count by remember(draft) { viewModel.workoutCount(draft) }.collectAsStateWithLifecycle(initialValue = null)

    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    // On a short screen the sheet expands to the top. Stop a touch target below the status bar, so the drag handle
    // isn't under it and the scrim left above the sheet (tap to close) is a whole touch target (SC-010).
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = IronTheme.spacing.touchTarget),
    ) {
        // The criteria scroll; *Show N workouts* stays pinned below them, always in reach.
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.filter_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (initial.isActive) {
                    TextButton(onClick = onReset, colors = IronComponentColors.textButton()) {
                        Text(stringResource(R.string.filter_reset))
                    }
                }
            }
            SectionLabel(stringResource(R.string.filter_categories))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ref.categories.forEach { category ->
                    val selected = category.id in categoryIds
                    FilterChip(
                        selected = selected,
                        onClick = {
                            categoryIds = if (selected) categoryIds - category.id else categoryIds + category.id
                        },
                        label = { Text(category.displayName) },
                        leadingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (selected) {
                                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp))
                                    Text(" ")
                                }
                                CategoryDot(category.colour, size = 10)
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
                    )
                }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val modes = listOf(false to R.string.filter_match_any, true to R.string.filter_match_all)
                modes.forEachIndexed { index, (all, label) ->
                    SegmentedButton(
                        selected = matchAll == all,
                        onClick = { matchAll = all },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                        icon = {},
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) { Text(stringResource(label)) }
                }
            }
            SectionLabel(stringResource(R.string.filter_exercise))
            ExerciseField(
                viewModel = viewModel,
                selectedName = exercise?.displayName,
                onPick = { picked ->
                    exerciseId = picked
                    drafts.clear()
                },
            )
            exercise?.let { chosen ->
                Field.entries.filter { it.shownFor(chosen.type) }.forEach { field ->
                    val draftValue = drafts[field] ?: Draft()
                    CriterionRow(field, draftValue, unitLabel(field, units), numbers) { drafts[field] = it }
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Button(
                onClick = { onApply(draft) },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = IronTheme.spacing.primaryButton),
            ) {
                val shown = count
                Text(
                    if (shown == null) {
                        stringResource(R.string.filter_title)
                    } else {
                        pluralStringResource(R.plurals.filter_show, shown, shown)
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
    )
}

/** The chosen exercise, or *Any exercise*; tapping opens [ExercisePickerDialog]. */
@Composable
private fun ExerciseField(viewModel: CalendarViewModel, selectedName: String?, onPick: (Long?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.filter_exercise)
    val shown = selectedName ?: stringResource(R.string.filter_any_exercise)
    val spoken = listText(listOf(label, shown))
    Box {
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(painterResource(R.drawable.ic_arrow_drop_down), null) },
            colors = IronComponentColors.outlinedTextField(),
            modifier = Modifier.fillMaxWidth(),
        )
        // The whole field opens the picker; it is one button to TalkBack.
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button) { picking = true }
                .semantics { contentDescription = spoken },
        )
    }
    if (picking) {
        ExercisePickerDialog(
            viewModel = viewModel,
            onPick = {
                onPick(it)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** Plain rows that only select (Detail §5): search by any words of the name, or *Any exercise*. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExercisePickerDialog(viewModel: CalendarViewModel, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val ref by viewModel.days.reference.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, exercises) { ExerciseSearch.search(query, exercises) { it.displayName } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.filter_exercise)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_close))
                        }
                    },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.picker_search_hint)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                    colors = IronComponentColors.outlinedTextField(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(focus),
                )
                LazyColumn(Modifier.fillMaxSize().imePadding()) {
                    item(key = "any") {
                        PickerRow(stringResource(R.string.filter_any_exercise), colour = null) { onPick(null) }
                    }
                    items(matches, key = { it.item.id }) { match ->
                        val colour = ref.categoriesById[match.item.categoryId]?.colour
                        PickerRow(match.item.displayName, colour) { onPick(match.item.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(name: String, colour: Int?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowOneLine)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        if (colour != null) {
            CategoryDot(colour, size = 10)
            Spacer(Modifier.size(12.dp))
        }
        Text(name, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "Weight · at least · 150 kg": the value field shows a dash while the comparison is *any*. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CriterionRow(
    field: Field,
    draft: Draft,
    unit: String?,
    numbers: NumberFormatter,
    onChange: (Draft) -> Unit,
) {
    val label = stringResource(field.label)
    var expanded by remember { mutableStateOf(false) }
    val comparisonDescription = stringResource(R.string.filter_comparison_description, label)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(72.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(1f),
        ) {
            OutlinedTextField(
                value = stringResource(COMPARISONS.first { it.first == draft.comparison }.second),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = IronComponentColors.outlinedTextField(),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .semantics { contentDescription = comparisonDescription },
            )
            IronExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                COMPARISONS.forEach { (comparison, text) ->
                    IronMenuItem(
                        text = stringResource(text),
                        onClick = {
                            onChange(draft.copy(comparison = comparison))
                            expanded = false
                        },
                    )
                }
            }
        }
        if (draft.comparison == Comparison.ANY) {
            Text(
                "—",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(112.dp).padding(start = 48.dp),
            )
        } else {
            OutlinedTextField(
                value = draft.text,
                onValueChange = { onChange(draft.copy(text = it)) },
                singleLine = true,
                suffix = unit?.let { { Text(it) } },
                placeholder = if (field == Field.TIME) ({ Text(stringResource(R.string.filter_time_hint)) }) else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (field == Field.TIME) KeyboardType.Text else KeyboardType.Decimal,
                ),
                isError = draft.text.isNotBlank() && parseValue(field, draft.text, numbers) == null,
                label = { Text(stringResource(R.string.filter_value_description, label)) },
                colors = IronComponentColors.outlinedTextField(),
                modifier = Modifier.width(112.dp),
            )
        }
    }
}

