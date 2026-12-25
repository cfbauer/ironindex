package app.liftmatrix.android.ui.settings

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Settings › Other › Privacy policy (T188) opens [PRIVACY_POLICY_URL], a file on the repo's main branch. A moved or
 * renamed file, or a repo rename (T299) that misses the policy's own links, would break the page people reach from
 * the app and from Google Play.
 */
class PrivacyPolicyUrlTest {
    private val link = checkNotNull(GITHUB_FILE.matchEntire(PRIVACY_POLICY_URL)) {
        "$PRIVACY_POLICY_URL is not a file on a GitHub repo's main branch"
    }
    private val repo = link.groupValues[1]
    private val policy = File("../${link.groupValues[2]}")

    @Test
    fun theLinkNamesAFileInThisRepo() {
        assertTrue("${policy.absolutePath} does not exist", policy.isFile)
    }

    @Test
    fun thePolicyLinksToTheSameRepo() {
        val text = policy.readText()
        assertTrue("The policy has no link to $repo", "<$repo>" in text)
        assertTrue("The policy has no link to $repo/issues", "<$repo/issues>" in text)
    }

    private companion object {
        val GITHUB_FILE = Regex("""(https://github\.com/[\w.-]+/[\w.-]+)/blob/main/(.+)""")
    }
}
