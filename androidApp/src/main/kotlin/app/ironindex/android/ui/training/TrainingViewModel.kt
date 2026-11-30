package app.ironindex.android.ui.training

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.format.resolve
import app.ironindex.android.ui.format.weightIn
import app.ironindex.core.data.CommentRepository
import app.ironindex.core.data.ExerciseInfo
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.data.TrainingLogRepository
import app.ironindex.core.domain.logging.NextExercise
import app.ironindex.core.domain.logging.Ordering
import app.ironindex.core.domain.logging.SaveKind
import app.ironindex.core.domain.logging.SaveResult
import app.ironindex.core.domain.logging.SetLifecycle
import app.ironindex.core.domain.units.Units
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.LoggedSet
import app.ironindex.core.model.SetValues
import app.ironindex.core.model.WeightUnit
import app.ironindex.core.platform.NameResolver
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.UnitSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Logging preferences the training screen follows (Detail §4.2, §14). */
data class TrackSettings(
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val markSetsComplete: Boolean = false,
    val autoSelectNextSet: Boolean = false,
    val keepScreenOn: Boolean = false,
    val defaultIncrement: Double? = null,
)

/** The exercise as the training screen shows it. */
data class TrainingExercise(
    val id: Long,
    val name: String,
    val type: ExerciseType,
    val weightUnit: WeightUnit,
    val weightIncrement: Double,
    /** The exercise's own increment, or false when [weightIncrement] is the global default. */
    val ownIncrement: Boolean = false,
    val notes: String? = null,
    val defaultRestTime: Int? = null,
)

/** One-off things the screen reacts to. */
sealed interface TrainingEvent {
    data class Saved(val setId: Long, val updated: Boolean) : TrainingEvent
    data object Refused : TrainingEvent
    data class OfferNext(val exerciseId: Long) : TrainingEvent
    data class Copied(val date: LocalDate) : TrainingEvent
}

/**
 * The training screen for one exercise on the global current date (Detail §4.1, §4.2): the Track form, the day's
 * sets, the exercise's history, and the day's exercises for the workout bar. Writes run off the main thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList", "TooManyFunctions")
class TrainingViewModel(
    private val exerciseId: Long,
    private val currentDay: CurrentDay,
    private val exercises: ExerciseRepository,
    private val trainingLog: TrainingLogRepository,
    private val comments: CommentRepository,
    private val lifecycle: SetLifecycle,
    private val ordering: Ordering,
    private val names: NameResolver,
    val numbers: NumberFormatter,
    preferences: PreferenceStore,
) : ViewModel() {
    val date: StateFlow<LocalDate> = currentDay.date

    val settings: StateFlow<TrackSettings> = combine(
        preferences.observe(PrefKeys.UNIT_SYSTEM),
        preferences.observe(PrefKeys.MARK_SETS_COMPLETE),
        preferences.observe(PrefKeys.AUTO_SELECT_NEXT_SET),
        preferences.observe(PrefKeys.KEEP_SCREEN_ON),
        preferences.observe(PrefKeys.WEIGHT_INCREMENT),
    ) { units, mark, auto, keep, increment ->
        TrackSettings(UnitSystem.valueOf(units), mark, auto, keep, increment)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TrackSettings())

    /** `estimated_1rm_max_reps_to_include`: sets with more reps get no estimated 1RM; 0 is no cap (Detail §12). */
    val oneRepMaxRepsCap: StateFlow<Int> = preferences.observe(PrefKeys.ESTIMATED_1RM_MAX_REPS_TO_INCLUDE)
        .stateIn(viewModelScope, SharingStarted.Eagerly, PrefKeys.ESTIMATED_1RM_MAX_REPS_TO_INCLUDE.default)

    private val allExercises: StateFlow<Map<Long, ExerciseInfo>> = exercises.observeAll()
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val exercise: StateFlow<TrainingExercise?> = combine(allExercises, settings) { all, s ->
        all[exerciseId]?.let { info ->
            val unit = info.weightUnit.resolve(s.unitSystem)
            TrainingExercise(
                id = info.id,
                name = names.exerciseName(info.name, info.builtinKey),
                type = info.type,
                weightUnit = unit,
                weightIncrement = info.weightIncrement
                    ?: s.defaultIncrement
                    ?: PrefKeys.defaultWeightIncrement(
                        if (unit == WeightUnit.LBS) UnitSystem.IMPERIAL else UnitSystem.METRIC,
                    ),
                ownIncrement = info.weightIncrement != null,
                notes = info.notes,
                defaultRestTime = info.defaultRestTime,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** This exercise's sets on the current date, in order. */
    val daySets: StateFlow<List<LoggedSet>> = date.flatMapLatest { trainingLog.observeExerciseDay(exerciseId, it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Every set on the current date: the workout bar and sheet, and the Next Exercise prompt. */
    val allDaySets: StateFlow<List<LoggedSet>> = date.flatMapLatest { trainingLog.observeDay(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dayComments: StateFlow<Map<Long, String>> = date.flatMapLatest { comments.observeSetCommentsOnDate(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val history: StateFlow<List<LoggedSet>> = trainingLog.observeExerciseHistory(exerciseId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val historyComments: StateFlow<Map<Long, String>> = comments.observeSetCommentsForExercise(exerciseId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val eventChannel = Channel<TrainingEvent>(Channel.BUFFERED)
    val events: Flow<TrainingEvent> = eventChannel.receiveAsFlow()

    // Track form (Detail §4.2). Text is what the user typed, in the exercise's display unit and the locale's format.
    val weight = TextFieldState()
    val reps = TextFieldState()
    val distance = TextFieldState()
    val hours = TextFieldState()
    val minutes = TextFieldState()
    val seconds = TextFieldState()
    var distanceUnit by mutableStateOf(DistanceUnit.DEFAULT)

    /** The set loaded for Update / Delete, or null for Save / Clear. */
    var selectedSetId by mutableStateOf<Long?>(null)
        private set

    init {
        viewModelScope.launch {
            exercise.filterNotNull().first()
            date.collect { refill(allowAutoSelect = true) }
        }
    }

    /** The exercise notes dialog's save (Detail §4.7). */
    fun saveNotes(notes: String?, increment: Double, defaultRestTime: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            exercises.updateNotesDetails(exerciseId, notes, increment, defaultRestTime)
        }
    }

    /** Today's date, for date titles. */
    fun today(): LocalDate = currentDay.today()

    fun exerciseName(id: Long): String =
        allExercises.value[id]?.let { names.exerciseName(it.name, it.builtinKey) }.orEmpty()

    /** Tap a set: load it for editing; tap it again to deselect (Detail §4.2). */
    fun select(set: LoggedSet) {
        if (selectedSetId == set.id) {
            viewModelScope.launch { refill(allowAutoSelect = false) }
        } else {
            selectedSetId = set.id
            fill(set.values)
        }
    }

    /** Save, or Update when a set is selected. */
    fun save() {
        val exercise = exercise.value ?: return
        val values = formValues(exercise)
        val selected = selectedSetId
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                lifecycle.save(
                    exerciseId = exercise.id,
                    type = exercise.type,
                    date = date.value,
                    values = values,
                    selectedSetId = selected,
                    markSetsComplete = settings.value.markSetsComplete,
                )
            }
            when (result) {
                SaveResult.Refused -> eventChannel.send(TrainingEvent.Refused)
                is SaveResult.Saved -> {
                    eventChannel.send(TrainingEvent.Saved(result.setId, result.kind == SaveKind.UPDATED_SELECTED))
                    refill(allowAutoSelect = true)
                    offerNextIfDone()
                }
            }
        }
    }

    /** Clear empties the fields; with a set selected it is Delete (confirmed by the screen). */
    fun clear() {
        selectedSetId = null
        clearFields()
    }

    private fun clearFields() {
        listOf(weight, reps, distance, hours, minutes, seconds).forEach { it.setTextAndPlaceCursorAtEnd("") }
    }

    fun deleteSelected() {
        val id = selectedSetId ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { lifecycle.delete(id) }
            refill(allowAutoSelect = true)
        }
    }

    fun setComplete(set: LoggedSet, complete: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { trainingLog.setComplete(set.id, complete) }
            if (complete) offerNextIfDone()
        }
    }

    fun reorderSets(order: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) { ordering.reorderSets(exerciseId, date.value, order) }
    }

    fun saveComment(setId: Long, text: String) {
        viewModelScope.launch(Dispatchers.IO) { comments.saveSetComment(setId, text) }
    }

    fun deleteComment(setId: Long) {
        viewModelScope.launch(Dispatchers.IO) { comments.deleteSetComment(setId) }
    }

    /** History: Edit set(s) goes to that date's Track tab, optionally with one set loaded (Detail §5). */
    fun editOn(date: LocalDate, set: LoggedSet? = null) {
        currentDay.set(date)
        if (set != null) {
            viewModelScope.launch {
                daySets.first { sets -> sets.any { it.id == set.id } }
                selectedSetId = set.id
                fill(set.values)
            }
        }
    }

    /** History: Copy set(s) adds planned sets on the date being logged (Detail §5). */
    fun copyToCurrentDate(sets: List<LoggedSet>) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { lifecycle.copyAsPending(sets.map { it.id }, date.value) }
            eventChannel.send(TrainingEvent.Copied(date.value))
        }
    }

    /** Prefill (Detail §4.2), then with Auto-Select Next Set the first planned set is loaded for Update. */
    private suspend fun refill(allowAutoSelect: Boolean) {
        val day = date.value
        val (values, firstPending) = withContext(Dispatchers.IO) {
            val pending = trainingLog.exerciseDaySets(exerciseId, day).firstOrNull { it.isPending }
            lifecycle.prefill(exerciseId, day) to pending
        }
        selectedSetId = if (allowAutoSelect && settings.value.autoSelectNextSet) firstPending?.id else null
        if (values == null) clearFields() else fill(values)
    }

    private suspend fun offerNextIfDone() {
        val markComplete = settings.value.markSetsComplete
        if (!markComplete && !settings.value.autoSelectNextSet) return
        val day = withContext(Dispatchers.IO) { trainingLog.daySets(date.value) }
        val mine = day.filter { it.exerciseId == exerciseId }
        if (!NextExercise.isDone(mine, markComplete)) return
        NextExercise.next(day, exerciseId, markComplete)?.let { eventChannel.send(TrainingEvent.OfferNext(it)) }
    }

    private fun fill(values: SetValues) {
        val exercise = exercise.value ?: return
        val typed = Units.roundForStorage(weightIn(values.metricWeight, exercise.weightUnit))
        weight.setTextAndPlaceCursorAtEnd(if (values.metricWeight > 0.0) numbers.format(typed) else "")
        reps.setTextAndPlaceCursorAtEnd(if (values.reps > 0) values.reps.toString() else "")
        distance.setTextAndPlaceCursorAtEnd(if (values.distance > 0.0) numbers.format(values.distance) else "")
        distanceUnit = values.distanceUnit
        val total = values.durationSeconds
        hours.setTextAndPlaceCursorAtEnd(if (total >= SECONDS_PER_HOUR) (total / SECONDS_PER_HOUR).toString() else "")
        val minutePart = (total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toString()
        val secondPart = (total % SECONDS_PER_MINUTE).toString().padStart(2, '0')
        minutes.setTextAndPlaceCursorAtEnd(if (total > 0) minutePart else "")
        seconds.setTextAndPlaceCursorAtEnd(if (total > 0) secondPart else "")
    }

    /**
     * The form as stored values. A weight typed in pounds is converted exactly (it reads back as typed, US1 scenario
     * 3); one typed in kilograms is kept to 2 decimals.
     */
    private fun formValues(exercise: TrainingExercise): SetValues {
        fun number(state: TextFieldState) = numbers.parse(state.text.toString()) ?: 0.0
        val typedWeight = number(weight)
        val kg = if (exercise.weightUnit == WeightUnit.LBS) {
            Units.lbsToKg(typedWeight)
        } else {
            Units.roundForStorage(typedWeight)
        }
        val time = number(hours).toLong() * SECONDS_PER_HOUR +
            number(minutes).toLong() * SECONDS_PER_MINUTE +
            number(seconds).toLong()
        return SetValues(
            metricWeight = kg,
            reps = number(reps).toInt(),
            distance = Units.roundForStorage(number(distance)),
            distanceUnit = distanceUnit,
            durationSeconds = time,
        )
    }

    private companion object {
        const val SECONDS_PER_MINUTE = 60L
        const val SECONDS_PER_HOUR = 3_600L
    }
}
