package app.liftmatrix.android.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.theme.IronTheme

/**
 * A list the user can reorder by dragging a handle, or by pressing and holding a row, or with *Move up* / *Move down*
 * (FR-096).
 *
 * - Each row offers Move up and Move down as custom accessibility actions, so TalkBack and Switch Access users can
 *   reorder without dragging. The first row has no Move up and the last no Move down.
 * - By default dragging starts on the handle only, so the rest of the row stays free for taps and scrolling. With
 *   [dragOnLongPress] the row has no handle (the Track tab, Detail §4.2): pressing and holding anywhere on it starts
 *   the drag, a tap still reaches the row, and a quick swipe still scrolls.
 * - [onMove] is called with (from, to) each time the dragged row passes a neighbour; the caller reorders its list.
 *   Persisting the order (for example on Save) is the caller's job.
 *
 * [itemContent] receives the handle to place in the row and `moveActions`, a modifier for the row's main node, the one
 * TalkBack lands on: it carries the actions and merges the node's content into one stop. TalkBack offers only the
 * focused node's actions, so they can't sit on a wrapper around the row. The handle is 48 dp and has no content
 * description of its own, because the row's actions describe the reorder. Optional [header] and [footer] scroll with
 * the list above and below the rows. [canMove] limits where a row may go (for example, only among rows of the same
 * group): a drag stops at a row it can't move to, and Move up / Move down appear only where allowed.
 */
@Composable
fun <T> ReorderableList(
    items: List<T>,
    key: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    canMove: (from: Int, to: Int) -> Boolean = { _, _ -> true },
    dragOnLongPress: Boolean = false,
    itemContent: @Composable (item: T, index: Int, handle: @Composable () -> Unit, moveActions: Modifier) -> Unit,
) {
    val currentOnMove by rememberUpdatedState(onMove)
    val currentItems by rememberUpdatedState(items)
    val currentCanMove by rememberUpdatedState(canMove)
    var draggedKey by remember { mutableStateOf<Any?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    val moveUp = stringResource(R.string.a11y_move_up)
    val moveDown = stringResource(R.string.a11y_move_down)

    // Lazy-list indexes include the header row, item indexes don't.
    val offset = if (header != null) 1 else 0

    fun draggedIndex(): Int = currentItems.indexOfFirst { key(it) == draggedKey }

    /** The row the dragged row's centre is now over, as (from, to), or null if it hasn't reached a neighbour. */
    fun dropTarget(): Pair<Int, androidx.compose.foundation.lazy.LazyListItemInfo>? {
        val from = draggedIndex()
        val visible = state.layoutInfo.visibleItemsInfo
        val dragged = visible.firstOrNull { it.index == from + offset } ?: return null
        val draggedCentre = dragged.offset + dragOffset + dragged.size / 2f
        return visible.firstOrNull { other ->
            other.index >= offset && other.index - offset <= currentItems.lastIndex &&
                other.index != from + offset &&
                draggedCentre > other.offset && draggedCentre < other.offset + other.size
        }?.takeIf { currentCanMove(from, it.index - offset) }?.let { from to it }
    }

    fun onDrag(delta: Float) {
        dragOffset += delta
        dropTarget()?.let { (from, target) ->
            // The row is about to move by the target's height; keep it under the finger.
            val to = target.index - offset
            dragOffset += if (to > from) -target.size.toFloat() else target.size.toFloat()
            currentOnMove(from, to)
        }
    }

    LazyColumn(modifier = modifier, state = state, contentPadding = contentPadding) {
        if (header != null) item(key = HEADER_KEY) { header() }
        itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
            val itemKey = key(item)
            val isDragged = itemKey == draggedKey
            val actions = buildList {
                if (index > 0 && canMove(index, index - 1)) {
                    add(CustomAccessibilityAction(moveUp) { currentOnMove(index, index - 1); true })
                }
                if (index < items.lastIndex && canMove(index, index + 1)) {
                    add(CustomAccessibilityAction(moveDown) { currentOnMove(index, index + 1); true })
                }
            }
            val moveActions = Modifier.semantics(mergeDescendants = true) { customActions = actions }
            fun startDrag() {
                draggedKey = itemKey
                dragOffset = 0f
            }
            fun endDrag() {
                draggedKey = null
                dragOffset = 0f
            }
            val rowModifier = Modifier
                .zIndex(if (isDragged) 1f else 0f)
                .graphicsLayer { translationY = if (isDragged) dragOffset else 0f }
                .then(if (isDragged) Modifier else Modifier.animateItem())
                .then(
                    if (dragOnLongPress) {
                        Modifier.pointerInput(itemKey) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    startDrag()
                                },
                                onDragEnd = { endDrag() },
                                onDragCancel = { endDrag() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    onDrag(amount.y)
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                )

            Box(rowModifier) {
                // A 20 dp glyph in a 48 dp target (tokens.md: 18–20 dp inside rows; Home design).
                val handle: @Composable () -> Unit = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(IronTheme.spacing.touchTarget)
                            .pointerInput(itemKey) {
                                detectDragGestures(
                                    onDragStart = { startDrag() },
                                    onDragEnd = { endDrag() },
                                    onDragCancel = { endDrag() },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        onDrag(amount.y)
                                    },
                                )
                            },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_drag_indicator),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(HANDLE_ICON_SIZE),
                        )
                    }
                }
                itemContent(item, index, handle, moveActions)
            }
        }
        if (footer != null) item(key = FOOTER_KEY) { footer() }
    }
}

private const val HEADER_KEY = "reorderable-list-header"
private const val FOOTER_KEY = "reorderable-list-footer"

private val HANDLE_ICON_SIZE = 20.dp
