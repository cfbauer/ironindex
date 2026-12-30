package app.liftmatrix.android.settings

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasData
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.liftmatrix.android.R
import app.liftmatrix.android.a11y.assertAccessible
import app.liftmatrix.android.a11y.setAccessibleContent
import app.liftmatrix.android.testing.FreshInstall
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.settings.PRIVACY_POLICY_URL
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Settings › Other › Privacy policy (T188): the row sits above About and opens the policy's page in the browser. The
 * browser is stubbed, so the test needs no network and no browser app.
 */
@RunWith(AndroidJUnit4::class)
class PrivacyPolicyTest {
    @get:Rule(order = 0)
    val intents = IntentsRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun reset() = FreshInstall.reset()

    @Test
    fun privacyPolicyOpensThePolicyPageInTheBrowser() {
        intending(hasAction(Intent.ACTION_VIEW)).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
        rule.setAccessibleContent { AppNavHost() }
        rule.onNode(hasText(str(R.string.nav_settings)) and navigationItem()).performClick()

        val row = rule.onNode(
            hasText(str(R.string.privacy_policy_title)) and
                hasText(str(R.string.privacy_policy_summary)) and
                hasClickAction() and
                hasClickLabel(str(R.string.link_open_in_browser)),
        )
        row.performScrollTo().assertIsDisplayed()
        val about = rule.onNode(hasText(str(R.string.about_title)) and hasClickAction())
        assertTrue(
            "Privacy policy should sit just above About in Settings › Other",
            row.getUnclippedBoundsInRoot().bottom <= about.getUnclippedBoundsInRoot().top,
        )
        rule.assertAccessible()

        row.performClick()
        rule.waitForIdle()
        intended(allOf(hasAction(Intent.ACTION_VIEW), hasData(PRIVACY_POLICY_URL)))
        rule.onNodeWithText(str(R.string.settings_backup)).assertExists()
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label is \"$label\"") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    private fun navigationItem(): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
}
