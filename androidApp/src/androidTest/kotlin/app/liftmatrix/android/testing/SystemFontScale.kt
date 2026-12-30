package app.liftmatrix.android.testing

import android.content.res.Resources
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.FileInputStream

/**
 * Sets the device's font scale before a test's activity starts, and puts the old one back after. Unlike
 * [DeviceConfigurationOverride.FontScale], which reaches only the activity's content, it reaches dialogs, menus and
 * sheets, which are windows of their own. [scaleFor] gives the scale for a test method, or null to leave it alone.
 * Give the rule a lower order than the compose rule, so it runs before the activity starts.
 */
class SystemFontScale(private val scaleFor: (methodName: String) -> Float?) : TestRule {
    /** Every test at [scale]. */
    constructor(scale: Float) : this({ scale })

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val scale = scaleFor(description.methodName)
            if (scale == null) {
                base.evaluate()
                return
            }
            val before = currentScale()
            setFontScale(scale)
            try {
                base.evaluate()
            } finally {
                setFontScale(before)
            }
        }
    }

    private fun currentScale(): Float = shell("settings get system font_scale").trim().toFloatOrNull() ?: 1f

    /** Sets the scale and waits until this process's configuration has it, so the activity starts at it. */
    private fun setFontScale(scale: Float) {
        shell("settings put system font_scale $scale")
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (Resources.getSystem().configuration.fontScale != scale) {
            check(System.currentTimeMillis() < deadline) {
                "The system font scale is ${Resources.getSystem().configuration.fontScale}, not $scale"
            }
            Thread.sleep(POLL_MS)
        }
    }

    private fun shell(command: String): String =
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
            .use { FileInputStream(it.fileDescriptor).readBytes().decodeToString() }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val POLL_MS = 50L
    }
}
