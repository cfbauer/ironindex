package app.liftmatrix.android.testing

import android.os.Build
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse

/**
 * The soft keyboard as one of the app's windows sees it (T294, T296). The emulator needs an on-screen keyboard (the ci
 * AVDs set `hw.keyboard=no`): when none shows, [awaitTop] and [awaitShown] fail rather than let a test pass unchecked.
 *
 * A dialog is a window of its own, and the keyboard it opens is reported to that window ([dialogWindow]). Android
 * moves a dialog's window above the keyboard, so the keyboard covers none of it: check it with [awaitShown], not
 * [awaitTop], which measures how much of a window the keyboard covers.
 */
object SoftKeyboard {
    private const val TIMEOUT_MILLIS = 15_000L
    private const val SETTLE_MILLIS = 500L

    /**
     * Waits until the keyboard is open over [window]'s window and has stopped moving, lets the screen settle around
     * it, and returns its top edge in that window's pixels.
     */
    fun awaitTop(rule: ComposeTestRule, window: View): Float {
        var last = -1
        var since = 0L
        try {
            rule.waitUntil(TIMEOUT_MILLIS) {
                val height = onMain { height(window) }
                val now = SystemClock.uptimeMillis()
                if (height != last) {
                    last = height
                    since = now
                }
                height > 0 && now - since >= SETTLE_MILLIS
            }
        } catch (_: ComposeTimeoutException) {
            neverShowed()
        }
        rule.waitForIdle()
        return onMain { window.rootView.height - height(window) }.toFloat()
    }

    /** Waits until the keyboard is open for [window]'s window, whether or not it covers any of it. */
    fun awaitShown(rule: ComposeTestRule, window: View) {
        try {
            rule.waitUntil(TIMEOUT_MILLIS) { isShowing(window) }
        } catch (_: ComposeTimeoutException) {
            neverShowed()
        }
    }

    /**
     * Waits until the keyboard has closed for [window]'s window and stayed closed long enough to finish sliding away,
     * then for the screen to settle. A tap sent while it is still going can miss what it was aimed at, because the
     * screen moves back under it (LogWorkoutTest, after a set comment's dialog, missed the set row on Android 17).
     */
    fun awaitHidden(rule: ComposeTestRule, window: View) {
        var since = SystemClock.uptimeMillis()
        rule.waitUntil(TIMEOUT_MILLIS) {
            val now = SystemClock.uptimeMillis()
            if (isShowing(window) || onMain { height(window) } > 0) since = now
            now - since >= SETTLE_MILLIS
        }
        rule.waitForIdle()
    }

    /** Checks that no keyboard opens over [window]'s window in the time one would take to. */
    fun assertStaysClosed(rule: ComposeTestRule, window: View) {
        rule.waitForIdle()
        val until = SystemClock.uptimeMillis() + SETTLE_MILLIS * 2
        while (SystemClock.uptimeMillis() < until) {
            assertFalse("the keyboard opened (the system says ${systemState()})", isShowing(window))
            SystemClock.sleep(SETTLE_MILLIS / 5)
        }
    }

    /** How far the keyboard reaches up over [window]'s window from its bottom edge, or 0 while it's hidden. */
    fun height(window: View): Int {
        val insets = ViewCompat.getRootWindowInsets(window.rootView) ?: return 0
        val ime = WindowInsetsCompat.Type.ime()
        return if (insets.isVisible(ime)) insets.getInsets(ime).bottom else 0
    }

    /**
     * Whether the keyboard is open for [window]'s window. From Android 11 the window's insets say so. Before that,
     * WindowInsetsCompat can only tell from how much of the window the keyboard covers, which for a dialog is none,
     * so this asks the input method service instead.
     */
    fun isShowing(window: View): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        onMain { ViewCompat.getRootWindowInsets(window.rootView)?.isVisible(WindowInsetsCompat.Type.ime()) == true }
    } else {
        systemState() == "mInputShown=true"
    }

    private fun neverShowed(): Nothing = throw AssertionError(
        "The soft keyboard never showed (the system says ${systemState()}). This test needs an on-screen keyboard " +
            "(an AVD with hw.keyboard=no).",
    )

    /** The root view of the open dialog's window. Call it from the test thread, with one dialog open. */
    fun dialogWindow(): View {
        var root: View? = null
        onView(isRoot()).inRoot(isDialog()).check { view, _ -> root = view }
        return checkNotNull(root) { "no dialog is open" }
    }

    /** What the input method service reports: `mInputShown=true` while a keyboard shows. */
    private fun systemState(): String {
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("dumpsys input_method")
        val dump = ParcelFileDescriptor.AutoCloseInputStream(out).bufferedReader().use { it.readText() }
        return Regex("mInputShown=\\w+").find(dump)?.value ?: "no mInputShown line"
    }

    /** Runs [block] on the main thread, from whichever thread `waitUntil` checks its condition on. */
    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var result: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = runCatching(block) }
        return checkNotNull(result).getOrThrow()
    }
}
