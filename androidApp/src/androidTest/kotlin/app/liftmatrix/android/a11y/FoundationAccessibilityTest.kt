package app.liftmatrix.android.a11y

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.liftmatrix.android.platform.LocaleNumberFormatter
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.components.NumberStepper
import app.liftmatrix.android.ui.components.ReorderableList
import app.liftmatrix.android.ui.components.SetCompletion
import app.liftmatrix.android.ui.components.SetRow
import app.liftmatrix.android.ui.components.SetValue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/** The Phase 2 shell and shared components pass the accessibility checks in both themes (SC-010). */
@RunWith(AndroidJUnit4::class)
class FoundationAccessibilityTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun shellLight() = shell(darkTheme = false)

    @Test
    fun shellDark() = shell(darkTheme = true)

    private fun shell(darkTheme: Boolean) {
        rule.setAccessibleContent(darkTheme) { AppNavHost() }
        rule.assertAccessible()
        rule.onNodeWithText("Calendar").performClick()
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Today").performClick()
        rule.assertAccessible()
    }

    @Test
    fun setRowsLight() = setRows(darkTheme = false)

    @Test
    fun setRowsDark() = setRows(darkTheme = true)

    private fun setRows(darkTheme: Boolean) {
        rule.setAccessibleContent(darkTheme) {
            var complete by remember { mutableStateOf(false) }
            Surface {
                Column(Modifier.padding(16.dp)) {
                    SetRow(1, listOf(SetValue("100", "kg"), SetValue("5", "reps")), onCommentClick = {}, onClick = {})
                    SetRow(
                        2, listOf(SetValue("105", "kg"), SetValue("5", "reps")),
                        isPersonalRecord = true, hasComment = true, onCommentClick = {}, onClick = {},
                    )
                    SetRow(
                        3, listOf(SetValue("110", "kg"), SetValue("3", "reps")),
                        isPlanned = true, onCommentClick = {}, completion = SetCompletion(complete) { complete = it },
                        onClick = {},
                    )
                    SetRow(4, listOf(SetValue("5", "km"), SetValue("25:00", null)), isSelected = true, onClick = {})
                    SetRow(5, listOf(SetValue("100", "kg"), SetValue("5", "reps")), compact = true, hasComment = true)
                }
            }
        }
        rule.assertAccessible()
        rule.onNodeWithContentDescription("Set 2, 105 kg, 5 reps, personal record").assertExists()
        rule.onNodeWithContentDescription("Edit set comment").assertExists()
        rule.onNodeWithContentDescription("Mark set complete").performClick()
        rule.assertAccessible()
    }

    @Test
    fun numberStepperRestepsWithTheLocaleSeparator() {
        rule.setAccessibleContent {
            val state = rememberTextFieldState("62,5")
            Surface {
                NumberStepper(
                    state = state,
                    label = "Weight",
                    unit = "kg",
                    increment = 2.5,
                    formatter = LocaleNumberFormatter { Locale.GERMANY },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        rule.assertAccessible()
        rule.onNodeWithContentDescription("Increase Weight").performClick()
        rule.onNodeWithText("65").assertExists()
        rule.onNodeWithContentDescription("Decrease Weight").performClick()
        rule.onNodeWithContentDescription("Decrease Weight").performClick()
        rule.onNodeWithText("60").assertExists()
    }

    @Test
    fun reorderableListOffersMoveUpAndDown() {
        val order = mutableListOf("Bench", "Squat", "Row")
        rule.setAccessibleContent {
            var items by remember { mutableStateOf(order.toList()) }
            Surface {
                ReorderableList(
                    items = items,
                    key = { it },
                    onMove = { from, to ->
                        items = items.toMutableList().apply { add(to, removeAt(from)) }
                        order.clear()
                        order.addAll(items)
                    },
                ) { item, _, handle, moveActions ->
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).then(moveActions),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f).padding(16.dp),
                        )
                        handle()
                    }
                }
            }
        }
        rule.assertAccessible()
        val withActions = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        rule.onAllNodes(withActions).assertCountEquals(3)

        // "Move down" on Bench, through the accessibility action TalkBack uses. TalkBack offers only the focused
        // node's actions, so they must be on the node that reads the row, not on a wrapper around it.
        val benchRow = rule.onNode(withActions and hasText("Bench")).fetchSemanticsNode()
        val moveDown = benchRow.config[SemanticsActions.CustomActions].first { it.label == "Move down" }
        assertEquals(listOf("Move down"), benchRow.config[SemanticsActions.CustomActions].map { it.label })
        rule.runOnIdle { moveDown.action() }
        rule.waitForIdle()
        assertEquals(listOf("Squat", "Bench", "Row"), order)
    }
}
