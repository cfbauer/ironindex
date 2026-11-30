package app.ironindex.android.ui.exercises

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import app.ironindex.android.R

/** The exercise row's ⋮ actions (Detail §5). */
data class RowMenuActions(
    val onEdit: () -> Unit,
    val onHistory: () -> Unit,
    val onFavourite: () -> Unit,
    val onDelete: () -> Unit,
)

/** Edit, History, Favourite / Unfavourite and Delete, on the full exercise list only (Detail §5). */
@Composable
fun RowMenu(row: PickerRow, actions: RowMenuActions) {
    var open by remember { mutableStateOf(false) }
    fun pick(action: () -> Unit) {
        open = false
        action()
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.picker_row_options, row.name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) },
                onClick = { pick(actions.onEdit) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.picker_history)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_history), null) },
                onClick = { pick(actions.onHistory) },
            )
            DropdownMenuItem(
                text = {
                    val label = if (row.isFavourite) R.string.picker_unfavourite else R.string.picker_favourite
                    Text(stringResource(label))
                },
                leadingIcon = {
                    Icon(painterResource(if (row.isFavourite) R.drawable.ic_star else R.drawable.ic_star_filled), null)
                },
                onClick = { pick(actions.onFavourite) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = { pick(actions.onDelete) },
            )
        }
    }
}
