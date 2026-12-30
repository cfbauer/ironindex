package app.liftmatrix.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.colour.CategoryPalette
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.db.Category
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A category with its stored colour (signed ARGB); screens draw `DisplayColour.forTheme` of it (Detail §5). */
data class CategoryInfo(
    val id: Long,
    val name: String,
    val displayName: String,
    val builtinKey: String?,
    val colour: Int,
)


/**
 * Categories (data-model.md Category, Detail §5). Names are trimmed, non-empty and unique by exact displayed name. The
 * list is A–Z by displayed name ignoring letter case (FR-024), or the manual `sort_order`.
 */
@Suppress("TooManyFunctions") // Reads, the edit dialog's checks and writes, reorder, and delete with its counts.
class CategoryRepository(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
    private val names: NameResolver,
) {
    private val categories get() = database.categoryQueries

    fun observeAll(order: CategorySortOrder): Flow<List<CategoryInfo>> =
        categories.selectAllManual().asFlow().mapToList(Dispatchers.IO).map { rows -> ordered(rows, order) }

    fun all(order: CategorySortOrder): List<CategoryInfo> = ordered(categories.selectAllManual().executeAsList(), order)

    fun byId(id: Long): CategoryInfo? = categories.selectById(id).executeAsOneOrNull()?.toInfo()

    /** Why [name] can't be used (by any category other than [exceptId]), or null when it can. */
    fun nameProblem(name: String, exceptId: Long? = null): NameProblem? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> NameProblem.EMPTY
            categories.selectAllManual().executeAsList().any { it._id != exceptId && it.displayName() == trimmed } ->
                NameProblem.DUPLICATE
            else -> null
        }
    }

    /** A new category goes after the highest `sort_order` (data-model.md Category.sort_order). */
    fun create(name: String, colour: Int): NameSaveResult = transactions.write {
        nameProblem(name)?.let { return@write NameSaveResult.Rejected(it) }
        categories.insert(name.trim(), null, colour, categories.nextSortOrder().executeAsOne().toInt())
        NameSaveResult.Saved(categories.lastInsertedId().executeAsOne())
    }

    /** Name and colour. Renaming clears the built-in key (Detail §3.4). */
    fun update(id: Long, name: String, colour: Int): NameSaveResult = transactions.write {
        nameProblem(name, exceptId = id)?.let { return@write NameSaveResult.Rejected(it) }
        categories.rename(name = name.trim(), id = id)
        categories.updateColour(colour, id)
        NameSaveResult.Saved(id)
    }

    /** Reorder Save in manual mode: `sort_order` becomes 0..n-1 in [orderedIds] order (Detail §5). */
    fun saveManualOrder(orderedIds: List<Long>) = transactions.write {
        orderedIds.forEachIndexed { index, id -> categories.updateSortOrder(index, id) }
    }

    /** The first palette colour no category uses, or the first colour when all are taken (Detail §5). */
    fun defaultColour(): Int {
        val used = categories.selectAllManual().executeAsList().map { it.colour }.toSet()
        return CategoryPalette.COLOURS.firstOrNull { it !in used } ?: CategoryPalette.COLOURS.first()
    }

    /** What deleting the category would also remove, for its confirmation (Detail §5). */
    fun deleteImpact(id: Long): DeleteImpact = DeleteImpact(
        exercises = database.exerciseQueries.countByCategory(id).executeAsOne(),
        workouts = database.trainingLogQueries.countWorkoutsByCategory(id).executeAsOne(),
        routines = database.routineQueries.countRoutinesWithCategory(id).executeAsOne(),
        goals = database.goalQueries.countForCategory(id).executeAsOne(),
        graphFavourites = database.exerciseGraphFavouriteQueries.countGroupsWithCategory(id).executeAsOne(),
    )

    /**
     * Deletes the category in one transaction (Detail §5): the app-level references of its exercises first (set
     * comments, bars, rep-max grid favourites), then the category, whose foreign keys remove its exercises and their
     * sets, routine entries, goals and graph favourites.
     */
    fun delete(id: Long) = transactions.write {
        val exerciseIds = database.exerciseQueries.selectIdsByCategory(id).executeAsList().toSet()
        database.commentQueries.deleteSetCommentsForCategory(id)
        database.barbellQueries.deleteForCategory(id)
        AppLevelCascade.removeFromGridFavourites(database, exerciseIds)
        categories.deleteById(id)
    }

    private fun ordered(rows: List<Category>, order: CategorySortOrder): List<CategoryInfo> {
        val infos = rows.map { it.toInfo() }
        return when (order) {
            CategorySortOrder.MANUAL -> infos
            CategorySortOrder.ALPHABETICAL ->
                infos.sortedWith(compareBy<CategoryInfo> { it.displayName.lowercase() }.thenBy { it.displayName })
        }
    }

    private fun Category.displayName() = names.categoryName(name, builtin_key)

    private fun Category.toInfo() = CategoryInfo(_id, name, displayName(), builtin_key, colour)
}
