package app.ironindex.android.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme

/*
 * Dialog buttons as the design draws them (design "Routines — states 2", History, Calendar and Logging dialogs):
 * - the dialog's main action is a Volt pill ([DialogConfirmButton]);
 * - a destructive action is an Ember pill ([DialogConfirmButton] with `destructive`), in a dialog with the trash icon
 *   in an error-container circle and a centred title ([ConfirmDialog] with `destructive`);
 * - a middle action (Edit, Options, Share) is an outlined pill ([DialogSecondaryButton]);
 * - Cancel, Close and Keep editing are plain on-surface text ([DialogDismissButton]).
 * Every button is at least 48 dp tall (tokens.md touch target).
 */

/** The main action of a dialog: a Volt pill, or an Ember pill when it deletes or overwrites something. */
@Composable
fun DialogConfirmButton(label: String, onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (destructive) scheme.error else scheme.primary,
            contentColor = if (destructive) scheme.onError else scheme.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold))
    }
}

/** A dialog's middle action, such as Edit, Options or Share: an outlined pill. */
@Composable
fun DialogSecondaryButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
}

/** Cancel, Close or Keep editing: plain text in the on-surface colour, as every designed dialog draws it. */
@Composable
fun DialogDismissButton(
    onClick: () -> Unit,
    label: String = stringResource(R.string.action_cancel),
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
}

/** The icon a destructive confirmation leads with: [icon] in an error-container circle (design "Delete day"). */
@Composable
fun DestructiveIcon(@DrawableRes icon: Int = R.drawable.ic_delete) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * A yes/no confirmation: Cancel and a Volt [confirmLabel]. A [destructive] one (a delete, a restore that overwrites,
 * discarding changes) leads with [icon] in an error-container circle, centres its title and confirms with an Ember
 * pill (design "Delete day confirmation").
 */
@Suppress("LongParameterList") // The dialog's words, its two answers, and how strongly it warns.
@Composable
fun ConfirmDialog(
    title: String,
    message: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    @DrawableRes icon: Int = R.drawable.ic_delete,
    dismissLabel: String = stringResource(R.string.action_cancel),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (destructive) ({ DestructiveIcon(icon) }) else null,
        title = { Text(title, textAlign = if (destructive) TextAlign.Center else null) },
        text = message?.let { { Text(it) } },
        confirmButton = { DialogConfirmButton(confirmLabel, onConfirm, destructive = destructive) },
        dismissButton = { DialogDismissButton(onDismiss, dismissLabel) },
    )
}

/**
 * A destructive confirmation that can't be accepted until [checkboxLabel] is ticked, for actions that can't be undone:
 * deleting an exercise or category with logged workouts, Delete Workout History (Detail §5, §14.1). Drawn like every
 * destructive confirmation: trash icon, centred title, Ember pill.
 */
@Composable
fun ConfirmWithCheckboxDialog(
    title: String,
    message: String?,
    checkboxLabel: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var ticked by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DestructiveIcon() },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = {
            Column {
                if (message != null) Text(message)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .heightIn(min = IronTheme.spacing.touchTarget)
                        .toggleable(value = ticked, role = Role.Checkbox, onValueChange = { ticked = it }),
                ) {
                    Checkbox(checked = ticked, onCheckedChange = null, colors = IronComponentColors.checkbox())
                    Text(checkboxLabel, modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = { DialogConfirmButton(confirmLabel, onConfirm, enabled = ticked, destructive = true) },
        dismissButton = { DialogDismissButton(onDismiss) },
    )
}

/** Leaving a screen with unsaved changes: keep editing or discard (Detail §5, §7). A destructive confirmation. */
@Composable
fun DiscardChangesDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.discard_changes_title),
        message = null,
        confirmLabel = stringResource(R.string.discard_changes_discard),
        onConfirm = onDiscard,
        onDismiss = onKeepEditing,
        destructive = true,
        dismissLabel = stringResource(R.string.discard_changes_keep_editing),
    )
}
