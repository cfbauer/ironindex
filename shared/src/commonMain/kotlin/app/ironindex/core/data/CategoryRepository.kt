package app.ironindex.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.ironindex.core.prefs.CategorySortOrder
import app.ironindex.db.IronIndexDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A category with its stored colour (signed ARGB); screens draw `DisplayColour.forTheme` of it (Detail §5). */
data class CategoryInfo(val id: Long, val name: String, val builtinKey: String?, val colour: Int)

/** Read side of categories. Editing arrives with User Story 2. */
class CategoryRepository(private val database: IronIndexDb) {
    /** Categories in the `category_sort_order` mode: A–Z (case-insensitive) or manual. */
    fun observeAll(order: CategorySortOrder): Flow<List<CategoryInfo>> {
        val query = when (order) {
            CategorySortOrder.ALPHABETICAL -> database.categoryQueries.selectAllAlphabetical()
            CategorySortOrder.MANUAL -> database.categoryQueries.selectAllManual()
        }
        return query.asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.map { CategoryInfo(it._id, it.name, it.builtin_key, it.colour) }
        }
    }
}
