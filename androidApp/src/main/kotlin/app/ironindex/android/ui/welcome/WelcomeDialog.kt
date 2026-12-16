package app.ironindex.android.ui.welcome

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.ironindex.android.R
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.prefs.AppTheme
import app.ironindex.core.prefs.UnitSystem
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * The first-launch welcome (Detail §14, FR-101): Theme (applies at once) and Unit System. OK is refused until a unit
 * system is chosen, and the dialog can't be dismissed any other way.
 */
@Composable
fun WelcomeDialog(currentTheme: AppTheme, onThemeChange: (AppTheme) -> Unit, onConfirm: (UnitSystem) -> Unit) {
    var unitSystem by rememberSaveable { mutableStateOf<UnitSystem?>(null) }
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.welcome_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Section(stringResource(R.string.welcome_theme))
                Choices(
                    options = listOf(
                        AppTheme.LIGHT to stringResource(R.string.welcome_theme_light),
                        AppTheme.DARK to stringResource(R.string.welcome_theme_dark),
                    ),
                    selected = currentTheme,
                    onSelect = onThemeChange,
                )
                Section(stringResource(R.string.welcome_unit_system))
                Choices(
                    options = listOf(
                        UnitSystem.METRIC to stringResource(R.string.welcome_unit_metric),
                        UnitSystem.IMPERIAL to stringResource(R.string.welcome_unit_imperial),
                    ),
                    selected = unitSystem,
                    onSelect = { unitSystem = it },
                )
                Text(
                    text = stringResource(
                        if (unitSystem == null) R.string.welcome_unit_required else R.string.welcome_footer,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_ok),
                onClick = { unitSystem?.let(onConfirm) },
                enabled = unitSystem != null,
            )
        },
    )
}

@Composable
private fun Section(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = IronTheme.colors.uvText,
        modifier = Modifier
            .padding(top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun <T> Choices(options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IronTheme.spacing.touchTarget)
                    .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value) }),
            ) {
                RadioButton(selected = value == selected, onClick = null, colors = IronComponentColors.radioButton())
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}
