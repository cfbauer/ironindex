package app.liftmatrix.android.a11y

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.rules.ActivityScenarioRule
import app.liftmatrix.android.ui.theme.LiftMatrixTheme
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator

typealias IronComposeRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

/**
 * Accessibility Test Framework checks for Compose instrumented tests (SC-010, FR-095 to FR-099): touch targets,
 * contrast, labels, and duplicate or missing descriptions.
 *
 * Usage, in a test with `createAndroidComposeRule<ComponentActivity>()`:
 * ```
 * rule.setAccessibleContent(darkTheme = true) { MyScreen() }
 * rule.assertAccessible()
 * ```
 * Every interaction after [setAccessibleContent] also runs the checks, because they are enabled on the rule. Any
 * ERROR result fails the test; warnings and info are reported but don't fail.
 */
fun IronComposeRule.setAccessibleContent(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    enableAccessibilityChecks(ironAccessibilityValidator())
    setContent { LiftMatrixTheme(darkTheme = darkTheme, content = content) }
}

/** Runs the checks on the whole screen now. */
fun IronComposeRule.assertAccessible() {
    onRoot().tryPerformAccessibilityChecks()
}

/**
 * The validator every Lift Matrix screen test uses. It throws on ERROR results only. Accepted exceptions are suppressed
 * here, one by one, each with the spec reference that allows it: none yet. When the category dot on the violet
 * selected chip (about 2.7 : 1) is built, suppress the image-contrast result for that dot only (research R7,
 * Detail §5).
 */
fun ironAccessibilityValidator(): AccessibilityValidator =
    AccessibilityValidator()
        .setRunChecksFromRootView(true)
        .setThrowExceptionFor(AccessibilityCheckResultType.ERROR)
