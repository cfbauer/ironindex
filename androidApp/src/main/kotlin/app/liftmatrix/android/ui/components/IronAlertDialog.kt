package app.liftmatrix.android.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import app.liftmatrix.android.ui.theme.DialogBodyStyle

/**
 * Material's [AlertDialog] as every comp draws it: on [dialogContainerColor], the title in titleLarge (22 sp, 600) and
 * the body in [DialogBodyStyle] (15 sp, line height 1.5, onSurfaceVariant). Material's defaults are headlineSmall and
 * bodyMedium. A dialog whose comp draws a 24 sp title (the rest timer, the restore choice, the import summary) gives
 * its title headlineSmall itself. Buttons set their own type: use the buttons in Dialogs.kt.
 */
@Suppress("LongParameterList") // AlertDialog's own slots.
@Composable
fun IronAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val titleStyle = MaterialTheme.typography.titleLarge
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        // Provided whole, not merged: a merge would keep the default's tracking where these styles have none.
        title = title?.let { { CompositionLocalProvider(LocalTextStyle provides titleStyle, it) } },
        text = text?.let { { CompositionLocalProvider(LocalTextStyle provides DialogBodyStyle, it) } },
        containerColor = dialogContainerColor(),
        properties = properties,
    )
}
