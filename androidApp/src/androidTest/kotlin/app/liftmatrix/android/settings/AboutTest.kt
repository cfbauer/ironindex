package app.liftmatrix.android.settings

import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.assertAccessible
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Settings › Other › About (T293): the app's name and installed version, and tapping the version copies it. */
@RunWith(AndroidJUnit4::class)
class AboutTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun reset() = FreshInstall.reset()

    @Test
    fun aboutShowsTheInstalledVersionAndCopiesIt() {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val versionName = checkNotNull(info.versionName)
        val version = str(R.string.about_version, versionName, info.longVersionCode)
        val appName = str(R.string.app_name)
        val clipboard = checkNotNull(context.getSystemService(ClipboardManager::class.java))
        rule.runOnUiThread { clipboard.clearPrimaryClip() }

        rule.setAccessibleContent { AppNavHost() }
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()
        // Settings › Other's row shows the version too.
        rule.onNodeWithText(version).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.about_title)).performScrollTo().performClick()

        rule.onNode(hasText(appName) and isHeading()).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.about_description)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.about_license)).assertIsDisplayed()
        rule.onNode(hasText(version) and hasClickLabel(str(R.string.about_copy_version))).performClick()
        rule.waitForIdle()
        val copied = rule.runOnUiThread { clipboard.primaryClip?.getItemAt(0)?.text?.toString() }
        assertEquals("$appName $versionName (${info.longVersionCode})", copied)
        rule.assertAccessible()

        rule.onNodeWithContentDescription(str(R.string.action_back)).performClick()
        rule.onNodeWithText(str(R.string.settings_backup)).assertExists()
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label is \"$label\"") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
}
