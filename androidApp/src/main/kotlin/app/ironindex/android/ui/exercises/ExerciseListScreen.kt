package app.ironindex.android.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ironindex.android.R
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.format.relativeAge
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.data.CategoryRepository
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.domain.colour.DisplayColour
import app.ironindex.core.format.RelativeAge
import app.ironindex.core.platform.NameResolver
import app.ironindex.core.prefs.CategorySortOrder
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** What the picker is for: adding to the day, or replacing an exercise on Home (Detail §5, §14.1). */
enum class PickerMode { ADD, REPLACE }

/** The category chips: Favourites (only while there are favourites), All, then each category (Detail §5). */
sealed interface CategoryFilter {
    data object All : CategoryFilter
    data object Favourites : CategoryFilter
    data class Category(val id: Long) : CategoryFilter
}

data class PickerRow(
    val id: Long,
    val name: String,
    val category: CategoryInfo?,
    val categoryName: String,
    val lastUsed: RelativeAge,
)

data class PickerState(
    val categories: List<CategoryInfo> = emptyList(),
    val categoryNames: Map<Long, String> = emptyMap(),
    val hasFavourites: Boolean = false,
    val filter: CategoryFilter = CategoryFilter.All,
    val rows: List<PickerRow> = emptyList(),
)

/**
 * The basic exercise picker (US1, Detail §5): A–Z, case-insensitive; category chips; each row shows its category and
 * when it was last used. Search, the row menu and New exercise arrive with User Story 2.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseListViewModel(
    exercises: ExerciseRepository,
    categories: CategoryRepository,
    preferences: PreferenceStore,
    private val names: NameResolver,
    private val currentDay: CurrentDay,
) : ViewModel() {
    private val filter = MutableStateFlow<CategoryFilter>(CategoryFilter.All)

    private val categoryList = preferences.observe(PrefKeys.CATEGORY_SORT_ORDER)
        .flatMapLatest { categories.observeAll(CategorySortOrder.valueOf(it)) }

    val state: StateFlow<PickerState> = combine(exercises.observeAll(), categoryList, filter) { all, cats, chosen ->
        val byId = cats.associateBy { it.id }
        val catNames = cats.associate { it.id to names.categoryName(it.name, it.builtinKey) }
        val hasFavourites = all.any { it.isFavourite }
        val active = if (chosen == CategoryFilter.Favourites && !hasFavourites) CategoryFilter.All else chosen
        val today = currentDay.today()
        val rows = all
            .filter {
                when (active) {
                    CategoryFilter.All -> true
                    CategoryFilter.Favourites -> it.isFavourite
                    is CategoryFilter.Category -> it.categoryId == active.id
                }
            }
            .map {
                PickerRow(
                    id = it.id,
                    name = names.exerciseName(it.name, it.builtinKey),
                    category = byId[it.categoryId],
                    categoryName = catNames[it.categoryId].orEmpty(),
                    lastUsed = RelativeAge.of(it.lastUsed, today),
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        PickerState(cats, catNames, hasFavourites, active, rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PickerState())

    fun choose(next: CategoryFilter) {
        filter.value = next
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/** The picker screen. [onPick] gets the chosen exercise: it opens the training screen, or completes a replace. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseListScreen(
    viewModel: ExerciseListViewModel,
    mode: PickerMode,
    onBack: () -> Unit,
    onPick: (exerciseId: Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = if (mode == PickerMode.ADD) R.string.picker_title_add else R.string.picker_title_replace
                    Text(stringResource(title))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            CategoryChips(state, onChoose = viewModel::choose)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LazyColumn(contentPadding = PaddingValues(bottom = IronTheme.spacing.homeListBottomSpace)) {
                item {
                    Text(
                        text = sectionTitle(state),
                        style = MaterialTheme.typography.labelMedium,
                        color = IronTheme.colors.uvText,
                        modifier = Modifier
                            .padding(start = 20.dp, top = 14.dp, bottom = 6.dp)
                            .semantics { heading() },
                    )
                }
                items(state.rows, key = { it.id }) { row ->
                    ExerciseRow(row = row, onClick = { onPick(row.id) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainer)
                }
            }
        }
    }
}

@Composable
private fun sectionTitle(state: PickerState): String {
    val name = when (val filter = state.filter) {
        CategoryFilter.All -> return stringResource(R.string.picker_section_all)
        CategoryFilter.Favourites -> stringResource(R.string.picker_favourites)
        is CategoryFilter.Category -> state.categoryNames[filter.id].orEmpty()
    }
    return stringResource(R.string.picker_section_filtered, name.uppercase(), state.rows.size)
}

@Composable
private fun CategoryChips(state: PickerState, onChoose: (CategoryFilter) -> Unit) {
    val description = stringResource(R.string.picker_category_filter)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.semantics { contentDescription = description },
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
                label = state.categoryNames[category.id].orEmpty(),
                selected = state.filter == CategoryFilter.Category(category.id),
                dot = category.colour,
                icon = null,
            ) { onChoose(CategoryFilter.Category(category.id)) }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, dot: Int?, icon: Int?, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = when {
            icon != null -> ({ Icon(painterResource(icon), null, Modifier.size(16.dp)) })
            dot != null -> ({ CategoryDot(dot) })
            else -> null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    )
}

/** A category colour, derived per theme so it stays 3 : 1 visible (Detail §5). The name is always beside it. */
@Composable
private fun CategoryDot(storedColour: Int) {
    val dark = IronTheme.colors.isDark
    Box(
        Modifier
            .size(10.dp)
            .clip(IronTheme.shapes.full)
            .background(Color(DisplayColour.forTheme(storedColour, dark))),
    )
}

@Composable
private fun ExerciseRow(row: PickerRow, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowTwoLines)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(row.name, style = MaterialTheme.typography.bodyLarge)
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
}
