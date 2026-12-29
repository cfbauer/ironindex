package app.liftmatrix.android.ui.components

import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext

/**
 * Moves the pager to [page] for an arrow tap: it slides there, or jumps when the system's animations are off (animator
 * duration scale 0, which *Accessibility › Remove animations* sets). tokens.md › Motion and states asks for a 150 ms
 * cross-fade under reduced motion; at scale 0 that is instant, as the jump is.
 *
 * Don't animate at scale 0 (T302). There the slide moves the whole page in one step, and Compose's pager (foundation
 * 1.13) keeps that step as its last scroll and reuses it on every later layout pass to prefetch one more page. The
 * pages pile up to the end of the pager, each listening to the database: Home ran out of memory on Android 10 after a
 * few taps. A jump records no step. The scale is read from the coroutine, which is where the slide itself reads it.
 */
suspend fun PagerState.stepToPage(page: Int) {
    if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) {
        scrollToPage(page)
    } else {
        animateScrollToPage(page)
    }
}
