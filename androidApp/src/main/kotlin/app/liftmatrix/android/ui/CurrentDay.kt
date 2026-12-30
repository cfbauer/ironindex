package app.liftmatrix.android.ui

import app.liftmatrix.core.platform.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDate

/**
 * The one global "current date" (Detail §4.1). Home pages through it; the exercise picker and the training screen
 * log against it. Starts on today.
 */
class CurrentDay(private val clock: Clock) {
    private val current = MutableStateFlow(clock.today())

    val date: StateFlow<LocalDate> = current.asStateFlow()

    fun set(date: LocalDate) {
        current.value = date
    }

    fun today(): LocalDate = clock.today()

    fun goToToday() = set(today())
}
