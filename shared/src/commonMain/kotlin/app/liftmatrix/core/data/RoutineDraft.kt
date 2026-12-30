package app.liftmatrix.core.data

import app.liftmatrix.core.model.PopulateSetsType

/**
 * A routine as edit mode holds it until Done (Detail §6, design "Routines — states"): every change happens here and
 * [RoutineRepository.save] writes them all in one transaction. A null [id] at any level is a new row.
 */
data class RoutineDraft(
    val id: Long? = null,
    val name: String,
    val notes: String? = null,
    val days: List<DayDraft> = emptyList(),
)

data class DayDraft(val id: Long? = null, val name: String, val exercises: List<EntryDraft> = emptyList())

/** One exercise of a day. Only [PopulateSetsType.PREDEFINED_SETS] keeps [sets], and it needs at least one. */
data class EntryDraft(
    val id: Long? = null,
    val exerciseId: Long,
    val populateSetsType: PopulateSetsType = PopulateSetsType.NONE,
    val sets: List<RoutineSetDraft> = emptyList(),
)

/** A row on the routine list: its name and how many days and exercises it has (design "Routines — states"). */
data class RoutineSummary(val id: Long, val name: String, val days: Long, val exercises: Long)

internal fun RoutineDay.toDraft() = DayDraft(
    id = id,
    name = name,
    exercises = exercises.map { entry ->
        EntryDraft(
            id = entry.id,
            exerciseId = entry.exerciseId,
            populateSetsType = entry.populateSetsType,
            sets = entry.sets.map { RoutineSetDraft(it.id, it.values) },
        )
    },
)

/** Checks the rules a draft must meet before anything is written (Detail §6). */
internal fun RoutineDraft.requireValid() {
    require(days.all { it.name.isNotBlank() }) { "Every day needs a name" }
    require(days.all { day -> day.exercises.map { it.exerciseId }.let { it.size == it.toSet().size } }) {
        "An exercise appears at most once per day"
    }
    val emptyPredefined = days.flatMap { it.exercises }
        .any { it.populateSetsType == PopulateSetsType.PREDEFINED_SETS && it.sets.isEmpty() }
    require(!emptyPredefined) {
        "Use predefined sets needs at least one set"
    }
}

/**
 * The `sort_order`s for [draftIds] (null = new to this parent), given the rows the parent holds now in order
 * ([storedIds]) and their [storedOrders]. When the rows that stay keep their order and new ones only follow them, the
 * rows keep their values and each new one gets MAX + 1; anything else is a reorder, which rewrites 0..n-1 (Detail §6).
 */
internal fun sortOrders(storedIds: List<Long>, storedOrders: Map<Long, Int>, draftIds: List<Long?>): List<Int> {
    val stays = draftIds.filterNotNull().filter { it in storedOrders }
    val firstNew = draftIds.indexOfFirst { it == null || it !in storedOrders }
    val onlyAppended = firstNew == -1 || draftIds.drop(firstNew).none { it != null && it in storedOrders }
    val sameOrder = stays == storedIds.filter { it in stays.toSet() }
    if (!onlyAppended || !sameOrder) return draftIds.indices.toList()
    var next = stays.maxOfOrNull { storedOrders.getValue(it) } ?: 0
    return draftIds.map { id -> if (id != null && id in storedOrders) storedOrders.getValue(id) else ++next }
}
