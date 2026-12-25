package app.liftmatrix.android.ui.exercises

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.ExerciseDraft
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.NameProblem
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.exercises.TypeChange
import app.liftmatrix.core.domain.exercises.WeightUnitChange
import app.liftmatrix.core.domain.exercises.WeightUnitChangeMode
import app.liftmatrix.core.domain.exercises.WeightUnitChangePreview
import app.liftmatrix.core.domain.exercises.effectiveUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the edit screen asks before saving a change that rewrites history (Detail §5). */
sealed interface EditPrompt {
    /** *Edit Exercise Type*: the latest logged set as it is, and the type it becomes. */
    data class Type(val example: SetValues?, val unit: WeightUnit, val from: ExerciseType, val to: ExerciseType) :
        EditPrompt

    /** *Change Weight Unit*: one of the two answers must be picked. */
    data class Unit(val preview: WeightUnitChangePreview) : EditPrompt
}

sealed interface EditEvent {
    /** Saved; [another] means Save and New, so the form stays open. */
    data class Saved(val another: Boolean) : EditEvent
}

/** The fields the form compares to decide whether leaving needs the discard prompt. */
private data class Fields(
    val name: String,
    val notes: String,
    val categoryId: Long?,
    val type: ExerciseType,
    val unit: WeightUnitChoice,
)

/**
 * New Exercise / Update Exercise (Detail §5). Validation: trimmed non-empty unique name, a category and a type. On an
 * exercise with history, a type change asks first and a weight unit change asks *Convert Existing Values* or *Just
 * Change Unit*; then name, type and unit are saved in one transaction.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList", "TooManyFunctions")
class ExerciseEditViewModel(
    private val exerciseId: Long?,
    initialCategoryId: Long?,
    initialName: String?,
    private val exercises: ExerciseRepository,
    private val categoryRepository: CategoryRepository,
    private val trainingLog: TrainingLogRepository,
    private val typeChange: TypeChange,
    private val unitChange: WeightUnitChange,
    private val transactions: Transactions,
    private val preferences: PreferenceStore,
) : ViewModel() {
    val isNew: Boolean = exerciseId == null
    val name = TextFieldState(initialName.orEmpty())
    val notes = TextFieldState()
    var categoryId by mutableStateOf(initialCategoryId)
    var type by mutableStateOf(ExerciseType.WEIGHT_AND_REPS)
    var weightUnit by mutableStateOf(WeightUnitChoice.DEFAULT)
    var nameProblem by mutableStateOf<NameProblem?>(null)
        private set
    var categoryMissing by mutableStateOf(false)
        private set
    var prompt by mutableStateOf<EditPrompt?>(null)
        private set
    var loaded by mutableStateOf(isNew)
        private set

    private var original = current()
    private var typeConfirmed = false
    private var unitMode: WeightUnitChangeMode? = null
    private val eventChannel = Channel<EditEvent>(Channel.BUFFERED)
    val events: Flow<EditEvent> = eventChannel.receiveAsFlow()

    val categories: StateFlow<List<CategoryInfo>> = preferences.observe(PrefKeys.CATEGORY_SORT_ORDER)
        .flatMapLatest { categoryRepository.observeAll(CategorySortOrder.valueOf(it)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val unitSystem: StateFlow<UnitSystem> = preferences.observe(PrefKeys.UNIT_SYSTEM)
        .map { UnitSystem.valueOf(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UnitSystem.METRIC)

    init {
        if (exerciseId != null) {
            viewModelScope.launch {
                val info = withContext(Dispatchers.IO) { exercises.byId(exerciseId) } ?: return@launch
                name.setTextAndPlaceCursorAtEnd(info.name)
                notes.setTextAndPlaceCursorAtEnd(info.notes.orEmpty())
                categoryId = info.categoryId
                type = info.type
                weightUnit = info.weightUnit
                original = current()
                loaded = true
            }
        }
    }

    val hasChanges: Boolean get() = current() != original

    fun save(another: Boolean = false) {
        typeConfirmed = false
        unitMode = null
        proceed(another)
    }

    fun confirmType() {
        typeConfirmed = true
        prompt = null
        proceed(another = false)
    }

    fun confirmUnit(mode: WeightUnitChangeMode) {
        unitMode = mode
        prompt = null
        proceed(another = false)
    }

    fun dismissPrompt() {
        prompt = null
    }

    suspend fun createCategory(name: String, colour: Int): NameSaveResult =
        withContext(Dispatchers.IO) { categoryRepository.create(name, colour) }

    suspend fun defaultCategoryColour(): Int = withContext(Dispatchers.IO) { categoryRepository.defaultColour() }

    /** Validates, asks what has to be asked, then saves. Each answer calls back in here. */
    private fun proceed(another: Boolean) {
        viewModelScope.launch {
            val category = categoryId
            categoryMissing = category == null
            nameProblem = withContext(Dispatchers.IO) { exercises.nameProblem(name.text.toString(), exerciseId) }
            if (nameProblem != null || category == null) return@launch
            val id = exerciseId
            if (id == null) {
                create(category, another)
            } else {
                nextPrompt(id)?.let { prompt = it } ?: update(id, category)
            }
        }
    }

    private suspend fun nextPrompt(id: Long): EditPrompt? = withContext(Dispatchers.IO) {
        val before = exercises.byId(id) ?: return@withContext null
        val system = preferences.observe(PrefKeys.UNIT_SYSTEM).first().let { UnitSystem.valueOf(it) }
        when {
            type != before.type && !typeConfirmed && typeChange.needsConfirmation(id) ->
                EditPrompt.Type(
                    example = trainingLog.firstRealSetOfLatestDay(id)?.values,
                    unit = before.weightUnit.effectiveUnit(system),
                    from = before.type,
                    to = type,
                )
            unitMode == null -> unitChange.preview(id, weightUnit, type, system)?.let { EditPrompt.Unit(it) }
            else -> null
        }
    }

    private suspend fun create(category: Long, another: Boolean) {
        val draft = ExerciseDraft(name.text.toString(), category, type, weightUnit, notes.text.toString())
        when (val result = withContext(Dispatchers.IO) { exercises.create(draft) }) {
            is NameSaveResult.Rejected -> nameProblem = result.problem
            is NameSaveResult.Saved -> {
                if (another) {
                    // Save and New keeps category, type and unit (Detail §5).
                    name.clearText()
                    notes.clearText()
                }
                original = current()
                eventChannel.send(EditEvent.Saved(another))
            }
        }
    }

    private suspend fun update(id: Long, category: Long) {
        val system = unitSystem.value
        val result = withContext(Dispatchers.IO) {
            transactions.write {
                val saved = exercises.update(id, name.text.toString(), category, notes.text.toString())
                if (saved is NameSaveResult.Saved) {
                    typeChange.apply(id, type)
                    unitChange.apply(id, weightUnit, system, unitMode ?: WeightUnitChangeMode.CONVERT_EXISTING_VALUES)
                }
                saved
            }
        }
        when (result) {
            is NameSaveResult.Rejected -> nameProblem = result.problem
            is NameSaveResult.Saved -> {
                original = current()
                eventChannel.send(EditEvent.Saved(another = false))
            }
        }
    }

    private fun current() = Fields(name.text.toString(), notes.text.toString(), categoryId, type, weightUnit)
}
