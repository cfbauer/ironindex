package app.ironindex.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.WeightUnitChoice
import app.ironindex.db.Exercise
import app.ironindex.db.IronIndexDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate

/** An exercise as lists and screens show it. [name] is the stored name; display goes through `NameResolver`. */
data class ExerciseInfo(
    val id: Long,
    val name: String,
    val builtinKey: String?,
    val categoryId: Long,
    val type: ExerciseType,
    val weightUnit: WeightUnitChoice,
    val isFavourite: Boolean,
    val lastUsed: LocalDate?,
    /** The exercise's own weight step in its display unit, or null for the default (Detail §4.2). */
    val weightIncrement: Double? = null,
    val notes: String? = null,
)

/** Read side of exercises for the picker, Home and the training screen. Editing arrives with User Story 2. */
class ExerciseRepository(private val database: IronIndexDb) {
    private val exercises get() = database.exerciseQueries

    /** Every exercise A–Z (case-insensitive), with the date it was last really used. */
    fun observeAll(): Flow<List<ExerciseInfo>> = combine(
        exercises.selectAll().asFlow().mapToList(Dispatchers.IO),
        database.trainingLogQueries.selectLastUsedDates().asFlow().mapToList(Dispatchers.IO),
    ) { all, lastUsed ->
        val last = lastUsed.mapNotNull { row -> row.last_date?.let { row.exercise_id to LocalDate.parse(it) } }.toMap()
        all.map { it.toInfo(last[it._id]) }
    }

    fun byId(id: Long): ExerciseInfo? = exercises.selectById(id).executeAsOneOrNull()?.toInfo(null)

    private fun Exercise.toInfo(lastUsed: LocalDate?) = ExerciseInfo(
        id = _id,
        name = name,
        builtinKey = builtin_key,
        categoryId = category_id,
        type = ExerciseType.fromId(exercise_type_id),
        weightUnit = WeightUnitChoice.fromId(weight_unit_id),
        isFavourite = is_favourite,
        lastUsed = lastUsed,
        weightIncrement = weight_increment,
        notes = notes,
    )
}
