package app.liftmatrix.android.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.theme.IronTheme

/** "Version 0.1.0 (1)", as Settings › Other's row and the About screen show it. */
@Composable
internal fun versionText(version: AppVersion): String =
    stringResource(R.string.about_version, version.name, version.code)

/**
 * About (Detail §14.1, T293), opened from Settings › Other: the app's name, the installed version, what the app is and
 * its licence, in one card. Tapping the version copies "Lift Matrix 0.1.0 (1)" for a bug report. Android 13 and later
 * confirm a copy themselves; below that a toast does, as the app's other confirmations do.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) { appVersion(context) }
    val appName = stringResource(R.string.app_name)
    val clip = stringResource(R.string.about_version_clip, appName, version.name, version.code)
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.about_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                }
            },
        )
        SettingsSection(
            title = null,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = IronTheme.spacing.screenMargin)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Text(
                appName,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(horizontal = ROW_PADDING_HORIZONTAL)
                    .padding(top = ROW_PADDING_VERTICAL)
                    .semantics { heading() },
            )
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IronTheme.spacing.touchTarget)
                    .clickable(onClickLabel = stringResource(R.string.about_copy_version)) {
                        copyVersion(context, clip)
                    }
                    .padding(horizontal = ROW_PADDING_HORIZONTAL),
            ) {
                Text(
                    versionText(version),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RowDivider()
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = ROW_PADDING_HORIZONTAL, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.about_description), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.about_license),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun copyVersion(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(text, text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.about_version_copied, Toast.LENGTH_SHORT).show()
    }
}
