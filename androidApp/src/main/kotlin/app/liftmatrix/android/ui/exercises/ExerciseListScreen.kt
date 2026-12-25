package app.liftmatrix.android.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.EmptyState
import app.liftmatrix.android.ui.components.EmptyStateButton
import app.liftmatrix.android.ui.components.keyboardPadding
import app.liftmatrix.android.ui.format.relativeAge
import app.liftmatrix.android.ui.theme.CompactLabelStyle
import app.liftmatrix.android.ui.theme.ExerciseNameStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.SectionLabelStyle
import app.liftmatrix.android.ui.theme.weightSpan
import app.liftmatrix.core.domain.colour.DisplayColour

/**
 * The exercise list (Detail §5, design "Exercise selection"). In [PickerMode.ADD] it is the full list: search, row
 * menu (Edit, History, Favourite / Unfavourite, Delete), New exercise and the categories screen. The replace picker
 * shows plain rows that only select, with search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseListScreen(viewModel: ExerciseListViewModel, mode: PickerMode, actions: ExerciseListActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingDelete by viewModel.pendingDelete.collectAsStateWithLifecycle()
    val full = mode != PickerMode.REPLACE
    val noMatches = state.rows.isEmpty() && state.searching
    var confirmUnfavourite by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (full) R.string.picker_title_add else R.string.picker_title_replace))
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (full) {
                        IconButton(onClick = actions.onOpenCategories) {
                            Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.picker_categories))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            // Hidden while nothing matches, as designed: the empty state offers *Create "…"* instead.
            if (full && !noMatches) {
                val fabLabel = stringResource(R.string.picker_new_exercise)
                ExtendedFloatingActionButton(
                    onClick = { actions.onNewExercise(viewModel.shownCategoryId(), null) },
                    // The extended FAB hides its text from TalkBack and is announced by the icon's description.
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = fabLabel) },
                    text = { Text(fabLabel) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        Column(Modifier.keyboardPadding(padding).fillMaxSize()) {
            SearchField(viewModel)
            CategoryChips(state, onChoose = viewModel::choose)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (noMatches) {
                NoMatches(
                    query = viewModel.query.text.toString(),
                    onCreate = if (full) actions.onNewExercise else null,
                    categoryId = viewModel.shownCategoryId(),
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = IronTheme.spacing.homeListBottomSpace)) {
                    item {
                        Text(
                            text = sectionTitle(state),
                            style = SectionLabelStyle,
                            color = IronTheme.colors.uvText,
                            modifier = Modifier
                                .padding(start = 20.dp, top = 14.dp, bottom = 6.dp)
                                .semantics { heading() },
                        )
                    }
                    items(state.rows, key = { it.id }) { row ->
                        ExerciseRow(
                            row = row,
                            searching = state.searching,
                            onClick = { actions.onPick(row.id) },
                            menu = if (full) {
                                RowMenuActions(
                                    onEdit = { actions.onEdit(row.id) },
                                    onHistory = { actions.onHistory(row.id) },
                                    onFavourite = {
                                        when {
                                            !row.isFavourite -> viewModel.setFavourite(row.id, true)
                                            // Un-favouriting asks first only inside the Favourites view (Detail §5).
                                            state.filter == CategoryFilter.Favourites -> confirmUnfavourite = row.id
                                            else -> viewModel.setFavourite(row.id, false)
                                        }
                                    },
                                    onDelete = { viewModel.askToDelete(row) },
                                )
                            } else {
                                null
                            },
                        )
                        // One divider colour under the chips and between rows, as designed (tokens.md: outlineVariant).
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    confirmUnfavourite?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.picker_unfavourite_title),
            message = null,
            confirmLabel = stringResource(R.string.picker_unfavourite),
            onConfirm = {
                viewModel.setFavourite(id, false)
                confirmUnfavourite = null
            },
            onDismiss = { confirmUnfavourite = null },
        )
    }
    pendingDelete?.let { pending ->
        DeleteExerciseDialog(
            name = pending.name,
            impact = pending.impact,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }
}

@Composable
private fun sectionTitle(state: PickerState): String {
    val count = state.rows.size
    val filter = state.filter
    return when {
        state.searching -> pluralStringResource(R.plurals.picker_matches, count, count)
        filter == CategoryFilter.All -> stringResource(R.string.picker_section_all)
        filter is CategoryFilter.Category -> {
            val name = state.categories.firstOrNull { it.id == filter.id }?.displayName.orEmpty()
            stringResource(R.string.picker_section_filtered, name.uppercase(), count)
        }
        else -> {
            val name = stringResource(R.string.picker_favourites)
            stringResource(R.string.picker_section_filtered, name.uppercase(), count)
        }
    }
}

/** The pill search field (Selection design): 56 dp on surfaceContainerHigh, 22 dp icons, 4 dp above and below. */
@Composable
private fun SearchField(viewModel: ExerciseListViewModel) {
    val hasText = viewModel.query.text.isNotEmpty()
    TextField(
        state = viewModel.query,
        placeholder = { Text(stringResource(R.string.picker_search_hint)) },
        leadingIcon = {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.size(SEARCH_ICON))
        },
        trailingIcon = {
            if (hasText) {
                IconButton(onClick = { viewModel.query.clearText() }) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        stringResource(R.string.picker_search_clear),
                        Modifier.size(SEARCH_ICON),
                    )
                }
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = IronTheme.shapes.full,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.onSurface,
            focusedTrailingIconColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = IronTheme.spacing.screenMargin, vertical = 4.dp),
    )
}

@Composable
private fun CategoryChips(state: PickerState, onChoose: (CategoryFilter) -> Unit) {
    val description = stringResource(R.string.picker_category_filter)
    // One choice at a time, so the chips are a group of radio buttons. Selection design: 8 dp apart, 16 dp at the
    // ends, 4 dp below.
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 4.dp),
        modifier = Modifier.selectableGroup().semantics { contentDescription = description },
    ) {
        if (state.hasFavourites) {
            item {
                Chip(
                    label = stringResource(R.string.picker_favourites),
                    selected = state.filter == CategoryFilter.Favourites,
                    dot = null,
                    icon = R.drawable.ic_star_filled,
                ) { onChoose(CategoryFilter.Favourites) }
            }
        }
        item {
            Chip(stringResource(R.string.picker_all), state.filter == CategoryFilter.All, null, null) {
                onChoose(CategoryFilter.All)
            }
        }
        items(state.categories, key = { it.id }) { category ->
            Chip(
                label = category.displayName,
                selected = state.filter == CategoryFilter.Category(category.id),
                dot = category.colour,
                icon = null,
            ) { onChoose(CategoryFilter.Category(category.id)) }
        }
    }
}

/**
 * A category chip (Selection design): 36 dp with 10 dp corners, centred in its 48 dp target, 14 sp at 600 with the
 * dot or star 8 dp before it. Unselected it is outlined; selected, secondaryContainer, led by a 16 dp ✓ as the filter
 * sheet's chips are (design review 2026-12-17). The 48 dp box is the radio button and the ripple stays on the chip.
 */
@Composable
private fun Chip(label: String, selected: Boolean, dot: Int?, icon: Int?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val content = if (selected) scheme.onSecondaryContainer else scheme.onSurface
    // The target is at least 48 × 48 dp; a short label such as *All* draws a 45 dp chip inside it.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .sizeIn(minWidth = IronTheme.spacing.touchTarget, minHeight = IronTheme.spacing.touchTarget)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .heightIn(min = CHIP_HEIGHT)
                .clip(CHIP_SHAPE)
                .background(if (selected) scheme.secondaryContainer else Color.Transparent)
                .border(1.dp, if (selected) scheme.secondaryContainer else scheme.outline, CHIP_SHAPE)
                .indication(interaction, ripple())
                .padding(horizontal = 14.dp),
        ) {
            if (selected) {
                Icon(painterResource(R.drawable.ic_check), null, tint = content, modifier = Modifier.size(16.dp))
            }
            when {
                icon != null -> Icon(painterResource(icon), null, tint = content, modifier = Modifier.size(16.dp))
                dot != null -> CategoryDot(dot)
            }
            Text(label, style = CompactLabelStyle, color = content)
        }
    }
}

/** A category colour, derived per theme so it stays 3 : 1 visible (Detail §5). The name is always beside it. */
@Composable
fun CategoryDot(storedColour: Int, size: Int = 10) {
    val dark = IronTheme.colors.isDark
    Box(
        Modifier
            .size(size.dp)
            .clip(IronTheme.shapes.full)
            .background(Color(DisplayColour.forTheme(storedColour, dark))),
    )
}

/**
 * [name] as the Selection design draws it: at 500, or while searching at 400 with the matches at 800 (Detail §5).
 */
private fun bolded(name: String, matches: List<IntRange>, searching: Boolean): AnnotatedString = buildAnnotatedString {
    append(name)
    if (searching) addStyle(weightSpan(FontWeight.Normal), 0, name.length)
    val match = weightSpan(FontWeight.ExtraBold)
    matches.forEach { addStyle(match, it.first, it.last + 1) }
}

@Composable
private fun ExerciseRow(row: PickerRow, searching: Boolean, onClick: () -> Unit, menu: RowMenuActions?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowTwoLines)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        ) {
            Text(bolded(row.name, row.matches, searching), style = ExerciseNameStyle)
            Spacer(Modifier.size(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                row.category?.let {
                    CategoryDot(it.colour)
                    Spacer(Modifier.size(6.dp))
                }
                Text(
                    text = stringResource(R.string.picker_detail, row.categoryName, relativeAge(row.lastUsed)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (row.isFavourite) {
            Icon(
                painterResource(R.drawable.ic_star_filled),
                contentDescription = stringResource(R.string.picker_favourite_description),
                tint = with(MaterialTheme.colorScheme) { if (IronTheme.colors.isDark) primary else onSurface },
                modifier = Modifier.size(18.dp),
            )
        }
        if (menu != null) RowMenu(row, menu)
    }
}

@Composable
private fun NoMatches(query: String, onCreate: ((Long?, String?) -> Unit)?, categoryId: Long?) {
    val suggested = query.trim().split(Regex("\\s+")).joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecase() }
    }
    EmptyState(
        title = stringResource(R.string.picker_no_matches_title),
        message = stringResource(R.string.picker_no_matches_message, query.trim()),
        icon = R.drawable.ic_zoom_out,
        // Scrolls: with the keyboard open the screen ends at its top, and *Create "…"* must still be reachable (T294).
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp),
        action = onCreate?.let {
            {
                EmptyStateButton(
                    stringResource(R.string.picker_create, suggested),
                    onClick = { it(categoryId, suggested) },
                    icon = R.drawable.ic_add,
                )
            }
        },
    )
}

private val SEARCH_ICON = 22.dp
private val CHIP_HEIGHT = 36.dp
private val CHIP_SHAPE = RoundedCornerShape(10.dp)
