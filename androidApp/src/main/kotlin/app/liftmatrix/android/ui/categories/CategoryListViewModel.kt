package app.liftmatrix.android.ui.categories

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.DeleteImpact
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A category row with how many exercises it holds. */
data class CategoryRow(val category: CategoryInfo, val exercises: Int)

data class CategoryListState(
    val rows: List<CategoryRow> = emptyList(),
    val hasFavourites: Boolean = false,
    val order: CategorySortOrder = CategorySortOrder.ALPHABETICAL,
    val showColours: Boolean = false,
)

/** A category about to be deleted, with what goes with it (Detail §5). */
data class PendingCategoryDelete(val category: CategoryInfo, val impact: DeleteImpact)

/** The reorder mode's working copy: the chosen sort mode and, for manual, the dragged order (Detail §5). */
data class Reordering(val order: CategorySortOrder, val manual: List<CategoryInfo>)

/**
 * The categories screen (Detail §5): alphabetical or manual order, reorder, the Colours toggle, and edit and delete
 * from each row's menu. Reorder Save in manual mode rewrites `sort_order` 0..n-1; in alphabetical mode only the
 * preference changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CategoryListViewModel(
    private val categories: CategoryRepository,
    exercises: ExerciseRepository,
    private val preferences: PreferenceStore,
) : ViewModel() {
    private val order = preferences.observe(PrefKeys.CATEGORY_SORT_ORDER).map { CategorySortOrder.valueOf(it) }

    val state: StateFlow<CategoryListState> = combine(
        order.flatMapLatest { sort -> categories.observeAll(sort).map { sort to it } },
        exercises.observeAll(),
        preferences.observe(PrefKeys.CATEGORY_SHOW_COLOURS),
    ) { (sort, list), all, colours ->
        val counts = all.groupingBy { it.categoryId }.eachCount()
        CategoryListState(
            rows = list.map { CategoryRow(it, counts[it.id] ?: 0) },
            hasFavourites = all.any { it.isFavourite },
            order = sort,
            showColours = colours,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CategoryListState())

    var reordering by mutableStateOf<Reordering?>(null)
        private set

    var pendingDelete by mutableStateOf<PendingCategoryDelete?>(null)
        private set

    fun setShowColours(show: Boolean) {
        viewModelScope.launch { preferences.set(PrefKeys.CATEGORY_SHOW_COLOURS, show) }
    }

    fun startReorder() {
        viewModelScope.launch {
            val manual = withContext(Dispatchers.IO) { categories.all(CategorySortOrder.MANUAL) }
            reordering = Reordering(state.value.order, manual)
        }
    }

    fun chooseReorderMode(mode: CategorySortOrder) {
        reordering = reordering?.copy(order = mode)
    }

    fun move(from: Int, to: Int) {
        val current = reordering ?: return
        reordering = current.copy(manual = current.manual.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun cancelReorder() {
        reordering = null
    }

    fun saveReorder() {
        val done = reordering ?: return
        reordering = null
        viewModelScope.launch {
            if (done.order == CategorySortOrder.MANUAL) {
                withContext(Dispatchers.IO) { categories.saveManualOrder(done.manual.map { it.id }) }
            }
            preferences.set(PrefKeys.CATEGORY_SORT_ORDER, done.order.name)
        }
    }

    suspend fun update(id: Long, name: String, colour: Int): NameSaveResult =
        withContext(Dispatchers.IO) { categories.update(id, name, colour) }

    fun askToDelete(category: CategoryInfo) {
        viewModelScope.launch {
            val impact = withContext(Dispatchers.IO) { categories.deleteImpact(category.id) }
            pendingDelete = PendingCategoryDelete(category, impact)
        }
    }

    fun cancelDelete() {
        pendingDelete = null
    }

    fun confirmDelete() {
        val target = pendingDelete ?: return
        pendingDelete = null
        viewModelScope.launch(Dispatchers.IO) { categories.delete(target.category.id) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
