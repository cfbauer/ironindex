package app.ironindex.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.ironindex.core.db.Transactions
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.WeightUnitChoice
import app.ironindex.core.platform.NameResolver
import app.ironindex.db.Exercise
import app.ironindex.db.IronIndexDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate

/** An exercise as lists and screens show it. [displayName] is what users see, search and sort by (Detail §3.4). */
data class ExerciseInfo(
    val id: Long,
    val name: String,
    val displayName: String,
    val builtinKey: String?,
    val categoryId: Long,
    val type: ExerciseType,
    val weightUnit: WeightUnitChoice,
    val isFavourite: Boolean,
    val lastUsed: LocalDate?,
    /** The exercise's own weight step in its display unit, or null for the default (Detail §4.2). */
    val weightIncrement: Double? = null,
    val notes: String? = null,
    /** Seconds, 1–3600, or null for the rest timer's default (data-model.md exercise.default_rest_time). */
    val defaultRestTime: Int? = null,
)

/** A new exercise as the add screen collects it (Detail §5). */
data class ExerciseDraft(
    val name: String,
    val categoryId: Long,
    val type: ExerciseType,
    val weightUnit: WeightUnitChoice = WeightUnitChoice.DEFAULT,
    val notes: String? = null,
)

/**
 * Exercises (data-model.md exercise, Detail §5). Names are trimmed, non-empty and unique by exact displayed name.
 * Lists are A–Z by displayed name ignoring letter case (FR-024). Changing the type or the weight unit rewrites logged
 * data, so those go through `TypeChange` and `WeightUnitChange`; everything else is here.
 */
@Suppress("TooManyFunctions") // One function per column the screens edit (Detail §5 "separate small updates").
class ExerciseRepository(
    private val database: IronIndexDb,
    private val transactions: Transactions,
    private val names: NameResolver,
) {
    private val exercises get() = database.exerciseQueries

    /** Every exercise A–Z ignoring case, with the date it was last really used. */
    fun observeAll(): Flow<List<ExerciseInfo>> = combine(
        exercises.selectAll().asFlow().mapToList(Dispatchers.IO),
        database.trainingLogQueries.selectLastUsedDates().asFlow().mapToList(Dispatchers.IO),
    ) { all, lastUsed ->
        val last = lastUsed.mapNotNull { row -> row.last_date?.let { row.exercise_id to LocalDate.parse(it) } }.toMap()
        sorted(all.map { it.toInfo(last[it._id]) })
    }

    fun byId(id: Long): ExerciseInfo? = exercises.selectById(id).executeAsOneOrNull()?.toInfo(null)

    /** Why [name] can't be used (by any exercise other than [exceptId]), or null when it can. */
    fun nameProblem(name: String, exceptId: Long? = null): NameProblem? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> NameProblem.EMPTY
            exercises.selectAll().executeAsList().any { it._id != exceptId && it.displayName() == trimmed } ->
                NameProblem.DUPLICATE
            else -> null
        }
    }

    fun create(draft: ExerciseDraft): NameSaveResult = transactions.write {
        nameProblem(draft.name)?.let { return@write NameSaveResult.Rejected(it) }
        exercises.insert(draft.name.trim(), draft.categoryId, draft.type.id, draft.notes.cleaned(), draft.weightUnit.id)
        NameSaveResult.Saved(exercises.lastInsertedId().executeAsOne())
    }

    /** Name, category and notes. Renaming clears the built-in key (Detail §3.4). */
    fun update(id: Long, name: String, categoryId: Long, notes: String?): NameSaveResult = transactions.write {
        nameProblem(name, exceptId = id)?.let { return@write NameSaveResult.Rejected(it) }
        exercises.updateBasics(name = name.trim(), categoryId = categoryId, notes = notes.cleaned(), id = id)
        NameSaveResult.Saved(id)
    }

    fun setFavourite(id: Long, favourite: Boolean) {
        exercises.updateFavourite(favourite, id)
    }

    fun updateNotes(id: Long, notes: String?) {
        exercises.updateNotes(notes.cleaned(), id)
    }

    fun updateWeightIncrement(id: Long, increment: Double?) {
        require(increment == null || increment > 0) { "Weight increment must be above 0" }
        exercises.updateWeightIncrement(increment, id)
    }

    fun updateDefaultRestTime(id: Long, seconds: Int?) {
        require(seconds == null || seconds in REST_TIME_RANGE) { "Default rest time must be 1–3600 s" }
        exercises.updateDefaultRestTime(seconds, id)
    }

    /**
     * The exercise notes dialog's save (Detail §4.7): notes, weight increment and default rest time in one update. The
     * shown increment is pinned to the exercise even when it was only the global default.
     */
    fun updateNotesDetails(id: Long, notes: String?, increment: Double, defaultRestTime: Int?) = transactions.write {
        updateNotes(id, notes)
        updateWeightIncrement(id, increment)
        updateDefaultRestTime(id, defaultRestTime)
    }

    /** Dates with sets. */
    fun workoutCount(id: Long): Long = database.trainingLogQueries.countWorkoutsByExercise(id).executeAsOne()

    /** What deleting the exercise would also remove, for its confirmation (Detail §5). */
    fun deleteImpact(id: Long): DeleteImpact = DeleteImpact(
        workouts = workoutCount(id),
        routines = database.routineQueries.countRoutinesWithExercise(id).executeAsOne(),
        goals = database.goalQueries.countForExercise(id).executeAsOne(),
        graphFavourites = database.exerciseGraphFavouriteQueries.countGroupsWithExercise(id).executeAsOne(),
    )

    /**
     * Deletes the exercise and everything that belongs to it in one transaction (Detail §5, FR-090): foreign keys
     * remove its sets, routine entries, goals and graph favourites; set comments, bars and rep-max grid favourites
     * are removed here first (research R3).
     */
    fun delete(id: Long) = transactions.write {
        database.commentQueries.deleteSetCommentsForExercise(id)
        database.barbellQueries.deleteForExercise(id)
        AppLevelCascade.removeFromGridFavourites(database, setOf(id))
        exercises.deleteById(id)
    }

    private fun sorted(list: List<ExerciseInfo>): List<ExerciseInfo> =
        list.sortedWith(
            compareBy<ExerciseInfo> { it.displayName.lowercase() }.thenBy { it.displayName }.thenBy { it.id },
        )

    private fun Exercise.displayName() = names.exerciseName(name, builtin_key)

    private fun Exercise.toInfo(lastUsed: LocalDate?) = ExerciseInfo(
        id = _id,
        name = name,
        displayName = displayName(),
        builtinKey = builtin_key,
        categoryId = category_id,
        type = ExerciseType.fromId(exercise_type_id),
        weightUnit = WeightUnitChoice.fromId(weight_unit_id),
        isFavourite = is_favourite,
        lastUsed = lastUsed,
        weightIncrement = weight_increment,
        notes = notes,
        defaultRestTime = default_rest_time,
    )

    private companion object {
        val REST_TIME_RANGE = 1..3600
    }
}

/**
 * What a delete would also remove, for its confirmation (Detail §5): the dialog names only the counts above 0, and
 * needs a ticked checkbox when [removesAnything]. [exercises] is used for categories only. Set comments, bars and
 * rep-max grid favourite entries go too but are not counted.
 */
data class DeleteImpact(
    val exercises: Long = 0,
    val workouts: Long = 0,
    val routines: Long = 0,
    val goals: Long = 0,
    val graphFavourites: Long = 0,
) {
    val removesAnything: Boolean get() = exercises + workouts + routines + goals + graphFavourites > 0
}

/** Why a name can't be saved: names are trimmed, non-empty and unique by exact displayed name (data-model.md). */
enum class NameProblem { EMPTY, DUPLICATE }

/** The outcome of creating or renaming an exercise or category. */
sealed interface NameSaveResult {
    data class Saved(val id: Long) : NameSaveResult

    data class Rejected(val problem: NameProblem) : NameSaveResult
}

/** Notes and comments: trimmed, and blank means none. */
internal fun String?.cleaned(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
