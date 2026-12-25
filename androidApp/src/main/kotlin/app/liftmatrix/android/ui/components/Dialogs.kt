package app.liftmatrix.android.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.MainActionStyle
import app.liftmatrix.android.ui.theme.SmallBodyStyle
import app.liftmatrix.android.ui.theme.withWeight
import java.text.NumberFormat

/*
 * Dialog buttons as the design draws them (design "Routines — states 2", History, Calendar and Logging dialogs):
 * - the dialog's main action is a Volt pill ([DialogConfirmButton]);
 * - a destructive action is an Ember pill ([DialogConfirmButton] with `destructive`), in a dialog with the trash icon
 *   in an error-container circle and a centred title ([ConfirmDialog] with `destructive`);
 * - a middle action (Edit, Options, Share) is an outlined pill ([DialogSecondaryButton]);
 * - Cancel, Close and Keep editing are plain on-surface text ([DialogDismissButton]).
 * Every button is at least 48 dp tall (tokens.md touch target), its label 15 sp with no tracking: 800 on the Volt and
 * Ember pills, 700 on the others. Every dialog is an [IronAlertDialog], for the comps' title and body type. Choices
 * that each need a sentence are [OptionCard]s instead, and work that must finish shows a [ProgressDialog] (design
 * "Restore / Import — states 1 and 2"). The rest timer has no text buttons at all, only a play or pause circle, and
 * closes by tapping outside it or Back (RestTimerDialog.kt).
 */


/**
 * The colour every dialog draws on (tokens.md "Elevation": surfaceContainer in dark, surfaceContainerLow in light),
 * as in the comps. Material's default, surfaceContainerHigh, is a step too light in dark and too dark in light.
 */
@Composable
@ReadOnlyComposable
fun dialogContainerColor(): Color = with(MaterialTheme.colorScheme) {
    if (IronTheme.colors.isDark) surfaceContainer else surfaceContainerLow
}

/** The main action of a dialog: a Volt pill, or an Ember pill when it deletes or overwrites something. */
@Composable
fun DialogConfirmButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp),
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (destructive) scheme.error else scheme.primary,
            contentColor = if (destructive) scheme.onError else scheme.onPrimary,
        ),
        contentPadding = contentPadding,
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = MainActionStyle)
    }
}

/** A dialog's middle action, such as Edit, Options or Share: an outlined pill. */
@Composable
fun DialogSecondaryButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp),
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = outlinedButtonBorder(enabled),
        contentPadding = contentPadding,
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = ActionStyle)
    }
}

/** Cancel, Close or Keep editing: plain text in the on-surface colour, as every designed dialog draws it. */
@Composable
fun DialogDismissButton(
    onClick: () -> Unit,
    label: String = stringResource(R.string.action_cancel),
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = contentPadding,
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = ActionStyle)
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
 * pill (design "Delete day confirmation"). [message] is a plain string, or an [AnnotatedString] when part of it is
 * bold (the file name in *Replace all data*'s confirmation). [spokenMessage], when given, is what TalkBack reads in
 * place of [message], for a message drawn with extra break points (a long file name's zero-width spaces).
 */
@Suppress("LongParameterList") // The dialog's words, its two answers, and how strongly it warns.
@Composable
fun ConfirmDialog(
    title: String,
    message: CharSequence?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    @DrawableRes icon: Int = R.drawable.ic_delete,
    dismissLabel: String = stringResource(R.string.action_cancel),
    spokenMessage: String? = null,
) {
    val spoken = spokenMessage?.let { Modifier.clearAndSetSemantics { text = AnnotatedString(it) } } ?: Modifier
    IronAlertDialog(
        onDismissRequest = onDismiss,
        icon = if (destructive) ({ DestructiveIcon(icon) }) else null,
        title = { Text(title, textAlign = if (destructive) TextAlign.Center else null) },
        text = message?.let { { if (it is AnnotatedString) Text(it, spoken) else Text(it.toString(), spoken) } },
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
    IronAlertDialog(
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

/**
 * One choice in a dialog whose choices each need a sentence (tokens.md "Option cards", design "Restore / Import —
 * states 1"). The whole card is one target, and screen readers read its title and text. The main card is filled with
 * Volt; a [destructive] one is outlined in Ember with an error-container icon circle and, when it
 * [leadsToConfirmation], ends with a chevron and says that a confirmation comes next.
 */
@Composable
fun OptionCard(
    title: String,
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    destructive: Boolean = false,
    leadsToConfirmation: Boolean = false,
) {
    val colors = IronTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val hint = if (leadsToConfirmation) stringResource(R.string.option_asks_to_confirm) else null
    val spoken = stringResource(R.string.sentence_then, title, listOfNotNull(text, hint).joinToString(" "))
    val surface = if (destructive) {
        Modifier.border(1.5.dp, colors.dialogOptionDestructive, shape)
    } else {
        Modifier.background(colors.dialogOptionMain, shape)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(shape)
            .then(surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
            .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = if (leadsToConfirmation) 10.dp else 16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .background(if (destructive) scheme.errorContainer else colors.onVolt, CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = if (destructive) scheme.onErrorContainer else colors.dialogOptionMain,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium
                    .withWeight(if (destructive) FontWeight.Bold else FontWeight.ExtraBold)
                    .copy(letterSpacing = 0.sp),
                color = if (destructive) scheme.onSurface else colors.onVolt,
            )
            Text(
                text,
                style = SmallBodyStyle,
                color = if (destructive) scheme.onSurfaceVariant else colors.onVolt,
            )
        }
        if (leadsToConfirmation) {
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = scheme.onSurface,
                modifier = Modifier.align(Alignment.CenterVertically).size(22.dp),
            )
        }
    }
}

/**
 * Work that has to run to its end (tokens.md "Progress dialog"): a [title], one [status] line and a 6 dp determinate
 * bar with its percentage at the right. It can't be dismissed and has no buttons. The bar is a progress bar to screen
 * readers, named by [title], so they announce how far the work is; [progress] runs from 0 to 1.
 */
@Composable
fun ProgressDialog(title: String, status: String, progress: Float) {
    val colors = IronTheme.colors
    val percent = NumberFormat.getPercentInstance(currentLocale()).format(progress.toDouble())
    IronAlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(status)
                LinearProgressIndicator(
                    progress = { progress },
                    color = colors.progressIndicator,
                    trackColor = colors.progressTrack,
                    // Compose's own 4 dp gap and stop dot, in the fill's colour (tokens.md progress.*).
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .semantics { contentDescription = title },
                )
                Text(
                    percent,
                    style = IronTheme.numerals.sheetCount,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // The bar already tells screen readers the percentage.
                    modifier = Modifier.align(Alignment.End).clearAndSetSemantics {},
                )
            }
        },
        confirmButton = {},
    )
}
