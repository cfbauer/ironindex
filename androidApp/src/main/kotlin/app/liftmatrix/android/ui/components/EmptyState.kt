package app.liftmatrix.android.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.DayTitleStyle
import app.liftmatrix.android.ui.theme.EmptyCardTitleStyle
import app.liftmatrix.android.ui.theme.EmptyMessageStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.LargeMainActionStyle
import app.liftmatrix.android.ui.theme.MainActionStyle

/*
 * Empty states as the comps draw them, shared so they stay alike (designs Selection "No matches", History "No history
 * yet", Routines "No routines yet", Calendar "No workouts yet").
 */

/**
 * What a screen shows when it has nothing to list: a 72 dp [icon] tile, a 20 sp [title], a 14 sp [message] and an
 * [action] (an [EmptyStateButton] or [EmptyStateOutlinedButton]), centred, 12 dp apart and 8 dp more above the action.
 * The title is a heading.
 *
 * As a [card] it is Calendar's: no icon, on a 24 dp card with 20 dp padding, an 18 sp title and 10 dp gaps.
 * [modifier] places it: a full-screen one centres itself in the height it is given.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    card: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val surface = if (card) {
        Modifier.clip(IronTheme.shapes.ironCard).background(IronTheme.colors.ironCard).padding(20.dp)
    } else {
        Modifier
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (card) 10.dp else 12.dp, Alignment.CenterVertically),
        modifier = modifier.then(surface),
    ) {
        if (icon != null) IconTile(icon)
        Text(
            title,
            style = if (card) EmptyCardTitleStyle else DayTitleStyle,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            message,
            style = EmptyMessageStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) Box(Modifier.padding(top = if (card) 0.dp else 8.dp)) { action() }
    }
}

@Composable
private fun IconTile(@DrawableRes icon: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(72.dp)
            .clip(IronTheme.shapes.ironCard)
            .background(IronTheme.colors.ironCard),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(34.dp),
        )
    }
}

/**
 * An empty state's main action, a Volt pill. With an [icon] it is the 56 dp form, 16 sp with a 22 dp icon (Selection's
 * *Create "…"*, Routines' *New routine*); without one it is 48 dp and 15 sp (Calendar's *Go to Today*).
 */
@Composable
fun EmptyStateButton(label: String, onClick: () -> Unit, @DrawableRes icon: Int? = null) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = if (icon != null) 28.dp else 24.dp),
        modifier = Modifier.heightIn(
            min = if (icon != null) IronTheme.spacing.primaryButton else IronTheme.spacing.touchTarget,
        ),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(label, style = LargeMainActionStyle, modifier = Modifier.padding(start = 10.dp))
        } else {
            Text(label, style = MainActionStyle)
        }
    }
}

/** An empty state's way elsewhere, such as History's *Go to Track*: a 48 dp outlined pill, 15 sp. */
@Composable
fun EmptyStateOutlinedButton(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = outlinedButtonBorder(),
        contentPadding = PaddingValues(horizontal = 24.dp),
        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
    ) {
        Text(label, style = ActionStyle)
    }
}
