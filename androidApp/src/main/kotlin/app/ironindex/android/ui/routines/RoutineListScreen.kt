package app.ironindex.android.ui.routines

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.withWeight
import app.ironindex.core.data.RoutineSummary

/**
 * The routine list (Detail §6, design "Routines — states"): routines A–Z ignoring case, each with its day and
 * exercise counts and a menu of Edit, Copy and Delete; *New routine*; and an empty state. Routines aren't reordered by
 * hand.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineListScreen(viewModel: RoutineListViewModel, actions: RoutineListActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var copying by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val resources = LocalResources.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.routines_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.routines.isNotEmpty()) {
                val fabLabel = stringResource(R.string.routines_new)
                ExtendedFloatingActionButton(
                    onClick = actions.onNew,
                    // The extended FAB hides its text from TalkBack and is announced by the icon's description.
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = fabLabel) },
                    text = { Text(fabLabel) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        when {
            !state.loaded -> Box(Modifier.padding(padding))
            state.routines.isEmpty() -> EmptyRoutines(onNew = actions.onNew, modifier = Modifier.padding(padding))
            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = IronTheme.spacing.screenMargin,
                    end = IronTheme.spacing.screenMargin,
                    top = 4.dp,
                    bottom = IronTheme.spacing.homeListBottomSpace,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                items(state.routines, key = { it.id }) { routine ->
                    val edit = stringResource(R.string.action_edit)
                    val delete = stringResource(R.string.action_delete)
                    RoutineRow(
                        routine = routine,
                        onOpen = { actions.onOpen(routine.id) },
                        menu = listOf(
                            MenuChoice(edit, R.drawable.ic_edit) { actions.onEdit(routine.id) },
                            MenuChoice(stringResource(R.string.routine_copy), R.drawable.ic_content_copy) {
                                copying = routine.id
                            },
                            MenuChoice(delete, R.drawable.ic_delete, destructive = true) {
                                deleting = routine.id
                            },
                        ),
                    )
                }
            }
        }
    }

    copying?.let { id ->
        val routine = state.routines.firstOrNull { it.id == id } ?: return@let
        NameDialog(
            title = stringResource(R.string.routine_copy_title),
            label = stringResource(R.string.routine_name),
            initial = stringResource(R.string.routine_copy_default_name, routine.name),
            onSave = { name ->
                viewModel.copy(id, name).also { problem ->
                    if (problem == null) {
                        copying = null
                        val message = resources.getString(R.string.routine_copied, name.trim())
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { copying = null },
        )
    }
    deleting?.let { id ->
        val routine = state.routines.firstOrNull { it.id == id } ?: return@let
        ConfirmDialog(
            title = stringResource(R.string.routine_delete_title, routine.name),
            message = stringResource(R.string.routine_delete_message),
            confirmLabel = stringResource(R.string.routine_delete_routine),
            destructive = true,
            onConfirm = {
                viewModel.delete(id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RoutineRow(routine: RoutineSummary, onOpen: () -> Unit, menu: List<MenuChoice>) {
    val dayCount = routine.days.toInt()
    val exerciseCount = routine.exercises.toInt()
    val days = pluralStringResource(R.plurals.routine_days_count, dayCount, dayCount)
    val exercises = pluralStringResource(R.plurals.exercises_count, exerciseCount, exerciseCount)
    Surface(color = IronTheme.colors.ironCard, shape = RoundedCornerShape(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 72.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                    .clickable(onClick = onOpen)
                    .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Text(routine.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.routine_summary, days, exercises),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OverflowMenu(description = stringResource(R.string.routine_more, routine.name), choices = menu)
        }
    }
}

@Composable
private fun EmptyRoutines(onNew: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        modifier = modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, bottom = 60.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .background(IronTheme.colors.ironCard, RoundedCornerShape(24.dp)),
        ) {
            Icon(
                painterResource(R.drawable.ic_checklist),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp),
            )
        }
        Text(
            stringResource(R.string.routines_empty_title),
            style = MaterialTheme.typography.titleLarge.withWeight(FontWeight.Bold),
        )
        Text(
            stringResource(R.string.routines_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onNew,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.padding(top = 8.dp).heightIn(min = IronTheme.spacing.primaryButton),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(
                stringResource(R.string.routines_new),
                style = MaterialTheme.typography.labelLarge.withWeight(FontWeight.ExtraBold),
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}
