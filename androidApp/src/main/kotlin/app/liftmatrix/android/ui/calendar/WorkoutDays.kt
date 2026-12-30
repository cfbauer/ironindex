package app.liftmatrix.android.ui.calendar

import app.liftmatrix.android.ui.format.resolve
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.data.WorkoutTimes
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDate

/** One exercise's sets on a day, as the calendar shows them. */
data class DayExercise(
    val exerciseId: Long,
    val name: String,
    val type: ExerciseType,
    val weightUnit: WeightUnit,
    val category: CategoryInfo?,
    val sets: List<LoggedSet>,
) {
    /** Sets that count (FR-061): what "4 sets" means in the workout panel. */
    val countedSets: List<LoggedSet> get() = sets.filter { it.isCounted }
}

/** Everything one date holds: its exercises in position order, workout comment and time, and set comments. */
data class WorkoutDay(
    val date: LocalDate,
    val exercises: List<DayExercise>,
    val comment: String?,
    val time: WorkoutTimes?,
    val setComments: Map<Long, String>,
) {
    val isEmpty: Boolean get() = exercises.isEmpty() && comment == null && time == null
}

/** Exercises, categories (in the chosen order) and the unit system: what every day needs to be shown. */
data class DayReference(
    val exercises: Map<Long, ExerciseInfo> = emptyMap(),
    val categories: List<CategoryInfo> = emptyList(),
    val unitSystem: UnitSystem = UnitSystem.METRIC,
) {
    val categoriesById: Map<Long, CategoryInfo> = categories.associateBy { it.id }
}

/**
 * Loads days for the calendar's workout panel, list view and workout detail (Detail §7, §7.1). The exercise and
 * category lists are shared across every day being shown, so a long list costs one query per day, not three.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // Provided by dependency injection.
class WorkoutDays(
    private val trainingLog: TrainingLogRepository,
    exercises: ExerciseRepository,
    categories: CategoryRepository,
    private val comments: CommentRepository,
    private val times: WorkoutTimeRepository,
    preferences: PreferenceStore,
    scope: CoroutineScope,
) {
    val reference: StateFlow<DayReference> = combine(
        exercises.observeAll(),
        preferences.observe(PrefKeys.CATEGORY_SORT_ORDER)
            .flatMapLatest { categories.observeAll(CategorySortOrder.valueOf(it)) },
        preferences.observe(PrefKeys.UNIT_SYSTEM),
    ) { all, ordered, units -> DayReference(all.associateBy { it.id }, ordered, UnitSystem.valueOf(units)) }
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DayReference())

    fun observe(date: LocalDate): Flow<WorkoutDay> = combine(
        trainingLog.observeDay(date),
        comments.observeSetCommentsOnDate(date),
        comments.observeWorkoutComment(date),
        times.observe(date),
        reference,
    ) { sets, setComments, comment, time, ref ->
        val exercises = sets.groupBy { it.exerciseId }.mapNotNull { (exerciseId, exerciseSets) ->
            val exercise = ref.exercises[exerciseId] ?: return@mapNotNull null
            DayExercise(
                exerciseId = exerciseId,
                name = exercise.displayName,
                type = exercise.type,
                weightUnit = exercise.weightUnit.resolve(ref.unitSystem),
                category = ref.categoriesById[exercise.categoryId],
                sets = exerciseSets,
            )
        }
        WorkoutDay(date, exercises, comment, time, setComments)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
