package app.liftmatrix.android.ui.components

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import app.liftmatrix.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp

/**
 * A top app bar for a title that is the user's data or a long date: an exercise or routine name, a workout's day. It
 * looks like Material's small top app bar, but the title wraps onto as many lines as it needs and the bar grows to
 * fit, so at 200 % text nothing is cut off (FR-097). Material's bar has a fixed height, which clips or ellipsizes.
 *
 * [titleStyle] defaults to titleLarge. With [titleBelowAtLargeText], at ≥ 150 % font scale the title moves to its own
 * full-width line under the navigation icon and actions instead of wrapping into a narrow column between them
 * (the training screen, "Logging at 200% text").
 *
 * A " · " in the title keeps its dot with the word before it, so a wrapped "Meet Prep · Block 2" never starts a line
 * with the dot; TalkBack reads the title as it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappingTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    titleBelowAtLargeText: Boolean = false,
) {
    val colors = TopAppBarDefaults.topAppBarColors()
    val below = titleBelowAtLargeText && LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE
    val layout = remember { TitleLayout() }
    val titleText: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = title.replace(" $MIDDLE_DOT ", "$NO_BREAK_SPACE$MIDDLE_DOT "),
            style = titleStyle,
            color = colors.titleContentColor,
            onTextLayout = { layout.result = it },
            modifier = textModifier.clearAndSetSemantics {
                text = AnnotatedString(title)
                heading()
                // Text's own layout action, which clearAndSetSemantics drops: for accessibility services, and so
                // the large-text test can check the title (T303).
                getTextLayoutResult { results -> layout.result?.let(results::add) != null }
            },
        )
    }
    Surface(color = colors.containerColor, modifier = modifier) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TopAppBarDefaults.TopAppBarExpandedHeight)
                    .padding(horizontal = EDGE_PADDING),
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.navigationIconContentColor, navigationIcon)
                if (below) {
                    Spacer(Modifier.weight(1f))
                } else {
                    titleText(Modifier.weight(1f).padding(horizontal = TITLE_INSET, vertical = TITLE_VERTICAL_PADDING))
                }
                CompositionLocalProvider(LocalContentColor provides colors.actionIconContentColor) { actions() }
            }
            if (below) {
                titleText(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = BELOW_INSET, end = BELOW_INSET, bottom = BELOW_BOTTOM),
                )
            }
        }
    }
}

// Material's small top app bar: 4 dp at the edges, the title 12 dp further in.
private val EDGE_PADDING = 4.dp
private val TITLE_INSET = 12.dp
private val TITLE_VERTICAL_PADDING = 8.dp

// A title on its own line: 16 dp from the screen's edges and 10 dp above the bar's bottom (logging design at 200 %).
private val BELOW_INSET = 16.dp
private val BELOW_BOTTOM = 10.dp

/** The title's last layout. Not state: only the semantics action reads it, when it is asked. */
private class TitleLayout {
    var result: TextLayoutResult? = null
}

private const val MIDDLE_DOT = '\u00B7'
private const val NO_BREAK_SPACE = '\u00A0'
