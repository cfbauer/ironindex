package app.liftmatrix.android.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.perf.BenchmarkTags
import app.liftmatrix.android.ui.format.DayTitleText
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.dayTitle
import app.liftmatrix.android.ui.format.formatWeekday
import app.liftmatrix.android.ui.theme.DayTitleStyle
import app.liftmatrix.android.ui.theme.IronTheme
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.util.Locale
import kotlin.math.ceil

/**
 * Home's date bar (Home design): at least 64 dp, 4 dp all round, five 48 dp columns with the date in the middle one.
 * The empty first slot balances ⋮, so the date stays centred between the arrows. Tapping the date goes to today.
 *
 * At large text the date drops onto its own full-width line under the arrows, once a word of it would no longer fit
 * between them (T303, FR-097): the line could only break inside the word ("Yesterd / ay"). That is the training
 * screen's rule ("Logging at 200 % text": the title drops under the app bar actions and wraps). The arrows and ⋮ stay
 * where they are. The check covers every title the bar can show, so the date doesn't move as the user pages between
 * days. In English on a 360 dp screen it stays up to 130 % and drops from 150 %.
 *
 * Under *Today*, *Yesterday* or *Tomorrow* the date is the long one where it fits on one line in the width the title
 * gets, between the arrows or under them, and the short one where it doesn't (T305): on a 360 dp screen at 100 % text,
 * *Today* can keep "Tuesday, December 29" while *Tomorrow* shows "Wed, Dec 30". The drop under the arrows is still
 * decided from the long date's words, which are never narrower than the short date's.
 */
@Suppress("LongParameterList")
@Composable
internal fun DateBar(
    date: LocalDate,
    today: LocalDate,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpBack: () -> Unit,
    onJumpForward: () -> Unit,
    onToday: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val title = dayTitle(date, today)
    val subtitleStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val widestWord = widestDateWord(measurer, title, subtitleStyle)
    val emptySlot = IronTheme.spacing.touchTarget
    Layout(
        content = {
            RoundArrow(
                icon = R.drawable.ic_chevron_left,
                description = stringResource(R.string.home_previous_day),
                longPressLabel = stringResource(R.string.home_jump_back),
                onClick = onPrevious,
                onLongClick = onJumpBack,
                modifier = Modifier.testTag(BenchmarkTags.PREVIOUS_DAY),
            )
            DateTitle(title, subtitleStyle, measurer, onToday)
            RoundArrow(
                icon = R.drawable.ic_chevron_right,
                description = stringResource(R.string.home_next_day),
                longPressLabel = stringResource(R.string.home_jump_forward),
                onClick = onNext,
                onLongClick = onJumpForward,
                modifier = Modifier.testTag(BenchmarkTags.NEXT_DAY),
            )
            Box { menu() }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.appBar)
            .padding(4.dp),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val previous = measurables[PREVIOUS].measure(loose)
        val next = measurables[NEXT].measure(loose)
        val menuButton = measurables[MENU].measure(loose)
        val width = constraints.maxWidth
        val first = emptySlot.roundToPx()
        val between = (width - first - previous.width - next.width - menuButton.width).coerceAtLeast(0)
        val below = widestWord > between - 2 * TITLE_PADDING.roundToPx()
        val titleBox = measurables[TITLE].measure(Constraints.fixedWidth(if (below) width else between))
        val row = maxOf(constraints.minHeight, previous.height, next.height, menuButton.height)
            .coerceAtLeast(if (below) 0 else titleBox.height)
        layout(width, constraints.constrainHeight(if (below) row + titleBox.height else row)) {
            previous.placeRelative(first, (row - previous.height) / 2)
            if (below) {
                titleBox.placeRelative(0, row)
            } else {
                titleBox.placeRelative(first + previous.width, (row - titleBox.height) / 2)
            }
            next.placeRelative(width - menuButton.width - next.width, (row - next.height) / 2)
            menuButton.placeRelative(width - menuButton.width, (row - menuButton.height) / 2)
        }
    }
}

/**
 * The day's title over its date; the screen's heading for TalkBack, now that Home has no app bar title. The date is
 * the short one when the long one won't fit on one line in the width the date bar gives the title (T305). TalkBack
 * reads the long one either way.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DateTitle(title: DayTitleText, subtitleStyle: TextStyle, measurer: TextMeasurer, onToday: () -> Unit) {
    val description = stringResource(R.string.home_date_description, title.spoken)
    BoxWithConstraints(propagateMinConstraints = true) {
        val textWidth = constraints.maxWidth - with(LocalDensity.current) { 2 * TITLE_PADDING.roundToPx() }
        val subtitle = remember(measurer, title, subtitleStyle, textWidth) {
            measurer.subtitleFor(title, subtitleStyle, textWidth)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .heightIn(min = IronTheme.spacing.touchTarget)
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(role = Role.Button, onClick = onToday)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    heading()
                }
                .padding(horizontal = TITLE_PADDING, vertical = 4.dp),
        ) {
            Text(title.title, style = DayTitleStyle, textAlign = TextAlign.Center)
            Text(
                subtitle,
                style = subtitleStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The long date if it fits on one line [width] pixels wide, as [DateTitle] draws it, or else the short one. */
private fun TextMeasurer.subtitleFor(title: DayTitleText, style: TextStyle, width: Int): String {
    if (title.shortSubtitle == title.subtitle) return title.subtitle
    val layout = measure(title.subtitle, style, constraints = Constraints(maxWidth = width.coerceAtLeast(0)))
    return if (layout.lineCount == 1) title.subtitle else title.shortSubtitle
}

/**
 * The widest word, in pixels, of every title the date bar can show (*Today*, *Yesterday*, *Tomorrow* and the seven
 * weekdays in the user's language) and of this day's subtitle, as [DateTitle] draws them.
 */
@Composable
private fun widestDateWord(measurer: TextMeasurer, title: DayTitleText, subtitleStyle: TextStyle): Int {
    val base = LocalTextStyle.current
    val locale = currentLocale()
    val relative = listOf(R.string.today, R.string.yesterday, R.string.tomorrow).map { stringResource(it) }
    val titles = remember(measurer, base, locale, relative) {
        measurer.widestWord(relative + weekdays(locale), base.merge(DayTitleStyle))
    }
    val subtitle = remember(measurer, base, subtitleStyle, title.subtitle) {
        measurer.widestWord(listOf(title.subtitle), base.merge(subtitleStyle))
    }
    return maxOf(titles, subtitle)
}

/** Measures every word of [texts] at once, one to a line, and gives the widest. */
private fun TextMeasurer.widestWord(texts: List<String>, style: TextStyle): Int {
    val words = texts.flatMap { it.split(WHITESPACE) }.filter { it.isNotEmpty() }
    if (words.isEmpty()) return 0
    val layout = measure(words.joinToString("\n"), style, softWrap = false)
    return (0 until layout.lineCount).maxOf { ceil(layout.getLineRight(it) - layout.getLineLeft(it)).toInt() }
}

private fun weekdays(locale: Locale): List<String> =
    (0 until DAYS_IN_WEEK).map { formatWeekday(ANY_MONDAY.plus(DatePeriod(days = it)), locale) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoundArrow(
    icon: Int,
    description: String,
    longPressLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(IronTheme.spacing.touchTarget)
            .clip(IronTheme.shapes.full)
            .background(IronTheme.colors.ironCard)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = longPressLabel,
            )
            .semantics { contentDescription = description },
    ) {
        Icon(painterResource(icon), contentDescription = null)
    }
}

// The date bar's children, in the order the layout composes them.
private const val PREVIOUS = 0
private const val TITLE = 1
private const val NEXT = 2
private const val MENU = 3

private val TITLE_PADDING = 12.dp
private val WHITESPACE = Regex("\\s+")
private const val DAYS_IN_WEEK = 7
private val ANY_MONDAY = LocalDate(2026, 1, 5)
