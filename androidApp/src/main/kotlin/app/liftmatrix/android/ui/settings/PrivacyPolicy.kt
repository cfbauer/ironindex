package app.liftmatrix.android.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import app.liftmatrix.android.R

/**
 * The privacy policy (T188): docs/privacy-policy.md on the repo's main branch, which GitHub shows as a page. Google
 * Play's listing gives the same address. When the repo is renamed to liftmatrix (T299), GitHub redirects this address
 * and T299 changes it here. PrivacyPolicyUrlTest checks that the file it names exists.
 */
const val PRIVACY_POLICY_URL = "https://github.com/cfbauer/ironindex/blob/main/docs/privacy-policy.md"

/** Opens [url] in the browser (Detail §2, outbound links). With no app to open it, a toast says so. */
internal fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.link_no_app, Toast.LENGTH_LONG).show()
    }
}
