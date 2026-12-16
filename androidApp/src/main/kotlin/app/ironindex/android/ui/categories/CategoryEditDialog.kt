package app.ironindex.android.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.exercises.nameProblemText
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.data.NameProblem
import app.ironindex.core.data.NameSaveResult
import app.ironindex.core.domain.colour.CategoryPalette
import app.ironindex.core.domain.colour.ColourSimilarity
import app.ironindex.core.domain.colour.DisplayColour
import kotlinx.coroutines.launch
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * New or edit category (Detail §5, data-model.md Category): a name and one of the 20 palette colours, drawn in this
 * theme's display colours. A colour another category already uses, or one hard to tell apart from it, is a hint, not
 * an error. A new category starts on [defaultColour], the first unused palette colour. [onSave] runs off the main
 * thread and reports a name problem, which is shown under the field.
 */
@Composable
fun CategoryEditDialog(
    existing: CategoryInfo?,
    others: List<CategoryInfo>,
    defaultColour: Int,
    onSave: suspend (name: String, colour: Int) -> NameSaveResult,
    onSaved: (id: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val name = rememberTextFieldState(existing?.name.orEmpty())
    var colour by rememberSaveable { mutableIntStateOf(existing?.colour ?: defaultColour) }
    var problem by rememberSaveable { mutableStateOf<NameProblem?>(null) }
    val scope = rememberCoroutineScope()
    val elsewhere = others.filter { it.id != existing?.id }

    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.category_new else R.string.category_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    state = name,
                    label = { Text(stringResource(R.string.category_name)) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    isError = problem != null,
                    supportingText = problem?.let { { Text(nameProblemText(it)) } },
                    colors = IronComponentColors.outlinedTextField(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.category_colour),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                ColourGrid(selected = colour, onPick = { colour = it })
                colourHint(colour, elsewhere)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_save),
                onClick = {
                    scope.launch {
                        when (val result = onSave(name.text.toString(), colour)) {
                            is NameSaveResult.Saved -> onSaved(result.id)
                            is NameSaveResult.Rejected -> problem = result.problem
                        }
                    }
                },
            )
        },
        dismissButton = {
            DialogDismissButton(onClick = onDismiss)
        },
    )
}

/** "Back already uses this colour" or "Hard to tell apart from Back" (docs/design/tokens.md), or null. */
@Composable
private fun colourHint(colour: Int, others: List<CategoryInfo>): String? {
    val same = others.firstOrNull { it.colour == colour }
    val close = others.firstOrNull { ColourSimilarity.hardToTellApart(it.colour, colour) }
    return when {
        same != null -> stringResource(R.string.category_colour_in_use, same.displayName)
        close != null -> stringResource(R.string.category_colour_close, close.displayName)
        else -> null
    }
}

@Composable
private fun ColourGrid(selected: Int, onPick: (Int) -> Unit) {
    val dark = IronTheme.colors.isDark
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        maxItemsInEachRow = COLUMNS,
        modifier = Modifier.selectableGroup(),
    ) {
        CategoryPalette.COLOURS.forEachIndexed { index, stored ->
            val isSelected = stored == selected
            val description = stringResource(R.string.category_colour_option, index + 1, CategoryPalette.COLOURS.size)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(IronTheme.spacing.touchTarget)
                    .clip(IronTheme.shapes.full)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onPick(stored) })
                    .semantics { contentDescription = description },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(SWATCH.dp)
                        .clip(IronTheme.shapes.full)
                        .background(Color(DisplayColour.forTheme(stored, dark)))
                        .then(
                            if (isSelected) {
                                Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, IronTheme.shapes.full)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (isSelected) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(CHECK.dp)
                                .clip(IronTheme.shapes.full)
                                .background(MaterialTheme.colorScheme.surface),
                        )
                    }
                }
            }
        }
    }
}

private const val COLUMNS = 5
private const val SWATCH = 38
private const val CHECK = 20
