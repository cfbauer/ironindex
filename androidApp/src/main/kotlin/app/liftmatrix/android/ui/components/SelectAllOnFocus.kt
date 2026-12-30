package app.liftmatrix.android.ui.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Selects a number box's whole value when the box gains focus, so typing replaces it (45 → 135 without deleting each
 * digit first). A later tap, while the box already has focus, places the cursor as usual for a small edit.
 *
 * The tap that gives the box focus also places the cursor, and that can land just after the focus change. So the
 * value is selected at once, and selected again if the cursor then collapses within [TAP_WINDOW_MS] while the text
 * is unchanged. Any typing in that window ends it, so a fast typist's digits are never selected away.
 */
fun Modifier.selectAllOnFocus(state: TextFieldState, scope: CoroutineScope): Modifier = onFocusChanged { focus ->
    if (!focus.isFocused) return@onFocusChanged
    state.edit { selectAll() }
    val text = state.text.toString()
    scope.launch {
        withTimeoutOrNull(TAP_WINDOW_MS) {
            val (now, _) = snapshotFlow { state.text.toString() to state.selection }
                .first { (current, selection) -> current != text || selection.collapsed }
            if (now == text) state.edit { selectAll() }
        }
    }
}

private const val TAP_WINDOW_MS = 500L
