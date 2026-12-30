package app.liftmatrix.android.ui.components

import androidx.compose.ui.state.ToggleableState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Set selection dialog ticking rules (Detail §7). */
class SetSelectionTest {
    private val bench =
        SelectableExercise(1, "Bench", listOf(SelectableSet(10, 1, "100 × 5"), SelectableSet(11, 2, "100 × 5")))
    private val squat = SelectableExercise(2, "Squat", listOf(SelectableSet(20, 1, "140 × 3")))
    private val opened = SetSelection.allSelected(listOf(bench, squat))

    @Test
    fun opensWithEverySetTicked() {
        assertEquals(setOf(10L, 11L, 20L), opened.selected)
        assertEquals(ToggleableState.On, opened.allState)
        assertEquals(ToggleableState.On, opened.exerciseState(bench))
    }

    @Test
    fun theHeadingTicksOrUnticksAllItsSets() {
        val unticked = opened.toggleExercise(bench)
        assertEquals(setOf(20L), unticked.selected)
        assertEquals(ToggleableState.Off, unticked.exerciseState(bench))
        assertEquals(ToggleableState.Indeterminate, unticked.allState)
        assertEquals(opened.selected, unticked.toggleExercise(bench).selected)
    }

    @Test
    fun aPartlyTickedHeadingTicksTheRest() {
        val partial = opened.toggleSet(10)
        assertEquals(ToggleableState.Indeterminate, partial.exerciseState(bench))
        assertEquals(setOf(10L, 11L, 20L), partial.toggleExercise(bench).selected)
    }

    @Test
    fun tickingEverySetUpdatesTheHeadingAndSelectAll() {
        val none = opened.toggleAll()
        assertEquals(emptySet<Long>(), none.selected)
        assertEquals(ToggleableState.Off, none.allState)
        val all = none.toggleSet(10).toggleSet(11).toggleSet(20)
        assertEquals(ToggleableState.On, all.exerciseState(bench))
        assertEquals(ToggleableState.On, all.allState)
    }
}
