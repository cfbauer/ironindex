package app.ironindex.android.ui.routines

import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.android.R
import app.ironindex.android.ui.format.resolve
import app.ironindex.core.data.CategoryRepository
import app.ironindex.core.data.DayDraft
import app.ironindex.core.data.EntryDraft
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.data.NameProblem
import app.ironindex.core.data.NameSaveResult
import app.ironindex.core.data.RoutineDraft
import app.ironindex.core.data.RoutineRepository
import app.ironindex.core.data.RoutineSetDraft
import app.ironindex.core.data.TrainingLogRepository
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.model.WeightUnit
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.CategorySortOrder
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.UnitSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** A routine exercise while edit mode holds it. Only predefined sets keep [sets]. */
data class EditEntry(
    val key: Long,
    val id: Long?,
    val exerciseId: Long,
    val type: PopulateSetsType,
    val sets: List<EditSet>,
)

/** A day while edit mode holds it. */
data class EditDay(val key: Long, val id: Long?, val name: String, val exercises: List<EditEntry>)

sealed interface EditEvent {
    /** Done saved the routine. */
    data object Saved : EditEvent

    /** The routine was deleted from the routine menu. */
    data object Deleted : EditEvent

    data class Message(@StringRes val text: Int, val argument: String? = null) : EditEvent
}

/**
 * Edit mode (Detail §6, design "Routines — states"). Every change is made to a copy of the routine; Done saves them all
 * in one transaction and ✕ discards them. A null [routineId] is a new routine. Edit sets ([editor]) changes one
 * exercise of the copy. Copy and Delete in the routine menu act on the routine as last saved.
 */
@Suppress("TooManyFunctions", "LongParameterList") // One function per edit the screen offers; Koin-built.
class RoutineEditViewModel(
    private val routineId: Long?,
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    categories: CategoryRepository,
    private val trainingLog: TrainingLogRepository,
    preferences: PreferenceStore,
    private val numbers: NumberFormatter,
) : ViewModel() {
    val isNew: Boolean get() = routineId == null

    val name = TextFieldState()
    val notes = TextFieldState()

    var days by mutableStateOf<List<EditDay>>(emptyList())
        private set
    var loaded by mutableStateOf(routineId == null)
        private set
    var nameProblem by mutableStateOf<NameProblem?>(null)
        private set

    /** Edit sets, while it is open. */
    var editor by mutableStateOf<SetsEditor?>(null)
        private set

    private var original = RoutineDraft(id = routineId, name = "")
    private var lastKey = 0L

    /** The day an exercise is being picked for (Add exercise) or a workout is being picked for (Add from workout). */
    private var addingTo: Long? = null

    val labels: StateFlow<Map<Long, ExerciseLabel>> = combine(
        exercises.observeAll(),
        categories.observeAll(CategorySortOrder.ALPHABETICAL),
    ) { exerciseList, categoryList -> exerciseLabels(exerciseList, categoryList) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val formats: StateFlow<Map<Long, ExerciseFormat>> = combine(
        exercises.observeAll(),
        preferences.observe(PrefKeys.UNIT_SYSTEM),
        preferences.observe(PrefKeys.WEIGHT_INCREMENT),
    ) { exerciseList, units, increment ->
        val unitSystem = UnitSystem.valueOf(units)
        exerciseList.associate { info ->
            val unit = info.weightUnit.resolve(unitSystem)
            val step = info.weightIncrement ?: increment ?: PrefKeys.defaultWeightIncrement(
                if (unit == WeightUnit.LBS) UnitSystem.IMPERIAL else UnitSystem.METRIC,
            )
            info.id to ExerciseFormat(info.type, unit, step)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val eventChannel = Channel<EditEvent>(Channel.BUFFERED)
    val events: Flow<EditEvent> = eventChannel.receiveAsFlow()

    init {
        if (routineId != null) {
            viewModelScope.launch {
                val draft = withContext(Dispatchers.IO) { routines.draft(routineId) } ?: return@launch
                original = draft
                name.setTextAndPlaceCursorAtEnd(draft.name)
                notes.setTextAndPlaceCursorAtEnd(draft.notes.orEmpty())
                days = draft.days.map { day ->
                    EditDay(
                        key = newKey(),
                        id = day.id,
                        name = day.name,
                        exercises = day.exercises.map { entry ->
                            EditEntry(
                                key = newKey(),
                                id = entry.id,
                                exerciseId = entry.exerciseId,
                                type = entry.populateSetsType,
                                sets = entry.sets.map { EditSet(newKey(), it.id, it.values) },
                            )
                        },
                    )
                }
                loaded = true
            }
        }
    }

    /** Anything differs from the routine as last saved (for a new routine: anything at all was entered). */
    val hasChanges: Boolean get() = loaded && draft() != original.normalised()

    fun clearNameProblem() {
        nameProblem = null
    }

    // Days

    fun suggestedDayName(): Int = days.size + 1

    fun addDay(dayName: String): NameProblem? {
        val trimmed = dayName.trim()
        if (trimmed.isEmpty()) return NameProblem.EMPTY
        days = days + EditDay(newKey(), null, trimmed, emptyList())
        return null
    }

    fun renameDay(key: Long, dayName: String): NameProblem? {
        val trimmed = dayName.trim()
        if (trimmed.isEmpty()) return NameProblem.EMPTY
        updateDay(key) { it.copy(name = trimmed) }
        return null
    }

    fun deleteDay(key: Long) {
        days = days.filterNot { it.key == key }
    }

    fun moveDay(key: Long, delta: Int) {
        val from = days.indexOfFirst { it.key == key }
        val to = from + delta
        if (from < 0 || to !in days.indices) return
        days = days.toMutableList().apply { add(to, removeAt(from)) }
    }

    // Exercises

    fun startAdding(dayKey: Long) {
        addingTo = dayKey
    }

    /** The exercise picker's answer for the day Add exercise was tapped on. */
    fun exercisePicked(exerciseId: Long) {
        val day = days.firstOrNull { it.key == addingTo } ?: return
        addingTo = null
        if (day.exercises.any { it.exerciseId == exerciseId }) {
            send(EditEvent.Message(R.string.routine_already_in_day, labels.value[exerciseId]?.name))
        } else {
            updateDay(day.key) { it.copy(exercises = it.exercises + newEntry(exerciseId, PopulateSetsType.NONE)) }
        }
    }

    /**
     * The calendar's answer for Add from workout: the exercises with counted sets on [date], in the day's order,
     * become copy previous workout entries; exercises the day already has are skipped (Detail §6).
     */
    fun workoutPicked(date: LocalDate) {
        val dayKey = addingTo ?: return
        addingTo = null
        viewModelScope.launch {
            val picked = withContext(Dispatchers.IO) {
                trainingLog.daySets(date).filter { it.isCounted }.map { it.exerciseId }.distinct()
            }
            val day = days.firstOrNull { it.key == dayKey } ?: return@launch
            val fresh = picked.filter { id -> day.exercises.none { it.exerciseId == id } }
            if (fresh.isEmpty()) {
                send(EditEvent.Message(R.string.routine_nothing_to_add))
                return@launch
            }
            updateDay(dayKey) { current ->
                val added = fresh.map { newEntry(it, PopulateSetsType.COPY_PREVIOUS_WORKOUT) }
                current.copy(exercises = current.exercises + added)
            }
        }
    }

    fun removeEntry(dayKey: Long, entryKey: Long) {
        updateDay(dayKey) { day -> day.copy(exercises = day.exercises.filterNot { it.key == entryKey }) }
    }

    /** Drag or Move up / Move down within a day. */
    fun moveEntry(dayKey: Long, from: Int, to: Int) {
        updateDay(dayKey) { day ->
            if (from !in day.exercises.indices || to !in day.exercises.indices) {
                day
            } else {
                day.copy(exercises = day.exercises.toMutableList().apply { add(to, removeAt(from)) })
            }
        }
    }

    fun moveEntryBy(dayKey: Long, entryKey: Long, delta: Int) {
        val day = days.firstOrNull { it.key == dayKey } ?: return
        val from = day.exercises.indexOfFirst { it.key == entryKey }
        moveEntry(dayKey, from, from + delta)
    }

    // Edit sets

    fun openSets(entryKey: Long) {
        val entry = days.flatMap { it.exercises }.firstOrNull { it.key == entryKey } ?: return
        val format = formats.value[entry.exerciseId] ?: ExerciseFormat(ExerciseType.WEIGHT_AND_REPS, WeightUnit.KG, 1.0)
        editor = SetsEditor(entryKey, entry.exerciseId, entry.type, entry.sets, format, numbers, ::newKey)
    }

    fun closeSets() {
        editor = null
    }

    /** Edit sets' Done: keeps its changes in the copy. False (and nothing changes) when predefined sets has none. */
    fun applySets(): Boolean {
        val open = editor?.takeIf { it.check() } ?: return false
        val (type, sets) = open.result()
        updateEntry(open.entryKey) { it.copy(type = type, sets = sets) }
        editor = null
        return true
    }

    /** The days Edit sets' exercise could move to: every other day, each with whether it already has the exercise. */
    fun moveTargets(): List<Pair<EditDay, Boolean>> {
        val open = editor ?: return emptyList()
        return days.filter { day -> day.exercises.none { it.key == open.entryKey } }
            .map { day -> day to day.exercises.any { it.exerciseId == open.exerciseId } }
    }

    /** Move to another day: keeps Edit sets' changes and moves the exercise to the end of [dayKey]. */
    fun moveToDay(dayKey: Long): Boolean {
        val open = editor
        val target = days.firstOrNull { it.key == dayKey }
        val blocked = open == null || target == null || target.exercises.any { it.exerciseId == open.exerciseId }
        if (blocked || !applySets()) return false
        val entry = days.flatMap { it.exercises }.first { it.key == open.entryKey }
        days = days.map { day ->
            when (day.key) {
                dayKey -> day.copy(exercises = day.exercises + entry)
                else -> day.copy(exercises = day.exercises.filterNot { it.key == entry.key })
            }
        }
        send(EditEvent.Message(R.string.routine_moved_to_day, target.name))
        return true
    }

    // Saving

    /** Done: saves every change in one transaction, or shows the name problem. */
    fun done() {
        val draft = draft()
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { routines.save(draft) }) {
                is NameSaveResult.Saved -> send(EditEvent.Saved)
                is NameSaveResult.Rejected -> nameProblem = result.problem
            }
        }
    }

    /** Copies the routine as last saved as [copyName]; a name problem to show, or null when copied. */
    suspend fun copy(copyName: String): NameProblem? {
        val id = routineId ?: return null
        return withContext(Dispatchers.IO) { (routines.copy(id, copyName) as? NameSaveResult.Rejected)?.problem }
    }

    fun delete() {
        val id = routineId ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { routines.delete(id) }
            send(EditEvent.Deleted)
        }
    }

    /** The routine's name as last saved, for the Copy dialog. */
    fun savedName(): String = original.name

    private fun draft() = RoutineDraft(
        id = routineId,
        name = name.text.toString().trim(),
        notes = notes.text.toString().trim().ifEmpty { null },
        days = days.map { day ->
            DayDraft(
                id = day.id,
                name = day.name,
                exercises = day.exercises.map { entry ->
                    EntryDraft(
                        id = entry.id,
                        exerciseId = entry.exerciseId,
                        populateSetsType = entry.type,
                        sets = entry.sets.map { RoutineSetDraft(it.id, it.values) },
                    )
                },
            )
        },
    )

    private fun RoutineDraft.normalised() = copy(name = name.trim(), notes = notes?.trim()?.ifEmpty { null })

    private fun newEntry(exerciseId: Long, type: PopulateSetsType) =
        EditEntry(newKey(), null, exerciseId, type, emptyList())

    private fun updateDay(key: Long, change: (EditDay) -> EditDay) {
        days = days.map { if (it.key == key) change(it) else it }
    }

    private fun updateEntry(key: Long, change: (EditEntry) -> EditEntry) {
        days = days.map { day -> day.copy(exercises = day.exercises.map { if (it.key == key) change(it) else it }) }
    }

    private fun newKey(): Long = ++lastKey

    private fun send(event: EditEvent) {
        viewModelScope.launch { eventChannel.send(event) }
    }
}
