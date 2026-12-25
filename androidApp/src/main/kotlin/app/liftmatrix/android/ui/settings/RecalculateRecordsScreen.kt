package app.liftmatrix.android.ui.settings

import androidx.compose.runtime.getValue
import app.liftmatrix.android.ui.components.outlinedButtonBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.theme.IronTheme

/**
 * Settings › Calculate Personal Records (Detail §12, §14.1): *Tap To Calculate*, progress by exercise, then *Records
 * Calculated*. With [startNow] (Track Personal Records was just turned on and the user chose to calculate) it starts
 * without the tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecalculateRecordsScreen(viewModel: RecalculateRecordsViewModel, startNow: Boolean, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        if (startNow && viewModel.state.value == RecalculateState.Ready) viewModel.calculate()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_calculate_records)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp),
        ) {
            Badge(if (state == RecalculateState.Calculated) R.drawable.ic_check else R.drawable.ic_emoji_events)
            Spacer(Modifier.size(16.dp))
            when (val shown = state) {
                RecalculateState.Ready -> Ready(onCalculate = viewModel::calculate)
                is RecalculateState.Calculating -> Calculating(shown)
                RecalculateState.Calculated -> Calculated(onDone = onBack)
            }
        }
    }
}

@Composable
private fun Badge(icon: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(72.dp).clip(IronTheme.shapes.ironCard).background(IronTheme.colors.ironCard),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun Ready(onCalculate: () -> Unit) {
    Message(stringResource(R.string.records_intro))
    Spacer(Modifier.size(24.dp))
    Button(
        onClick = onCalculate,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) { Text(stringResource(R.string.records_tap_to_calculate)) }
}

@Composable
private fun Calculating(state: RecalculateState.Calculating) {
    val text = if (state.total == 0) {
        stringResource(R.string.records_calculating_start)
    } else {
        pluralStringResource(R.plurals.records_calculating, state.total, state.done, state.total)
    }
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Spacer(Modifier.size(16.dp))
    // The progress dialog's bar: 6 dp, progress.* colours, round ends, Compose's 4 dp gap (and, once the count is
    // known, its stop dot; tokens.md progress.*).
    val colors = IronTheme.colors
    val bar = Modifier.fillMaxWidth().height(6.dp)
    if (state.total == 0) {
        LinearProgressIndicator(
            modifier = bar,
            color = colors.progressIndicator,
            trackColor = colors.progressTrack,
            strokeCap = StrokeCap.Round,
        )
    } else {
        LinearProgressIndicator(
            progress = { state.done.toFloat() / state.total },
            modifier = bar,
            color = colors.progressIndicator,
            trackColor = colors.progressTrack,
            strokeCap = StrokeCap.Round,
        )
    }
}

@Composable
private fun Calculated(onDone: () -> Unit) {
    Text(
        stringResource(R.string.records_calculated),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
    Spacer(Modifier.size(8.dp))
    Message(stringResource(R.string.records_calculated_message))
    Spacer(Modifier.size(24.dp))
    OutlinedButton(
        onClick = onDone,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = outlinedButtonBorder(),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) { Text(stringResource(R.string.action_done)) }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
