package app.liftmatrix.android.ui.exercises

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.ConfirmWithCheckboxDialog
import app.liftmatrix.core.data.DeleteImpact

/**
 * Deleting an exercise (Detail §5): the dialog lists what else goes, naming only the counts above 0, and needs a
 * ticked "cannot be undone" box whenever anything does. A never-used exercise gets a plain confirmation.
 */
@Composable
fun DeleteExerciseDialog(name: String, impact: DeleteImpact, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val title = stringResource(R.string.delete_exercise_title, name)
    if (impact.removesAnything) {
        ConfirmWithCheckboxDialog(
            title = title,
            message = deleteImpactMessage(impact),
            checkboxLabel = stringResource(R.string.delete_cannot_be_undone),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    } else {
        ConfirmDialog(
            title = title,
            message = null,
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            destructive = true,
        )
    }
}

/** "This also deletes:" and one line per count above 0 (Detail §5). Shared with the category delete. */
@Composable
fun deleteImpactMessage(impact: DeleteImpact, ofCategory: Boolean = false): String {
    val routines = if (ofCategory) R.plurals.delete_impact_routines_category else R.plurals.delete_impact_routines
    val lines = buildList {
        if (impact.exercises > 0) add(count(R.plurals.delete_impact_exercises, impact.exercises))
        if (impact.workouts > 0) add(count(R.plurals.delete_impact_workouts, impact.workouts))
        if (impact.routines > 0) add(count(routines, impact.routines))
        if (impact.goals > 0) add(count(R.plurals.delete_impact_goals, impact.goals))
        if (impact.graphFavourites > 0) add(count(R.plurals.delete_impact_graph_favourites, impact.graphFavourites))
    }
    val bullets = lines.map { stringResource(R.string.bullet_line, it) }
    return (listOf(stringResource(R.string.delete_impact_intro).trimEnd()) + bullets).joinToString("\n")
}

@Composable
private fun count(id: Int, value: Long): String = pluralStringResource(id, value.toInt(), value.toInt())
