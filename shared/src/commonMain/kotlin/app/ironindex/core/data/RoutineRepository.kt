package app.ironindex.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.ironindex.core.db.Transactions
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.model.SetValues
import app.ironindex.db.IronIndexDb
import app.ironindex.db.Routine
import app.ironindex.db.RoutineSection
import app.ironindex.db.RoutineSectionExercise
import app.ironindex.db.RoutineSectionExerciseSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

data class RoutineInfo(val id: Long, val name: String, val notes: String?)

/** A routine "day" (`RoutineSection`) with its exercises in order. */
data class RoutineDay(
    val id: Long,
    val routineId: Long,
    val name: String,
    val sortOrder: Int,
    val exercises: List<RoutineEntry>,
)

/** One exercise of a day (`RoutineSectionExercise`). Only [PopulateSetsType.PREDEFINED_SETS] entries have [sets]. */
data class RoutineEntry(
    val id: Long,
    val dayId: Long,
    val exerciseId: Long,
    val sortOrder: Int,
    val populateSetsType: PopulateSetsType,
    val sets: List<RoutineSet>,
)

/** A predefined set (`RoutineSectionExerciseSet`). A 0 is filled from the last log when applied (Detail §6). */
data class RoutineSet(val id: Long, val values: SetValues, val sortOrder: Int)

/** A predefined set as Edit Sets saves it: [id] for a set that already exists, null for a new one. */
data class RoutineSetDraft(val id: Long? = null, val values: SetValues)

sealed interface SetsSaveResult {
    data object Saved : SetsSaveResult

    /** "Use predefined sets" with no sets (Detail §6). Nothing was changed. */
    data object NoSets : SetsSaveResult
}

sealed interface MoveDayResult {
    data object Moved : MoveDayResult

    /** The other day already has the exercise; an exercise appears at most once per day (Detail §6). */
    data object AlreadyInDay : MoveDayResult

    /** The exercise or the day is gone, or the day belongs to another routine. */
    data object NotFound : MoveDayResult
}

/**
 * Routines, their days, exercises and predefined sets (data-model.md Routine…, Detail §6). Routine names are trimmed,
 * non-empty and unique by exact match; day names are required. A new day or exercise goes after the highest
 * `sort_order` (so the first is 1), and a reorder rewrites them as 0..n-1. Applying a routine is `ApplyRoutine`.
 */
@Suppress("TooManyFunctions") // One function per edit the routine screens make (Detail §6).
class RoutineRepository(
    private val database: IronIndexDb,
    private val transactions: Transactions,
) {
    private val routines get() = database.routineQueries

    /** Every routine A–Z ignoring case. */
    fun observeAll(): Flow<List<RoutineInfo>> =
        routines.selectRoutines().asFlow().mapToList(Dispatchers.IO).map { rows -> rows.map { it.toInfo() } }

    fun byId(id: Long): RoutineInfo? = routines.selectRoutineById(id).executeAsOneOrNull()?.toInfo()

    /** Why [name] can't be used (by any routine other than [exceptId]), or null when it can. */
    fun nameProblem(name: String, exceptId: Long? = null): NameProblem? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> NameProblem.EMPTY
            routines.selectRoutines().executeAsList().any { it._id != exceptId && it.name == trimmed } ->
                NameProblem.DUPLICATE
            else -> null
        }
    }

    fun create(name: String, notes: String?): NameSaveResult = transactions.write {
        nameProblem(name)?.let { return@write NameSaveResult.Rejected(it) }
        routines.insertRoutine(name.trim(), notes.cleaned())
        NameSaveResult.Saved(routines.lastInsertedId().executeAsOne())
    }

    fun update(id: Long, name: String, notes: String?): NameSaveResult = transactions.write {
        nameProblem(name, exceptId = id)?.let { return@write NameSaveResult.Rejected(it) }
        routines.updateRoutine(name = name.trim(), notes = notes.cleaned(), id = id)
        NameSaveResult.Saved(id)
    }

    /** A deep copy of routine [id] named [name]: notes, days, exercises and predefined sets, all new rows. */
    fun copy(id: Long, name: String): NameSaveResult = transactions.write {
        nameProblem(name)?.let { return@write NameSaveResult.Rejected(it) }
        val original = checkNotNull(routines.selectRoutineById(id).executeAsOneOrNull()) { "No routine $id" }
        routines.insertRoutine(name.trim(), original.notes)
        val copyId = routines.lastInsertedId().executeAsOne()
        days(id).forEach { day ->
            routines.insertSection(copyId, day.name, day.sortOrder)
            val dayId = routines.lastInsertedId().executeAsOne()
            day.exercises.forEach { entry ->
                routines.insertSectionExercise(dayId, entry.exerciseId, entry.sortOrder, entry.populateSetsType.id)
                val entryId = routines.lastInsertedId().executeAsOne()
                entry.sets.forEach { insertSet(entryId, it.values, it.sortOrder) }
            }
        }
        NameSaveResult.Saved(copyId)
    }

    /**
     * Deletes the routine; foreign keys remove its days, exercises and predefined sets, and the logged sets that came
     * from them keep their values but are no longer tied to the routine (data-model.md).
     */
    fun delete(id: Long) {
        routines.deleteRoutine(id)
    }

    // Days

    /** Routine [routineId]'s days in order, each with its exercises and their predefined sets. */
    fun days(routineId: Long): List<RoutineDay> = assemble(
        routines.selectSections(routineId).executeAsList(),
        routines.selectExercisesForRoutine(routineId).executeAsList(),
        routines.selectSetsForRoutine(routineId).executeAsList(),
    )

    /** [days], re-emitted whenever any of the routine tables change. */
    fun observeDays(routineId: Long): Flow<List<RoutineDay>> = combine(
        routines.selectSections(routineId).asFlow().mapToList(Dispatchers.IO),
        routines.selectExercisesForRoutine(routineId).asFlow().mapToList(Dispatchers.IO),
        routines.selectSetsForRoutine(routineId).asFlow().mapToList(Dispatchers.IO),
        ::assemble,
    )

    fun day(dayId: Long): RoutineDay? {
        val section = routines.selectSectionById(dayId).executeAsOneOrNull() ?: return null
        val entries = routines.selectSectionExercises(dayId).executeAsList()
        val sets = entries.flatMap { routines.selectSets(it._id).executeAsList() }
        return assemble(listOf(section), entries, sets).single()
    }

    fun addDay(routineId: Long, name: String): NameSaveResult = transactions.write {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@write NameSaveResult.Rejected(NameProblem.EMPTY)
        routines.insertSection(routineId, trimmed, routines.nextSectionSortOrder(routineId).executeAsOne().toInt())
        NameSaveResult.Saved(routines.lastInsertedId().executeAsOne())
    }

    fun renameDay(dayId: Long, name: String): NameSaveResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return NameSaveResult.Rejected(NameProblem.EMPTY)
        routines.renameSection(trimmed, dayId)
        return NameSaveResult.Saved(dayId)
    }

    /** `sort_order` becomes 0..n-1 in [orderedIds] order. Ids of other routines' days are ignored. */
    fun reorderDays(routineId: Long, orderedIds: List<Long>) = transactions.write {
        val own = routines.selectSections(routineId).executeAsList().map { it._id }.toSet()
        orderedIds.filter { it in own }.forEachIndexed { index, id -> routines.updateSectionSortOrder(index, id) }
    }

    /** Deletes the day; foreign keys remove its exercises and their predefined sets. */
    fun deleteDay(dayId: Long) {
        routines.deleteSection(dayId)
    }

    // Exercises in a day

    fun entry(entryId: Long): RoutineEntry? {
        val row = routines.selectSectionExerciseById(entryId).executeAsOneOrNull() ?: return null
        return row.toEntry(sets(entryId))
    }

    /**
     * Adds [exerciseIds] to day [dayId] in order, after its last exercise, with nothing to populate. An exercise the
     * day already has is skipped, since it appears at most once per day. Returns the new entries' ids.
     */
    fun addExercises(dayId: Long, exerciseIds: List<Long>): List<Long> = transactions.write {
        exerciseIds.distinct().mapNotNull { insertEntry(dayId, it, PopulateSetsType.NONE) }
    }

    /**
     * Add From Workout (Detail §6): the exercises with counted sets on [date], in the day's order, become copy previous
     * workout entries with no predefined sets. Exercises the day already has are skipped. Returns the new entries' ids.
     */
    fun addFromWorkout(dayId: Long, date: LocalDate): List<Long> = transactions.write {
        database.trainingLogQueries.selectDay(date.toString()).executeAsList()
            .map { it.toModel() }
            .filter { it.isCounted }
            .map { it.exerciseId }
            .distinct()
            .mapNotNull { insertEntry(dayId, it, PopulateSetsType.COPY_PREVIOUS_WORKOUT) }
    }

    /** `sort_order` becomes 0..n-1 in [orderedIds] order. Ids of other days' exercises are ignored. */
    fun reorderExercises(dayId: Long, orderedIds: List<Long>) = transactions.write {
        val own = routines.selectSectionExercises(dayId).executeAsList().map { it._id }.toSet()
        orderedIds.filter { it in own }
            .forEachIndexed { index, id -> routines.updateSectionExerciseSortOrder(index, id) }
    }

    /** Move Day: the exercise and its predefined sets go to the end of another day of the same routine (Detail §6). */
    fun moveToDay(entryId: Long, dayId: Long): MoveDayResult = transactions.write {
        val entry = routines.selectSectionExerciseById(entryId).executeAsOneOrNull()
        val from = entry?.let { routines.selectSectionById(it.routine_section_id).executeAsOneOrNull() }
        val to = routines.selectSectionById(dayId).executeAsOneOrNull()
        when {
            entry == null || from == null || to == null || from.routine_id != to.routine_id -> MoveDayResult.NotFound
            routines.countExerciseInSection(dayId, entry.exercise_id).executeAsOne() > 0 ->
                MoveDayResult.AlreadyInDay
            else -> {
                val sortOrder = routines.nextSectionExerciseSortOrder(dayId).executeAsOne().toInt()
                routines.moveSectionExercise(sectionId = dayId, sortOrder = sortOrder, id = entryId)
                MoveDayResult.Moved
            }
        }
    }

    /** Removes the exercise from its day; the foreign key removes its predefined sets. */
    fun removeExercise(entryId: Long) {
        routines.deleteSectionExercise(entryId)
    }

    // Predefined sets

    fun sets(entryId: Long): List<RoutineSet> = routines.selectSets(entryId).executeAsList().map { it.toRoutineSet() }

    /**
     * Edit Sets' save (Detail §6): the populate type and, for predefined sets, the sets in order. A draft with the id
     * of one of the entry's sets updates that set in place, so the logs that came from it stay tied to it; drafts
     * without an id are new sets; the entry's other sets are deleted. `sort_order` becomes 0..n-1. Any other populate
     * type keeps no predefined sets. Predefined sets with none at all are refused.
     */
    fun saveSets(entryId: Long, type: PopulateSetsType, drafts: List<RoutineSetDraft>): SetsSaveResult {
        if (type == PopulateSetsType.PREDEFINED_SETS && drafts.isEmpty()) return SetsSaveResult.NoSets
        transactions.write {
            routines.updatePopulateSetsType(type.id, entryId)
            if (type != PopulateSetsType.PREDEFINED_SETS) {
                routines.deleteSetsForSectionExercise(entryId)
                return@write
            }
            val existing = routines.selectSets(entryId).executeAsList().map { it._id }.toSet()
            val kept = drafts.mapNotNull { it.id }.filter { it in existing }.toSet()
            (existing - kept).forEach { routines.deleteSet(it) }
            drafts.forEachIndexed { index, draft ->
                val id = draft.id
                if (id != null && id in kept) {
                    updateSet(id, draft.values, index)
                } else {
                    insertSet(entryId, draft.values, index)
                }
            }
        }
        return SetsSaveResult.Saved
    }

    private fun insertEntry(dayId: Long, exerciseId: Long, type: PopulateSetsType): Long? {
        if (routines.countExerciseInSection(dayId, exerciseId).executeAsOne() > 0) return null
        val sortOrder = routines.nextSectionExerciseSortOrder(dayId).executeAsOne().toInt()
        routines.insertSectionExercise(dayId, exerciseId, sortOrder, type.id)
        return routines.lastInsertedId().executeAsOne()
    }

    private fun insertSet(entryId: Long, values: SetValues, sortOrder: Int) {
        routines.insertSet(
            routine_section_exercise_id = entryId,
            metric_weight = values.metricWeight,
            reps = values.reps,
            sort_order = sortOrder,
            distance = values.distance,
            duration_seconds = values.durationSeconds,
            unit = values.distanceUnit.id,
        )
    }

    private fun updateSet(id: Long, values: SetValues, sortOrder: Int) {
        routines.updateSet(
            metricWeight = values.metricWeight,
            reps = values.reps,
            sortOrder = sortOrder,
            distance = values.distance,
            durationSeconds = values.durationSeconds,
            unit = values.distanceUnit.id,
            id = id,
        )
    }

    private fun assemble(
        sections: List<RoutineSection>,
        entries: List<RoutineSectionExercise>,
        sets: List<RoutineSectionExerciseSet>,
    ): List<RoutineDay> {
        val setsByEntry = sets.groupBy { it.routine_section_exercise_id }
        val entriesBySection = entries.groupBy { it.routine_section_id }
        return sections.map { section ->
            RoutineDay(
                id = section._id,
                routineId = section.routine_id,
                name = section.name,
                sortOrder = section.sort_order,
                exercises = entriesBySection[section._id].orEmpty().map { entry ->
                    entry.toEntry(setsByEntry[entry._id].orEmpty().map { it.toRoutineSet() })
                },
            )
        }
    }

    private fun Routine.toInfo() = RoutineInfo(_id, name, notes)

    private fun RoutineSectionExercise.toEntry(sets: List<RoutineSet>) = RoutineEntry(
        id = _id,
        dayId = routine_section_id,
        exerciseId = exercise_id,
        sortOrder = sort_order,
        populateSetsType = PopulateSetsType.fromId(populate_sets_type),
        sets = sets,
    )
}

/** A predefined set's values; its unit is always a stored distance unit (2–5). */
internal fun RoutineSectionExerciseSet.toRoutineSet() = RoutineSet(
    id = _id,
    values = SetValues(metric_weight, reps, distance, DistanceUnit.fromId(unit), duration_seconds),
    sortOrder = sort_order,
)
