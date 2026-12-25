package app.liftmatrix.android.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.format.resolve
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.data.WorkoutTimes
import app.liftmatrix.core.domain.logging.DayActions
import app.liftmatrix.core.domain.logging.DaySummary
import app.liftmatrix.core.domain.logging.Ordering
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** One set on Home, with whether it has a comment. */
data class HomeSet(val set: LoggedSet, val hasComment: Boolean, val comment: String?)

/** One exercise card: its display name, unit and every set of the day, in order (Detail §4.1). */
data class ExerciseCard(
    val exerciseId: Long,
    val name: String,
    val type: ExerciseType,
    val weightUnit: WeightUnit,
    val sets: List<HomeSet>,
)

/** Everything Home shows for one date. */
data class HomeDay(val date: LocalDate, val cards: List<ExerciseCard>, val summary: DaySummary) {
    val isEmpty: Boolean get() = cards.isEmpty()
}

/**
 * Home: the day pager around the global current date (Detail §4.1), the day's cards and summary, and the day-summary
 * actions (Detail §14.1). Writes run off the main thread; the cards update from the database flows.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class HomeViewModel(
    private val currentDay: CurrentDay,
    private val trainingLog: TrainingLogRepository,
    private val comments: CommentRepository,
    private val workoutTimes: WorkoutTimeRepository,
    exercises: ExerciseRepository,
    private val names: NameResolver,
    private val ordering: Ordering,
    private val dayActions: DayActions,
    preferences: PreferenceStore,
) : ViewModel() {
    val date: StateFlow<LocalDate> = currentDay.date

    /** The date that sits on the middle page of the 1000-page pager. */
    val anchor: LocalDate = currentDay.today()

    val skipEmptyDates: StateFlow<Boolean> = preferences.observe(PrefKeys.HOME_SCREEN_SKIP_EMPTY_DATES)
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val datesWithData: StateFlow<Set<LocalDate>> = trainingLog.observeDatesWithData()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val unitSystem: StateFlow<UnitSystem> = preferences.observe(PrefKeys.UNIT_SYSTEM)
        .map { UnitSystem.valueOf(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UnitSystem.METRIC)

    private val exerciseById: StateFlow<Map<Long, ExerciseInfo>> = exercises.observeAll()
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun today(): LocalDate = currentDay.today()

    fun setDate(date: LocalDate) = currentDay.set(date)

    fun goToToday() = currentDay.goToToday()

    /** A date's cards and summary, kept current. */
    fun day(date: LocalDate): Flow<HomeDay> = combine(
        trainingLog.observeDay(date),
        comments.observeSetCommentsOnDate(date),
        exerciseById,
        unitSystem,
    ) { sets, setComments, exercisesById, units ->
        val cards = sets.groupBy { it.exerciseId }.mapNotNull { (exerciseId, exerciseSets) ->
            val exercise = exercisesById[exerciseId] ?: return@mapNotNull null
            ExerciseCard(
                exerciseId = exerciseId,
                name = names.exerciseName(exercise.name, exercise.builtinKey),
                type = exercise.type,
                weightUnit = exercise.weightUnit.resolve(units),
                sets = exerciseSets.map { HomeSet(it, it.id in setComments, setComments[it.id]) },
            )
        }
        val summary = DaySummary.of(sets) { id -> exercisesById[id]?.type ?: ExerciseType.WEIGHT_AND_REPS }
        HomeDay(date, cards, summary)
    }

    fun deleteExercises(date: LocalDate, exerciseIds: Set<Long>) = write {
        dayActions.deleteExercisesFromDay(date, exerciseIds)
    }

    fun reorderExercises(date: LocalDate, order: List<Long>) = write { ordering.reorderExercises(date, order) }

    fun replaceExercise(date: LocalDate, fromExerciseId: Long, toExerciseId: Long, setIds: List<Long>) = write {
        val type = exerciseById.value[toExerciseId]?.type ?: return@write
        dayActions.replaceExercise(date, fromExerciseId, toExerciseId, type, setIds)
    }

    fun exerciseName(exerciseId: Long): String? =
        exerciseById.value[exerciseId]?.let { names.exerciseName(it.name, it.builtinKey) }

    suspend fun workoutComment(date: LocalDate): String? = withContext(Dispatchers.IO) { comments.workoutComment(date) }

    fun saveWorkoutComment(date: LocalDate, text: String) = write { comments.saveWorkoutComment(date, text) }

    fun deleteWorkoutComment(date: LocalDate) = write { comments.deleteWorkoutComment(date) }

    suspend fun workoutTimes(date: LocalDate): WorkoutTimes? =
        withContext(Dispatchers.IO) { workoutTimes.forDate(date) }

    private fun write(block: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }
}
