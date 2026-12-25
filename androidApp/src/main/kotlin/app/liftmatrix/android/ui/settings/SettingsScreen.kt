package app.liftmatrix.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.platform.rememberNotificationPermissionRequest
import app.liftmatrix.android.ui.backup.BackupDialog
import app.liftmatrix.android.ui.backup.ExportDialog
import app.liftmatrix.android.ui.backup.rememberRestoreFlow
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.UnitSystem
import org.koin.compose.koinInject
import java.text.NumberFormat
import java.time.temporal.WeekFields

/** Which choice dialog is open. */
private enum class SettingsChoice { THEME, UNIT_SYSTEM, WEEK_START, INCREMENT }

/** Which Data dialog is open. */
private enum class DataDialog { BACKUP, EXPORT }

private const val MONDAY = 1
private const val SATURDAY = 6
private const val SUNDAY = 7

/** The volume slider's stops between 0 and 100%: one every 10%. */
private const val VOLUME_STEPS = 9

/**
 * Settings (Detail §14.1): General; Rest Timer (Detail §4.5); and Data with Backup, Restore / Import, Spreadsheet
 * Export, Calculate Personal Records and Delete Workout History. Turning Track Personal Records on offers to calculate
 * records now. Other holds Privacy policy (T188), which opens in the browser, and About (T293); Automatic Backup
 * arrives with its story.
 */
@Suppress("LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenHomeSettings: () -> Unit,
    onCalculateRecords: (startNow: Boolean) -> Unit,
    onDeleteHistory: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var choice by rememberSaveable { mutableStateOf<SettingsChoice?>(null) }
    var offerCalculate by rememberSaveable { mutableStateOf(false) }
    var dataDialog by rememberSaveable { mutableStateOf<DataDialog?>(null) }
    val restore = rememberRestoreFlow()
    val context = LocalContext.current
    val localeFirstDay = WeekFields.of(currentLocale()).firstDayOfWeek.value
    val weekStart = settings.firstDayOfWeek ?: PrefKeys.firstDayOfWeekFor(localeFirstDay)
    val weightSymbol = if (settings.unitSystem == UnitSystem.IMPERIAL) "lbs" else "kg"

    val themes = listOf(
        AppTheme.LIGHT to stringResource(R.string.settings_theme_light),
        AppTheme.DARK to stringResource(R.string.settings_theme_dark),
    )
    val units = listOf(
        UnitSystem.METRIC to stringResource(R.string.settings_unit_metric),
        UnitSystem.IMPERIAL to stringResource(R.string.settings_unit_imperial),
    )
    val weekDays = listOf(
        MONDAY to stringResource(R.string.settings_week_monday),
        SUNDAY to stringResource(R.string.settings_week_sunday),
        SATURDAY to stringResource(R.string.settings_week_saturday),
    )
    val increments = PrefKeys.WEIGHT_INCREMENTS.map { value ->
        val number = viewModel.numbers.format(value, 2)
        value to stringResource(R.string.settings_weight_increment_value, number, weightSymbol)
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.settings_title),
                    modifier = Modifier.padding(start = IronTheme.spacing.topLevelTitleInset),
                )
            },
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = IronTheme.spacing.screenMargin)
                .padding(bottom = 16.dp),
        ) {
            SettingsSection(stringResource(R.string.settings_general)) {
                ValueRow(
                    title = stringResource(R.string.settings_theme),
                    value = themes.label(settings.theme),
                    onClick = { choice = SettingsChoice.THEME },
                )
                RowDivider()
                ValueRow(
                    title = stringResource(R.string.settings_unit_system),
                    value = units.label(settings.unitSystem),
                    onClick = { choice = SettingsChoice.UNIT_SYSTEM },
                )
                RowDivider()
                ValueRow(
                    title = stringResource(R.string.settings_week_start),
                    value = weekDays.label(weekStart),
                    onClick = { choice = SettingsChoice.WEEK_START },
                )
                RowDivider()
                ValueRow(
                    title = stringResource(R.string.settings_weight_increment),
                    value = increments.label(settings.effectiveIncrement),
                    onClick = { choice = SettingsChoice.INCREMENT },
                )
                RowDivider()
                ValueRow(
                    title = stringResource(R.string.settings_home),
                    value = stringResource(R.string.settings_home_summary),
                    onClick = onOpenHomeSettings,
                )
                RowDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_track_records),
                    summary = stringResource(R.string.settings_track_records_summary),
                    checked = settings.trackPersonalRecords,
                    onChange = { track ->
                        viewModel.setTrackPersonalRecords(track)
                        if (track) offerCalculate = true
                    },
                )
                RowDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_mark_complete),
                    summary = stringResource(R.string.settings_mark_complete_summary),
                    checked = settings.markSetsComplete,
                    onChange = viewModel::setMarkSetsComplete,
                )
                RowDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_auto_select),
                    summary = stringResource(R.string.settings_auto_select_summary),
                    checked = settings.autoSelectNextSet,
                    onChange = viewModel::setAutoSelectNextSet,
                )
                RowDivider()
                SwitchRow(
                    title = stringResource(R.string.settings_keep_screen_on),
                    summary = stringResource(R.string.settings_keep_screen_on_summary),
                    checked = settings.keepScreenOn,
                    onChange = viewModel::setKeepScreenOn,
                )
            }
            RestTimerSection(viewModel)
            SettingsSection(stringResource(R.string.settings_data)) {
                DataRow(
                    icon = R.drawable.ic_download,
                    title = stringResource(R.string.settings_backup),
                    summary = stringResource(R.string.settings_backup_summary),
                    onClick = { dataDialog = DataDialog.BACKUP },
                )
                RowDivider()
                DataRow(
                    icon = R.drawable.ic_upload,
                    title = stringResource(R.string.settings_restore),
                    summary = stringResource(R.string.settings_restore_summary),
                    onClick = restore,
                )
                RowDivider()
                DataRow(
                    icon = R.drawable.ic_table,
                    title = stringResource(R.string.settings_export),
                    summary = stringResource(R.string.settings_export_summary),
                    onClick = { dataDialog = DataDialog.EXPORT },
                )
                RowDivider()
                DataRow(
                    icon = R.drawable.ic_emoji_events,
                    title = stringResource(R.string.settings_calculate_records),
                    summary = stringResource(R.string.settings_calculate_records_summary),
                    onClick = { onCalculateRecords(false) },
                )
                RowDivider()
                DataRow(
                    icon = R.drawable.ic_delete,
                    title = stringResource(R.string.delete_history_title),
                    summary = stringResource(R.string.delete_history_summary_row),
                    onClick = onDeleteHistory,
                    destructive = true,
                )
            }
            SettingsSection(stringResource(R.string.settings_other)) {
                DataRow(
                    icon = R.drawable.ic_privacy_tip,
                    title = stringResource(R.string.privacy_policy_title),
                    summary = stringResource(R.string.privacy_policy_summary),
                    onClick = { openLink(context, PRIVACY_POLICY_URL) },
                    onClickLabel = stringResource(R.string.link_open_in_browser),
                )
                RowDivider()
                DataRow(
                    icon = R.drawable.ic_info,
                    title = stringResource(R.string.about_title),
                    summary = versionText(remember(context) { appVersion(context) }),
                    onClick = onOpenAbout,
                )
            }
        }
    }

    if (offerCalculate) {
        ConfirmDialog(
            title = stringResource(R.string.records_offer_title),
            message = stringResource(R.string.records_offer_message),
            confirmLabel = stringResource(R.string.records_offer_confirm),
            onConfirm = {
                offerCalculate = false
                onCalculateRecords(true)
            },
            onDismiss = { offerCalculate = false },
        )
    }

    when (dataDialog) {
        DataDialog.BACKUP -> BackupDialog(onDismiss = { dataDialog = null })
        DataDialog.EXPORT -> ExportDialog(onDismiss = { dataDialog = null })
        null -> Unit
    }

    val dismiss = { choice = null }
    when (choice) {
        SettingsChoice.THEME -> ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            note = stringResource(R.string.settings_theme_restart),
            options = themes,
            selected = settings.theme,
            onSelect = viewModel::setTheme,
            onDismiss = dismiss,
        )
        SettingsChoice.UNIT_SYSTEM -> ChoiceDialog(
            title = stringResource(R.string.settings_unit_system),
            options = units,
            selected = settings.unitSystem,
            onSelect = viewModel::setUnitSystem,
            onDismiss = dismiss,
        )
        SettingsChoice.WEEK_START -> ChoiceDialog(
            title = stringResource(R.string.settings_week_start),
            options = weekDays,
            selected = weekStart,
            onSelect = viewModel::setFirstDayOfWeek,
            onDismiss = dismiss,
        )
        SettingsChoice.INCREMENT -> ChoiceDialog(
            title = stringResource(R.string.settings_weight_increment),
            note = stringResource(R.string.settings_weight_increment_note),
            options = increments,
            selected = settings.effectiveIncrement,
            onSelect = viewModel::setWeightIncrement,
            onDismiss = dismiss,
        )
        null -> Unit
    }
}

/** Home Screen Settings (Detail §14.1): Skip Empty Dates asks before Home restarts on today; Confirm Exit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreenSettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var confirmSkip by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_home)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                }
            },
        )
        SettingsSection(
            title = null,
            modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin).padding(top = 8.dp),
        ) {
            SwitchRow(
                title = stringResource(R.string.settings_skip_empty),
                summary = stringResource(R.string.settings_skip_empty_summary),
                checked = settings.skipEmptyDates,
                onChange = { confirmSkip = it },
            )
            RowDivider()
            SwitchRow(
                title = stringResource(R.string.settings_confirm_exit),
                summary = stringResource(R.string.settings_confirm_exit_summary),
                checked = settings.confirmExit,
                onChange = viewModel::setConfirmExit,
            )
        }
    }
    confirmSkip?.let { skip ->
        ConfirmDialog(
            title = stringResource(R.string.settings_skip_empty),
            message = stringResource(R.string.settings_skip_empty_restart),
            confirmLabel = stringResource(R.string.settings_restart),
            onConfirm = {
                viewModel.setSkipEmptyDates(skip)
                confirmSkip = null
            },
            onDismiss = { confirmSkip = null },
        )
    }
}

/**
 * Settings › Rest Timer (Detail §4.5, §14): Auto Start, Vibrate, Sound and the beep's Volume. A rest that starts by
 * itself never passes the dialog's *Start*, where notification permission is asked for, so turning Auto Start on asks
 * instead (Android 13 and later).
 */
@Composable
private fun RestTimerSection(viewModel: SettingsViewModel) {
    val settings by viewModel.restTimer.collectAsStateWithLifecycle()
    val askForNotifications = rememberNotificationPermissionRequest(koinInject())
    SettingsSection(stringResource(R.string.settings_rest_timer)) {
        SwitchRow(
            title = stringResource(R.string.settings_rest_auto_start),
            summary = stringResource(R.string.settings_rest_auto_start_summary),
            checked = settings.autoStart,
            onChange = { on ->
                viewModel.setRestAutoStart(on)
                if (on) askForNotifications()
            },
        )
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.settings_rest_vibrate),
            summary = stringResource(R.string.settings_rest_vibrate_summary),
            checked = settings.vibrate,
            onChange = viewModel::setRestVibrate,
        )
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.settings_rest_sound),
            summary = stringResource(R.string.settings_rest_sound_summary),
            checked = settings.sound,
            onChange = viewModel::setRestSound,
        )
        RowDivider()
        VolumeRow(volume = settings.volume, enabled = settings.sound, onChange = viewModel::setRestVolume)
    }
}

/**
 * The finish beep's volume, 0–100% in steps of 10, usable while Sound is on. It is saved when the slider is let go,
 * and the beep plays at the new level.
 */
@Composable
private fun VolumeRow(volume: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: volume
    val title = stringResource(R.string.settings_rest_volume)
    val locale = currentLocale()
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }
    val content = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
            .padding(horizontal = ROW_PADDING_HORIZONTAL)
            .padding(top = ROW_PADDING_VERTICAL),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = content, modifier = Modifier.weight(1f))
            Text(
                percent.format(shown),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let(onChange)
                dragging = null
            },
            enabled = enabled,
            steps = VOLUME_STEPS,
            colors = IronComponentColors.slider(),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

private fun <T> List<Pair<T, String>>.label(value: T): String = firstOrNull { it.first == value }?.second.orEmpty()

@Suppress("LongParameterList")
@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
) {
    IronAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IronTheme.spacing.touchTarget)
                            .selectable(
                                selected = value == selected,
                                role = Role.RadioButton,
                                onClick = {
                                    if (value != selected) onSelect(value)
                                    onDismiss()
                                },
                            ),
                    ) {
                        RadioButton(
                            selected = value == selected,
                            onClick = null,
                            colors = IronComponentColors.radioButton(),
                        )
                        Text(
                            label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
                if (note != null) {
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            DialogDismissButton(onClick = onDismiss)
        },
    )
}
