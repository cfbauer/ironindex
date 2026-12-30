package app.liftmatrix.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.domain.records.Recompute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Calculate Personal Records screen's three states (Detail §12). */
sealed interface RecalculateState {
    data object Ready : RecalculateState

    /** [done] of [total] exercises recalculated; [total] is 0 until the first one finishes. */
    data class Calculating(val done: Int, val total: Int) : RecalculateState

    data object Calculated : RecalculateState
}

/**
 * Recalculates every exercise's personal records (Detail §12). Each exercise is its own transaction, so leaving the
 * screen part way stops between exercises and leaves every exercise either recalculated or as it was.
 */
class RecalculateRecordsViewModel(private val recompute: Recompute) : ViewModel() {
    private val current = MutableStateFlow<RecalculateState>(RecalculateState.Ready)
    val state: StateFlow<RecalculateState> = current.asStateFlow()

    fun calculate() {
        if (current.value is RecalculateState.Calculating) return
        current.value = RecalculateState.Calculating(done = 0, total = 0)
        viewModelScope.launch(Dispatchers.IO) {
            recompute.all { done, total ->
                ensureActive()
                current.value = RecalculateState.Calculating(done, total)
            }
            current.value = RecalculateState.Calculated
        }
    }
}
