package app.liftmatrix.android.ui.routines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.liftmatrix.android.ui.components.SetFormState
import app.liftmatrix.android.ui.components.fill
import app.liftmatrix.android.ui.components.values
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter

/** A predefined set while edit mode holds it. [key] stays the same while it is edited; [id] is null for a new set. */
data class EditSet(val key: Long, val id: Long?, val values: SetValues)

/** How an exercise's planned sets are typed and shown: its fields, display weight unit and weight step. */
data class ExerciseFormat(val type: ExerciseType, val weightUnit: WeightUnit, val weightIncrement: Double)

/**
 * Edit sets for one routine exercise (Detail §6, design "Routines — states"): the populate type and the planned sets,
 * changed here and handed back to edit mode on Done. Tapping a planned set loads it into the fields for Update set;
 * tapping it again lets it go. The fields start on the last planned set's values, so a run of equal sets is quick.
 */
@Suppress("LongParameterList") // The entry it edits, how its sets are typed, and where new keys come from.
class SetsEditor(
    val entryKey: Long,
    val exerciseId: Long,
    private val initialType: PopulateSetsType,
    private val initialSets: List<EditSet>,
    val format: ExerciseFormat,
    private val numbers: NumberFormatter,
    private val newKey: () -> Long,
) {
    var type by mutableStateOf(initialType)
    val sets = mutableStateListOf<EditSet>().apply { addAll(initialSets) }
    var selectedKey by mutableStateOf<Long?>(null)
        private set

    /** Done was tapped with predefined sets chosen and none planned. */
    var showSetsRequired by mutableStateOf(false)
        private set

    val form = SetFormState().apply {
        initialSets.lastOrNull()?.let { fill(it.values, format.weightUnit, numbers) }
    }

    val changed: Boolean get() = type != initialType || sets.toList() != initialSets

    /** Predefined sets need at least one set (Detail §6). */
    val isValid: Boolean get() = type != PopulateSetsType.PREDEFINED_SETS || sets.isNotEmpty()

    fun choose(populate: PopulateSetsType) {
        type = populate
        showSetsRequired = false
    }

    fun select(key: Long) {
        if (selectedKey == key) {
            selectedKey = null
            return
        }
        val set = sets.firstOrNull { it.key == key } ?: return
        selectedKey = key
        form.fill(set.values, format.weightUnit, numbers)
    }

    /** Add set, or Update set while one is selected. Only the fields the exercise has are kept. */
    fun addOrUpdate() {
        val values = form.values(format.weightUnit, numbers).keepingFieldsOf(format.type)
        val index = sets.indexOfFirst { it.key == selectedKey }
        if (index >= 0) {
            sets[index] = sets[index].copy(values = values)
            selectedKey = null
        } else {
            sets += EditSet(newKey(), null, values)
            showSetsRequired = false
        }
    }

    fun delete(key: Long) {
        sets.removeAll { it.key == key }
        if (selectedKey == key) selectedKey = null
    }

    fun move(from: Int, to: Int) {
        if (from in sets.indices && to in sets.indices) sets.add(to, sets.removeAt(from))
    }

    fun moveBy(key: Long, delta: Int) {
        val from = sets.indexOfFirst { it.key == key }
        move(from, from + delta)
    }

    /** Checks the sets before Done or a move; false shows why. */
    fun check(): Boolean = isValid.also { showSetsRequired = !it }

    /** The sets as edit mode keeps them: only predefined sets keep any. */
    fun result(): Pair<PopulateSetsType, List<EditSet>> =
        type to if (type == PopulateSetsType.PREDEFINED_SETS) sets.toList() else emptyList()
}
