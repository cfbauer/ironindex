package app.liftmatrix.android.ui.exercises

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.DeleteImpact
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.domain.exercises.ExerciseSearch
import app.liftmatrix.core.format.RelativeAge
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the picker is for: adding to the day (the full exercise list), or replacing one on Home (Detail §5). */
/**
 * Why the exercise list was opened: [ADD] logs the picked exercise, [REPLACE] hands it back to replace another, and
 * [ROUTINE] hands it back to a routine day (the full list, Detail §5).
 */
enum class PickerMode { ADD, REPLACE, ROUTINE }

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
    val isFavourite: Boolean = false,
    /** Characters of [name] to draw in bold for the current search (Detail §5). */
    val matches: List<IntRange> = emptyList(),
)

data class PickerState(
    val categories: List<CategoryInfo> = emptyList(),
    val hasFavourites: Boolean = false,
    val filter: CategoryFilter = CategoryFilter.All,
    val searching: Boolean = false,
    val rows: List<PickerRow> = emptyList(),
)

/** Where the exercise list's actions lead; the replace picker only uses [onPick] (Detail §5). */
data class ExerciseListActions(
    val onBack: () -> Unit,
    val onPick: (exerciseId: Long) -> Unit,
    val onNewExercise: (categoryId: Long?, name: String?) -> Unit = { _, _ -> },
    val onEdit: (exerciseId: Long) -> Unit = {},
    val onHistory: (exerciseId: Long) -> Unit = {},
    val onOpenCategories: () -> Unit = {},
)

/** An exercise about to be deleted, with what else goes with it (Detail §5). */
data class PendingDelete(val id: Long, val name: String, val impact: DeleteImpact)

/**
 * The exercise list and picker (Detail §5): A–Z by displayed name ignoring case; category chips; multi-word search
 * within the chosen chip, with matches bolded; favourite, delete and the other row actions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseListViewModel(
    private val exercises: ExerciseRepository,
    categories: CategoryRepository,
    preferences: PreferenceStore,
    private val currentDay: CurrentDay,
) : ViewModel() {
    val query = TextFieldState()
    private val filter = MutableStateFlow<CategoryFilter>(CategoryFilter.All)
    private val deleting = MutableStateFlow<PendingDelete?>(null)
    val pendingDelete: StateFlow<PendingDelete?> = deleting.asStateFlow()

    private val categoryList = preferences.observe(PrefKeys.CATEGORY_SORT_ORDER)
        .flatMapLatest { categories.observeAll(CategorySortOrder.valueOf(it)) }

    val state: StateFlow<PickerState> = combine(
        exercises.observeAll(),
        categoryList,
        filter,
        snapshotFlow { query.text.toString() },
    ) { all, cats, chosen, text ->
        val byId = cats.associateBy { it.id }
        val hasFavourites = all.any { it.isFavourite }
        val active = if (chosen == CategoryFilter.Favourites && !hasFavourites) CategoryFilter.All else chosen
        val today = currentDay.today()
        val inFilter = all.filter {
            when (active) {
                CategoryFilter.All -> true
                CategoryFilter.Favourites -> it.isFavourite
                is CategoryFilter.Category -> it.categoryId == active.id
            }
        }
        val rows = ExerciseSearch.search(text, inFilter) { it.displayName }.map { match ->
            val exercise = match.item
            PickerRow(
                id = exercise.id,
                name = exercise.displayName,
                category = byId[exercise.categoryId],
                categoryName = byId[exercise.categoryId]?.displayName.orEmpty(),
                lastUsed = RelativeAge.of(exercise.lastUsed, today),
                isFavourite = exercise.isFavourite,
                matches = match.ranges,
            )
        }
        PickerState(cats, hasFavourites, active, ExerciseSearch.words(text).isNotEmpty(), rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PickerState())

    fun choose(next: CategoryFilter) {
        filter.value = next
    }

    /** The category a new exercise starts in: the one being shown (Detail §5). */
    fun shownCategoryId(): Long? = (state.value.filter as? CategoryFilter.Category)?.id

    fun setFavourite(id: Long, favourite: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { exercises.setFavourite(id, favourite) }
    }

    fun askToDelete(row: PickerRow) {
        viewModelScope.launch {
            val impact = withContext(Dispatchers.IO) { exercises.deleteImpact(row.id) }
            deleting.value = PendingDelete(row.id, row.name, impact)
        }
    }

    fun cancelDelete() {
        deleting.value = null
    }

    fun confirmDelete() {
        val target = deleting.value ?: return
        deleting.value = null
        viewModelScope.launch(Dispatchers.IO) { exercises.delete(target.id) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
