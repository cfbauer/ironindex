package app.liftmatrix.android.ui.exercises

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.liftmatrix.android.ui.components.MoreButton
import app.liftmatrix.android.ui.components.IronMenuItem
import app.liftmatrix.android.ui.components.IronDropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R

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
        MoreButton(
            description = stringResource(R.string.picker_row_options, row.name),
            open = open,
            onClick = { open = true },
        )
        IronDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            IronMenuItem(
                text = stringResource(R.string.action_edit),
                icon = R.drawable.ic_edit,
                onClick = { pick(actions.onEdit) },
            )
            IronMenuItem(
                text = stringResource(R.string.picker_history),
                icon = R.drawable.ic_history,
                onClick = { pick(actions.onHistory) },
            )
            IronMenuItem(
                text = stringResource(if (row.isFavourite) R.string.picker_unfavourite else R.string.picker_favourite),
                icon = if (row.isFavourite) R.drawable.ic_star else R.drawable.ic_star_filled,
                onClick = { pick(actions.onFavourite) },
            )
            IronMenuItem(
                text = stringResource(R.string.action_delete),
                icon = R.drawable.ic_delete,
                destructive = true,
                onClick = { pick(actions.onDelete) },
            )
        }
    }
}
