package app.ironindex.android.ui.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.components.ConfirmWithCheckboxDialog
import app.ironindex.android.ui.components.ReorderableList
import app.ironindex.android.ui.exercises.CategoryDot
import app.ironindex.android.ui.exercises.CategoryFilter
import app.ironindex.android.ui.exercises.deleteImpactMessage
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.prefs.CategorySortOrder

/**
 * The categories screen (Detail §5), opened from the exercise list. Tapping a row shows its exercises; Favourites is a
 * pseudo-row while any exercise is a favourite. Row menu: Edit, Delete. Categories are added only from the exercise
 * edit screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryListScreen(viewModel: CategoryListViewModel, onBack: () -> Unit, onChoose: (CategoryFilter) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reordering = viewModel.reordering
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            if (reordering != null) {
                TopAppBar(
                    title = { Text(stringResource(R.string.categories_reorder)) },
                    navigationIcon = {
                        IconButton(onClick = viewModel::cancelReorder) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_cancel))
                        }
                    },
                    actions = {
                        TextButton(onClick = viewModel::saveReorder, colors = IronComponentColors.textButton()) {
                            Text(stringResource(R.string.action_save))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.categories_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                        }
                    },
                    actions = { ListActions(state, viewModel) },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (reordering != null) {
                ReorderContent(reordering, viewModel)
            } else {
                CategoryList(state, onChoose, onEdit = { editing = it.id }, onDelete = viewModel::askToDelete)
            }
        }
    }

    editing?.let { id ->
        val existing = state.rows.firstOrNull { it.category.id == id }?.category
        if (existing != null) {
            CategoryEditDialog(
                existing = existing,
                others = state.rows.map { it.category },
                defaultColour = existing.colour,
                onSave = { name, colour -> viewModel.update(id, name, colour) },
                onSaved = { editing = null },
                onDismiss = { editing = null },
            )
        }
    }
    viewModel.pendingDelete?.let { pending ->
        val title = stringResource(R.string.delete_category_title, pending.category.displayName)
        // The checkbox is needed whenever the category has exercises (Detail §5).
        if (pending.impact.exercises > 0) {
            ConfirmWithCheckboxDialog(
                title = title,
                message = deleteImpactMessage(pending.impact, ofCategory = true),
                checkboxLabel = stringResource(R.string.delete_cannot_be_undone),
                confirmLabel = stringResource(R.string.action_delete),
                onConfirm = viewModel::confirmDelete,
                onDismiss = viewModel::cancelDelete,
            )
        } else {
            ConfirmDialog(
                title = title,
                message = null,
                confirmLabel = stringResource(R.string.action_delete),
                onConfirm = viewModel::confirmDelete,
                onDismiss = viewModel::cancelDelete,
                destructive = true,
            )
        }
    }
}

@Composable
private fun ListActions(state: CategoryListState, viewModel: CategoryListViewModel) {
    var menu by remember { mutableStateOf(false) }
    IconButton(onClick = viewModel::startReorder) {
        Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.categories_reorder))
    }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.categories_more))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.categories_colours)) },
                trailingIcon = {
                    Checkbox(
                        checked = state.showColours,
                        onCheckedChange = null,
                        colors = IronComponentColors.checkbox(),
                    )
                },
                onClick = {
                    viewModel.setShowColours(!state.showColours)
                    menu = false
                },
            )
        }
    }
}

@Composable
private fun CategoryList(
    state: CategoryListState,
    onChoose: (CategoryFilter) -> Unit,
    onEdit: (CategoryInfo) -> Unit,
    onDelete: (CategoryInfo) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        if (state.hasFavourites) {
            item(key = "favourites") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = IronTheme.spacing.listRowOneLine)
                        .clickable { onChoose(CategoryFilter.Favourites) }
                        .padding(horizontal = 20.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_star_filled), contentDescription = null, Modifier.size(20.dp))
                    Spacer(Modifier.size(12.dp))
                    Text(stringResource(R.string.picker_favourites), style = MaterialTheme.typography.bodyLarge)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainer)
            }
        }
        items(state.rows, key = { it.category.id }) { row ->
            CategoryRowView(
                row = row,
                showColour = state.showColours,
                onClick = { onChoose(CategoryFilter.Category(row.category.id)) },
                onEdit = { onEdit(row.category) },
                onDelete = { onDelete(row.category) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainer)
        }
    }
}

@Composable
private fun CategoryRowView(
    row: CategoryRow,
    showColour: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.listRowTwoLines)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp),
    ) {
        if (showColour) {
            CategoryDot(row.category.colour, size = 20)
            Spacer(Modifier.size(12.dp))
        }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(row.category.displayName, style = MaterialTheme.typography.bodyLarge)
            Text(
                pluralStringResource(R.plurals.categories_exercise_count, row.exercises, row.exercises),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    painterResource(R.drawable.ic_more_vert),
                    stringResource(R.string.picker_row_options, row.category.displayName),
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) },
                    onClick = {
                        menu = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(painterResource(R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        menu = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/** Reorder: choose Alphabetical or Manual; Manual lists the categories with drag handles and Move up / down. */
@Composable
private fun ReorderContent(reordering: Reordering, viewModel: CategoryListViewModel) {
    Column(Modifier.fillMaxSize()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin, vertical = 8.dp),
        ) {
            listOf(
                CategorySortOrder.ALPHABETICAL to R.string.categories_alphabetical,
                CategorySortOrder.MANUAL to R.string.categories_manual,
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = reordering.order == mode,
                    onClick = { viewModel.chooseReorderMode(mode) },
                    label = { Text(stringResource(label)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
                )
            }
        }
        if (reordering.order == CategorySortOrder.ALPHABETICAL) {
            Text(
                stringResource(R.string.categories_alphabetical_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin, vertical = 8.dp),
            )
        } else {
            ReorderableList(
                items = reordering.manual,
                key = { it.id },
                onMove = viewModel::move,
                contentPadding = PaddingValues(bottom = 24.dp),
            ) { category, _, handle, moveActions ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = IronTheme.spacing.listRowOneLine)
                        .then(moveActions),
                ) {
                    handle()
                    Text(
                        category.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}
