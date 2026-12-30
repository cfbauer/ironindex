package app.liftmatrix.android.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.flow.collectLatest

/**
 * A full screen's Scaffold padding, plus room for the soft keyboard: use it on the content's outer container in place
 * of `padding(innerPadding)` on any screen with a text field (T294).
 *
 * The app draws edge to edge (MainActivity, and targetSdk 35+ requires it), so the window no longer shrinks when the
 * keyboard opens: the manifest's `adjustResize` only reports the keyboard as the `ime` inset. A screen that ignores it
 * keeps its scroll container reaching under the keyboard, so a focused field counts as visible and stays hidden.
 *
 * The Scaffold's padding is consumed first, so the navigation bar or a bottom bar isn't counted twice. The container
 * then ends at the keyboard's top, Compose's bring-into-view lifts the focused field's cursor above it, and the
 * screen's own actions can be scrolled to while typing. A bottom bar stays where it is, behind the keyboard. Dialogs
 * don't need this: Android moves a dialog's window above the keyboard.
 */
fun Modifier.keyboardPadding(innerPadding: PaddingValues): Modifier =
    padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()

/**
 * Keeps all of this field, or this card of fields, above the keyboard while it or a field inside it has focus (T294).
 *
 * Compose brings only a text field's cursor line into view. A field taller than one line (a multi-line Notes field)
 * or a box with more drawn under it (a time box and its unit) would stay partly hidden. So each time the keyboard
 * moves while focus is inside, this asks the scroll container to show the whole of it. It works inside a screen
 * that uses [keyboardPadding], whose container ends at the keyboard's top.
 */
fun Modifier.keepAboveKeyboard(): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        // Latest only: a newer keyboard height replaces a request still scrolling to the last one.
        snapshotFlow { ime.getBottom(density) }.collectLatest { bottom ->
            if (bottom > 0) requester.bringIntoView()
        }
    }
    bringIntoViewRequester(requester).onFocusChanged { focused = it.hasFocus }
}

/**
 * Puts the cursor in this text field as soon as it shows, which opens the keyboard (T296). For a box that is there to
 * be typed in, such as a comment dialog's in edit mode, so nobody has to tap it first.
 */
fun Modifier.focusWhenShown(): Modifier = composed {
    val requester = remember { FocusRequester() }
    LaunchedEffect(requester) { requester.requestFocus() }
    focusRequester(requester)
}

/**
 * [text] with the cursor after its last character, for a box that [focusWhenShown] focuses. A box holding a plain
 * String puts its cursor before the first character until it's tapped.
 */
fun cursorAtEnd(text: String): TextFieldValue = TextFieldValue(text, TextRange(text.length))
