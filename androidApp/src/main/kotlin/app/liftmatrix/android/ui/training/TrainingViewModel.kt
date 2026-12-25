package app.liftmatrix.android.ui.training

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.components.SetForm
import app.liftmatrix.android.ui.components.clearFields
import app.liftmatrix.android.ui.components.fill
import app.liftmatrix.android.ui.components.values
import app.liftmatrix.android.ui.format.resolve
import app.liftmatrix.android.ui.format.weightIn
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.logging.NextExercise
import app.liftmatrix.core.domain.logging.Ordering
import app.liftmatrix.core.domain.logging.SaveKind
import app.liftmatrix.core.domain.logging.SaveResult
import app.liftmatrix.core.domain.logging.SetLifecycle
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.domain.timers.RestTimerState
import app.liftmatrix.core.domain.timers.StartedBy
import app.liftmatrix.core.domain.timers.WorkoutTimer
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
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

/** An exercise's category in the workout sheet: its shown name and stored colour. */
data class SheetCategory(val name: String, val colour: Int)

/** One-off things the screen reacts to. */
sealed interface TrainingEvent {
    data class Saved(val setId: Long, val updated: Boolean) : TrainingEvent
    data object Refused : TrainingEvent
    data class OfferNext(val exerciseId: Long) : TrainingEvent
    data class Copied(val date: LocalDate) : TrainingEvent
}

/**
 * The training screen for one exercise on the global current date (Detail §4.1, §4.2): the Track form, the day's
 * sets, the exercise's history, the day's exercises for the workout bar, and the rest timer (Detail §4.5). Writes run
 * off the main thread.
 *
 * The timers' automatic rules run here, after the write they follow (Detail §4.2, §4.5, §4.6): a save that logs a
 * set starts the rest timer when `rest_timer_auto_start` is on or the set was planned with `timer_auto_start`, and
 * may auto-start the workout timer; ticking a set complete or not may auto-stop it.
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
    private val preferences: PreferenceStore,
    private val restTimer: RestTimer,
    private val workoutTimer: WorkoutTimer,
    categories: CategoryRepository,
) : ViewModel(), SetForm {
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

    /** Every category by id, for the workout sheet's category line. */
    private val allCategories: StateFlow<Map<Long, CategoryInfo>> =
        categories.observeAll(CategorySortOrder.ALPHABETICAL)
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

    private val daySetsLoaded = MutableStateFlow(false)
    private val formFilled = MutableStateFlow(false)

    /** This exercise's sets on the current date, in order. */
    val daySets: StateFlow<List<LoggedSet>> = date.flatMapLatest { trainingLog.observeExerciseDay(exerciseId, it) }
        .onEach { daySetsLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The screen has what it opens with: the exercise, its sets on the date and the filled fields (T181). */
    val opened: StateFlow<Boolean> = combine(exercise, daySetsLoaded, formFilled) { exercise, sets, filled ->
        exercise != null && sets && filled
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Every set on the current date: the workout bar and sheet, and the Next Exercise prompt. */
    val allDaySets: StateFlow<List<LoggedSet>> = date.flatMapLatest { trainingLog.observeDay(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dayComments: StateFlow<Map<Long, String>> = date.flatMapLatest { comments.observeSetCommentsOnDate(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val history: StateFlow<List<LoggedSet>> = trainingLog.observeExerciseHistory(exerciseId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val historyComments: StateFlow<Map<Long, String>> = comments.observeSetCommentsForExercise(exerciseId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** The one rest timer, whichever exercise started it: the app bar shows its countdown on every exercise. */
    val restTimerState: StateFlow<RestTimerState> = restTimer.state

    private val eventChannel = Channel<TrainingEvent>(Channel.BUFFERED)
    val events: Flow<TrainingEvent> = eventChannel.receiveAsFlow()

    // Track form (Detail §4.2). Text is what the user typed, in the exercise's display unit and the locale's format.
    override val weight = TextFieldState()
    override val reps = TextFieldState()
    override val distance = TextFieldState()
    override val hours = TextFieldState()
    override val minutes = TextFieldState()
    override val seconds = TextFieldState()
    override var distanceUnit by mutableStateOf(DistanceUnit.DEFAULT)

    /** The set loaded for Update / Delete, or null for Save / Clear. */
    var selectedSetId by mutableStateOf<Long?>(null)
        private set

    init {
        viewModelScope.launch {
            exercise.filterNotNull().first()
            date.collect {
                refill(allowAutoSelect = true)
                formFilled.value = true
            }
        }
    }

    /** The exercise notes dialog's save (Detail §4.7). */
    fun saveNotes(notes: String?, increment: Double, defaultRestTime: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            exercises.updateNotesDetails(exerciseId, notes, increment, defaultRestTime)
        }
    }

    /** The rest timer dialog's starting duration: the exercise's default rest time, else the global one. */
    suspend fun restDefaultSeconds(): Int = withContext(Dispatchers.IO) { restTimer.defaultSeconds(exerciseId) }

    /** Start from the rest timer dialog; with no default of the exercise's own it becomes the global default. */
    fun startRest(seconds: Int) {
        viewModelScope.launch(Dispatchers.IO) { restTimer.start(exerciseId, seconds, StartedBy.USER) }
    }

    /** Stop from the dialog: silent, like Cancel. Starting again from the seconds shown is the pause (Detail §4.5). */
    fun stopRest() = restTimer.cancel()

    /** Today's date, for date titles. */
    fun today(): LocalDate = currentDay.today()

    fun exerciseName(id: Long): String =
        allExercises.value[id]?.let { names.exerciseName(it.name, it.builtinKey) }.orEmpty()

    /** An exercise's category as the workout sheet shows it: its name and stored colour, or null if unknown. */
    fun exerciseCategory(id: Long): SheetCategory? =
        allExercises.value[id]?.let { allCategories.value[it.categoryId] }
            ?.let { SheetCategory(names.categoryName(it.name, it.builtinKey), it.colour) }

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
        val selectedWasPlanned = selected != null && daySets.value.any { it.id == selected && it.isPending }
        val day = date.value
        viewModelScope.launch {
            // Not cancellable: leaving the screen right after Save still saves and still runs the timers' rules.
            val result = withContext(Dispatchers.IO + NonCancellable) {
                lifecycle.save(
                    exerciseId = exercise.id,
                    type = exercise.type,
                    date = day,
                    values = values,
                    selectedSetId = selected,
                    markSetsComplete = settings.value.markSetsComplete,
                ).also { if (it is SaveResult.Saved) runTimersAfterSave(it, day, selectedWasPlanned) }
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

    fun deleteSelected() {
        val id = selectedSetId ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { lifecycle.delete(id) }
            refill(allowAutoSelect = true)
        }
    }

    fun setComplete(set: LoggedSet, complete: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO + NonCancellable) {
                trainingLog.setComplete(set.id, complete)
                workoutTimer.afterCompletionChanged(set.date)
            }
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

    /**
     * After a save (Detail §4.2). The rest timer starts automatically only when the save logged a set: a new one, a
     * placeholder or planned set filled in, or a planned set selected and updated. Editing a set already logged never
     * starts it. It starts with the exercise's default duration and is ignored while a rest runs. The workout timer's
     * auto-start rule decides for itself whether this was the day's first set.
     */
    private suspend fun runTimersAfterSave(saved: SaveResult.Saved, day: LocalDate, selectedWasPlanned: Boolean) {
        val logged = saved.kind != SaveKind.UPDATED_SELECTED || selectedWasPlanned
        if (logged && (saved.timerAutoStart || preferences.get(PrefKeys.REST_TIMER_AUTO_START))) {
            restTimer.start(exerciseId, restTimer.defaultSeconds(exerciseId), StartedBy.AUTOMATIC)
        }
        workoutTimer.afterSave(day, setOf(saved.setId))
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
        fill(values, exercise.weightUnit, numbers)
    }

    private fun formValues(exercise: TrainingExercise): SetValues = values(exercise.weightUnit, numbers)
}
