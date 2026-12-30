package app.liftmatrix.core.data

import app.liftmatrix.db.LiftMatrixDb

/**
 * References that can't be foreign keys, removed in the caller's transaction (data-model.md, research R3). Set
 * comments and bars have their own delete queries; rep-max grid favourites hold comma-joined exercise ids, so they are
 * rewritten here.
 */
internal object AppLevelCascade {
    /** Removes [exerciseIds] from every grid favourite, deleting any favourite left with no exercises. */
    fun removeFromGridFavourites(database: LiftMatrixDb, exerciseIds: Set<Long>) {
        val queries = database.repMaxGridFavouriteQueries
        val removed = exerciseIds.map { it.toString() }.toSet()
        queries.selectAll().executeAsList().forEach { favourite ->
            val ids = favourite.exercise_ids.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val kept = ids.filterNot { it in removed }
            when {
                kept.isEmpty() -> queries.deleteById(favourite._id)
                kept.size != ids.size -> queries.updateExerciseIds(kept.joinToString(","), favourite._id)
            }
        }
    }
}
