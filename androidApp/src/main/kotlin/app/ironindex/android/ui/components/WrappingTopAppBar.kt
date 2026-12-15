package app.ironindex.android.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A top app bar for a title that is the user's data or a long date: an exercise or routine name, a workout's day. It
 * looks like Material's small top app bar, but the title wraps onto as many lines as it needs and the bar grows to
 * fit, so at 200 % text nothing is cut off (FR-097). Material's bar has a fixed height, which clips or ellipsizes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappingTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = TopAppBarDefaults.topAppBarColors()
    Surface(color = colors.containerColor, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .heightIn(min = TopAppBarDefaults.TopAppBarExpandedHeight)
                .padding(horizontal = EDGE_PADDING),
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.navigationIconContentColor, navigationIcon)
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.titleContentColor,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = TITLE_INSET, vertical = TITLE_VERTICAL_PADDING)
                    .semantics { heading() },
            )
            CompositionLocalProvider(LocalContentColor provides colors.actionIconContentColor) { actions() }
        }
    }
}

// Material's small top app bar: 4 dp at the edges, the title 12 dp further in.
private val EDGE_PADDING = 4.dp
private val TITLE_INSET = 12.dp
private val TITLE_VERTICAL_PADDING = 8.dp
