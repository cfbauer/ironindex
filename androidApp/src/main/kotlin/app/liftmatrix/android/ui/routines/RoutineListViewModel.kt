package app.liftmatrix.android.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.data.NameProblem
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.RoutineSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The routine list before and after it has loaded (so the empty state never flashes). */
data class RoutineListState(val loaded: Boolean = false, val routines: List<RoutineSummary> = emptyList())

/** The routine list (Detail §6): A–Z ignoring case, with Copy and Delete from each row's menu. */
class RoutineListViewModel(private val routines: RoutineRepository) : ViewModel() {
    val state: StateFlow<RoutineListState> = routines.observeSummaries()
        .map { RoutineListState(loaded = true, routines = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), RoutineListState())

    /** Copies routine [id] as [name]; a name problem to show, or null when copied. */
    suspend fun copy(id: Long, name: String): NameProblem? = withContext(Dispatchers.IO) {
        (routines.copy(id, name) as? NameSaveResult.Rejected)?.problem
    }

    fun delete(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { routines.delete(id) }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
