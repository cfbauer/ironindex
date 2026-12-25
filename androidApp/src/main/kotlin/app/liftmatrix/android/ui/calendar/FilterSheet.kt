package app.liftmatrix.android.ui.calendar

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.liftmatrix.android.ui.components.IronMenuItem
import app.liftmatrix.android.ui.components.IronExposedDropdownMenu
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.exercises.CategoryDot
import app.liftmatrix.android.ui.format.listText
import app.liftmatrix.android.ui.format.resolve
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.core.domain.exercises.ExerciseSearch
import app.liftmatrix.core.domain.history.CalendarFilter
import app.liftmatrix.core.domain.history.Comparison
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.prefs.UnitSystem
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.font.FontWeight
import app.liftmatrix.android.ui.theme.withWeight
import app.liftmatrix.android.ui.theme.ChipLabelStyle
import app.liftmatrix.android.ui.theme.CompactLabelStyle
import app.liftmatrix.android.ui.theme.FieldValueStyle
import app.liftmatrix.android.ui.theme.LargeMainActionStyle
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.indication
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ripple
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import app.liftmatrix.android.ui.theme.LargeActionStyle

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
        // Calendar design: 16 dp at the sides, 10 dp between sections, *Show N workouts* 16 dp below the last one.
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                stringResource(R.string.filter_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            SectionHeading(stringResource(R.string.filter_categories))
            // 32 dp chips in 48 dp targets, so the rows wrap 48 dp apart with no gap between them (T260).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ref.categories.forEach { category ->
                    val selected = category.id in categoryIds
                    CategoryChip(category.displayName, category.colour, selected) {
                        categoryIds = if (selected) categoryIds - category.id else categoryIds + category.id
                    }
                }
            }
            MatchToggle(matchAll) { matchAll = it }
            FieldLabel(stringResource(R.string.filter_exercise), top = 4.dp)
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
        // Calendar design: *Reset* (an outlined pill, only while a filter is applied) at the left, then *Show N
        // workouts* taking the rest of the width, 8 dp apart, both 56 dp.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp),
        ) {
            if (initial.isActive) {
                OutlinedButton(
                    onClick = onReset,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    border = outlinedButtonBorder(),
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    modifier = Modifier.heightIn(min = IronTheme.spacing.primaryButton),
                ) {
                    Text(stringResource(R.string.filter_reset), style = LargeActionStyle)
                }
            }
            Button(
                onClick = { onApply(draft) },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.weight(1f).heightIn(min = IronTheme.spacing.primaryButton),
            ) {
                val shown = count
                Text(
                    if (shown == null) {
                        stringResource(R.string.filter_title)
                    } else {
                        pluralStringResource(R.plurals.filter_show, shown, shown)
                    },
                    style = LargeMainActionStyle,
                )
            }
        }
    }
}

/** CATEGORIES, a section heading over the chips: labelMedium in uv.text (tokens.md Conventions). */
@Composable
private fun SectionHeading(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = IronTheme.colors.uvText,
        modifier = Modifier.semantics { heading() },
    )
}

/**
 * EXERCISE, the field label over the one control under it: labelMedium in onSurfaceVariant (tokens.md Conventions),
 * [top] dp further from what is above.
 */
@Composable
private fun FieldLabel(text: String, top: Dp = 0.dp) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = top).semantics { heading() },
    )
}

/**
 * A category to filter by (Calendar design): a 32 dp chip with 8 dp corners, centred in a 48 dp target that is the
 * toggle, so TalkBack and the touch-target checks see 48 dp. Selected, it is secondaryContainer with a tick before
 * its dot; otherwise outlined. TalkBack reads it as a checkbox.
 */
@Composable
private fun CategoryChip(name: String, colour: Int, selected: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = IronTheme.spacing.touchTarget)
            .toggleable(
                value = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (selected) scheme.onSecondaryContainer else scheme.onSurface,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .heightIn(min = CHIP_HEIGHT)
                    .clip(shape)
                    .background(if (selected) scheme.secondaryContainer else Color.Transparent)
                    .border(1.dp, if (selected) scheme.secondaryContainer else scheme.outline, shape)
                    .indication(interaction, ripple())
                    .padding(horizontal = 10.dp),
            ) {
                if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp))
                CategoryDot(colour, size = 8)
                Text(name, style = ChipLabelStyle)
            }
        }
    }
}

/**
 * *Match any* or *Match all*: Material 3 Expressive's connected button group (Calendar design, tokens.md Button group).
 * Two 48 dp buttons 2 dp apart; the chosen one is secondaryContainer, fully rounded, with a ✓ before its label, so the
 * choice never shows by fill alone; the other is outlined. TalkBack reads them as radio buttons.
 */
@Composable
private fun MatchToggle(matchAll: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = ToggleButtonDefaults.colors(
        containerColor = Color.Transparent,
        contentColor = scheme.onSurface,
        checkedContainerColor = scheme.secondaryContainer,
        checkedContentColor = scheme.onSecondaryContainer,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) {
        MATCH_OPTIONS.forEachIndexed { index, (all, label) ->
            val chosen = matchAll == all
            ToggleButton(
                checked = chosen,
                onCheckedChange = { onChange(all) },
                shapes = if (index == 0) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                colors = colors,
                border = if (chosen) null else outlinedButtonBorder(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = IronTheme.spacing.touchTarget)
                    .semantics { role = Role.RadioButton },
            ) {
                if (chosen) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    stringResource(label),
                    style = if (chosen) CompactLabelStyle.withWeight(FontWeight.Bold) else CompactLabelStyle,
                )
            }
        }
    }
}

private val MATCH_OPTIONS = listOf(false to R.string.filter_match_any, true to R.string.filter_match_all)

/** The chosen exercise, or *Any exercise*; tapping opens [ExercisePickerDialog]. */
@Composable
private fun ExerciseField(viewModel: CalendarViewModel, selectedName: String?, onPick: (Long?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.filter_exercise)
    val shown = selectedName ?: stringResource(R.string.filter_any_exercise)
    val spoken = listText(listOf(label, shown))
    // A 48 dp outlined box; the EXERCISE label above names it (Calendar design). One button to TalkBack.
    val shape = MaterialTheme.shapes.medium
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(role = Role.Button) { picking = true }
            .clearAndSetSemantics { contentDescription = spoken; role = Role.Button }
            .padding(start = 14.dp, end = 10.dp),
    ) {
        Text(shown, style = FieldValueStyle, modifier = Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_arrow_drop_down), null, Modifier.size(22.dp))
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

/**
 * "Weight · at least · 150 kg" (Calendar design): a 72 dp name, the comparison menu, then a 90 dp value box. The box
 * shows a dash while the comparison is *any*.
 */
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
    val comparison = stringResource(COMPARISONS.first { it.first == draft.comparison }.second)
    val comparisonDescription =
        listText(listOf(stringResource(R.string.filter_comparison_description, label), comparison))
    val shape = MaterialTheme.shapes.medium
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = CompactLabelStyle, modifier = Modifier.width(72.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(1f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IronTheme.spacing.touchTarget)
                    .clip(shape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .clearAndSetSemantics {
                        contentDescription = comparisonDescription
                        role = Role.DropdownList
                    }
                    .padding(start = 12.dp, end = 6.dp),
            ) {
                Text(comparison, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_arrow_drop_down), null, Modifier.size(20.dp))
            }
            IronExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                COMPARISONS.forEach { (option, text) ->
                    IronMenuItem(
                        text = stringResource(text),
                        onClick = {
                            onChange(draft.copy(comparison = option))
                            expanded = false
                        },
                    )
                }
            }
        }
        ValueBox(field, draft, unit, numbers, label, onChange)
    }
}

/**
 * A criterion's value: a 90 × 48 dp box with a 1 dp outline, 12 dp corners and no fill, like the comparison menu beside
 * it, with the number at 15 sp, 700 and its unit centred in it, or a dash while the comparison is *any*. An unreadable
 * value gets a 2 dp error edge instead.
 */
@Suppress("LongParameterList") // The criterion, its value and how to read and change it.
@Composable
private fun ValueBox(
    field: Field,
    draft: Draft,
    unit: String?,
    numbers: NumberFormatter,
    label: String,
    onChange: (Draft) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val boxModifier = Modifier.width(VALUE_WIDTH).heightIn(min = IronTheme.spacing.touchTarget)
    if (draft.comparison == Comparison.ANY) {
        Box(boxModifier, contentAlignment = Alignment.Center) {
            Text("—", style = FieldValueStyle.withWeight(FontWeight.Bold), color = scheme.onSurfaceVariant)
        }
        return
    }
    val invalid = draft.text.isNotBlank() && parseValue(field, draft.text, numbers) == null
    val valueStyle = FieldValueStyle.withWeight(FontWeight.Bold).copy(color = scheme.onSurface)
    val description = stringResource(R.string.filter_value_description, label)
    val invalidText = stringResource(R.string.filter_value_invalid)
    BasicTextField(
        value = draft.text,
        onValueChange = { onChange(draft.copy(text = it)) },
        singleLine = true,
        textStyle = valueStyle,
        cursorBrush = SolidColor(scheme.onSurface),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (field == Field.TIME) KeyboardType.Text else KeyboardType.Decimal,
        ),
        modifier = boxModifier
            .clip(shape)
            .border(if (invalid) BorderStroke(2.dp, scheme.error) else BorderStroke(1.dp, scheme.outline), shape)
            .semantics {
                contentDescription = description
                if (invalid) error(invalidText)
            },
        decorationBox = { inner ->
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                // As wide as the text, so the number and unit sit together in the middle.
                Box(Modifier.weight(1f, fill = false).width(IntrinsicSize.Max)) {
                    if (draft.text.isEmpty() && field == Field.TIME) {
                        Text(
                            stringResource(R.string.filter_time_hint),
                            style = valueStyle,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    inner()
                }
                if (unit != null) Text(" $unit", style = valueStyle)
            }
        },
    )
}

private val CHIP_HEIGHT = 32.dp
private val VALUE_WIDTH = 90.dp
