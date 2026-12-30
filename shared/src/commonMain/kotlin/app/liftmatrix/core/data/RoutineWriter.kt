package app.liftmatrix.core.data

import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.db.LiftMatrixDb

/**
 * The routine writes [RoutineRepository] runs inside its transactions: predefined sets, and a whole [RoutineDraft]
 * written over the stored routine. Never opens a transaction itself.
 */
internal class RoutineWriter(private val database: LiftMatrixDb) {
    private val routines get() = database.routineQueries

    /**
     * Writes [draft] over the routine it was read from, or as a new routine when its id is null; returns the routine's
     * id. Removed exercises and days go first, then exercises that moved between days (in an order that never puts an
     * exercise in a day twice), then each day's names, order, populate types and sets, then the new rows. Predefined
     * sets that stay keep their ids, so their logs stay tied to them (Detail §6).
     */
    fun write(draft: RoutineDraft, stored: List<RoutineDay>): Long {
        val routineId = draft.id?.also { routines.updateRoutine(draft.name.trim(), draft.notes.cleaned(), it) }
            ?: run {
                routines.insertRoutine(draft.name.trim(), draft.notes.cleaned())
                routines.lastInsertedId().executeAsOne()
            }
        val keptDays = draft.days.mapNotNull { it.id }.toSet()
        val keptEntries = draft.days.flatMap { it.exercises }.mapNotNull { it.id }.toSet()
        stored.flatMap { it.exercises }.filter { it.id !in keptEntries }
            .forEach { routines.deleteSectionExercise(it.id) }
        stored.filter { it.id !in keptDays }.forEach { routines.deleteSection(it.id) }

        val dayIds = writeDays(routineId, draft.days, stored.filter { it.id in keptDays })
        moveEntries(draft.days, dayIds, stored)
        draft.days.forEachIndexed { index, day -> writeEntries(dayIds[index], day.exercises, stored) }
        return routineId
    }

    /**
     * Edit Sets (Detail §6): the populate type and, for predefined sets, the sets in order. A draft with the id of one
     * of the entry's sets updates that set in place; drafts without an id are new; the entry's other sets are deleted.
     * `sort_order` becomes 0..n-1. Any other populate type keeps no predefined sets.
     */
    fun writeSets(entryId: Long, type: PopulateSetsType, drafts: List<RoutineSetDraft>) {
        routines.updatePopulateSetsType(type.id, entryId)
        if (type != PopulateSetsType.PREDEFINED_SETS) {
            routines.deleteSetsForSectionExercise(entryId)
            return
        }
        val existing = routines.selectSets(entryId).executeAsList().map { it._id }.toSet()
        val kept = drafts.mapNotNull { it.id }.filter { it in existing }.toSet()
        (existing - kept).forEach { routines.deleteSet(it) }
        drafts.forEachIndexed { index, set ->
            val id = set.id
            if (id != null && id in kept) updateSet(id, set.values, index) else insertSet(entryId, set.values, index)
        }
    }

    fun insertSet(entryId: Long, values: SetValues, sortOrder: Int) {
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

    /** Renames and orders the days that stay, inserts the new ones; returns each draft day's id in order. */
    private fun writeDays(routineId: Long, days: List<DayDraft>, staying: List<RoutineDay>): List<Long> {
        val orders = sortOrders(staying.map { it.id }, staying.associate { it.id to it.sortOrder }, days.map { it.id })
        return days.mapIndexed { index, day ->
            val id = day.id
            if (id != null) {
                routines.renameSection(day.name.trim(), id)
                routines.updateSectionSortOrder(orders[index], id)
                id
            } else {
                routines.insertSection(routineId, day.name.trim(), orders[index])
                routines.lastInsertedId().executeAsOne()
            }
        }
    }

    /**
     * Moves each kept exercise whose day changed. A move waits until its new day no longer holds another entry of the
     * same exercise (one that is itself moving out), so the unique pair holds after every statement.
     */
    private fun moveEntries(days: List<DayDraft>, dayIds: List<Long>, stored: List<RoutineDay>) {
        val storedEntries = stored.flatMap { it.exercises }
        val placed = storedEntries.filter { entry -> days.any { day -> day.exercises.any { it.id == entry.id } } }
            .associate { it.id to it.dayId }.toMutableMap()
        val exerciseOf = storedEntries.associate { it.id to it.exerciseId }
        val pending = days.flatMapIndexed { index, day ->
            day.exercises.mapNotNull { it.id }.filter { placed[it] != dayIds[index] }.map { it to dayIds[index] }
        }.toMutableList()
        while (pending.isNotEmpty()) {
            val ready = pending.filter { (entry, day) ->
                placed.none { (other, otherDay) ->
                    other != entry && otherDay == day && exerciseOf[other] == exerciseOf[entry]
                }
            }
            check(ready.isNotEmpty()) { "Exercises can't be moved without putting one in a day twice" }
            ready.forEach { (entry, day) ->
                routines.moveSectionExerciseToSection(sectionId = day, id = entry)
                placed[entry] = day
            }
            pending -= ready.toSet()
        }
    }

    /** Orders, populate types and sets of a day's exercises that stay, then its new exercises. */
    private fun writeEntries(dayId: Long, entries: List<EntryDraft>, stored: List<RoutineDay>) {
        val before = stored.firstOrNull { it.id == dayId }?.exercises.orEmpty()
        val staying = before.filter { entry -> entries.any { it.id == entry.id } }
        val orders = sortOrders(
            staying.map { it.id },
            staying.associate { it.id to it.sortOrder },
            entries.map { entry -> entry.id?.takeIf { id -> staying.any { it.id == id } } },
        )
        entries.forEachIndexed { index, entry ->
            val id = entry.id
            val entryId = if (id != null) {
                routines.updateSectionExerciseSortOrder(orders[index], id)
                id
            } else {
                routines.insertSectionExercise(dayId, entry.exerciseId, orders[index], entry.populateSetsType.id)
                routines.lastInsertedId().executeAsOne()
            }
            writeSets(entryId, entry.populateSetsType, entry.sets)
        }
    }
}
