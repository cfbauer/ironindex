package app.liftmatrix.android.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBoxScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.MenuItemStyle

/*
 * Menus as tokens.md (Elevation) and the Home "day options" design draw them: surfaceContainerHighest in dark and
 * surfaceContainerLowest (white) in light, 16 dp corners, Material's level 2 shadow; items 48 dp tall with a 15 sp
 * regular label and a 20 dp icon. Every dropdown menu in the app goes through these.
 */

@Composable
@ReadOnlyComposable
fun menuContainerColor(): Color = with(MaterialTheme.colorScheme) {
    if (IronTheme.colors.isDark) surfaceContainerHighest else surfaceContainerLowest
}

/**
 * Where a menu opened from a top bar's ⋮ sits (Home design): 4 dp below the button and 8 dp from the screen's edge,
 * so 60 dp from the top of a 64 dp bar whose ⋮ is 4 dp in.
 */
val TopBarMenuOffset: DpOffset = DpOffset(x = (-4).dp, y = 4.dp)

/** A dropdown menu drawn on the menu container, [offset] from its anchor's bottom edge. */
@Composable
fun IronDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        shape = MaterialTheme.shapes.large,
        containerColor = menuContainerColor(),
        content = content,
    )
}

/** The menu of an [androidx.compose.material3.ExposedDropdownMenuBox] (a picker field), drawn like every other menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExposedDropdownMenuBoxScope.IronExposedDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.large,
        containerColor = menuContainerColor(),
        content = content,
    )
}

/**
 * One menu item: [text] in 15 sp regular onSurface, or error when [destructive], with an optional 20 dp leading [icon]
 * in the same colour. Disabled items keep Material's faded colours.
 */
@Composable
fun IronMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colour = with(MaterialTheme.colorScheme) { if (destructive) error else onSurface }
    DropdownMenuItem(
        text = { Text(text, style = MenuItemStyle) },
        onClick = onClick,
        modifier = modifier,
        leadingIcon = icon?.let { id ->
            { Icon(painterResource(id), contentDescription = null, modifier = Modifier.size(MENU_ICON_SIZE)) }
        },
        trailingIcon = trailingIcon,
        enabled = enabled,
        colors = MenuDefaults.itemColors(textColor = colour, leadingIconColor = colour),
    )
}

/**
 * The ⋮ button that opens a menu, named [description]. While its menu is [open] it sits on a surfaceContainerHighest
 * circle, so it's clear which button the menu belongs to (Home design, day options and selection mode).
 */
@Composable
fun MoreButton(description: String, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (open) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
        ),
        // The circle fills the whole 48 dp target, as the design draws it (Material's is 40 dp).
        modifier = modifier.size(IronTheme.spacing.touchTarget),
    ) {
        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = description)
    }
}

private val MENU_ICON_SIZE = 20.dp
