package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric Compose tests for NexaButton, SettingsRow and HoldToConfirmButton semantics. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ControlsUiTest {

    @get:Rule
    val rule = createComposeRule()

    private fun setNexaContent(content: @Composable () -> Unit) =
        rule.setContent { NexaTheme(reducedMotion = true, content = content) }

    @Test
    fun loadingButtonKeepsWidthIgnoresClicksAndSaysLoading() {
        var loading by mutableStateOf(false)
        var clicks by mutableIntStateOf(0)
        setNexaContent {
            NexaButton(
                text = "Sign in",
                onClick = { clicks++ },
                loading = loading,
                modifier = Modifier.testTag("button"),
            )
        }
        val idleWidth = rule.onNodeWithTag("button").getBoundsInRoot().let { it.right - it.left }
        rule.onNodeWithTag("button").performClick()
        assertEquals(1, clicks)

        loading = true
        rule.waitForIdle()
        val loadingWidth = rule.onNodeWithTag("button").getBoundsInRoot().let { it.right - it.left }
        assertEquals(idleWidth, loadingWidth)
        rule.onNodeWithTag("button")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Loading"))
            .performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun textButtonHasAFortyEightDpTouchTarget() {
        setNexaContent {
            NexaButton("Not now", onClick = {}, variant = NexaButtonVariant.Text, modifier = Modifier.testTag("text"))
        }
        val bounds = rule.onNodeWithTag("text").getBoundsInRoot()
        assertTrue("touch target ${bounds.bottom - bounds.top}", bounds.bottom - bounds.top >= 48.dp)
    }

    @Test
    fun switchRowIsOneToggleableSwitchNode() {
        var checked by mutableStateOf(true)
        setNexaContent {
            SettingsRow(
                title = "Block screenshots",
                trailing = SettingsTrailing.Switch(checked) { checked = it },
            )
        }
        rule.onAllNodes(isToggleable()).assertCountEquals(1)
        rule.onNodeWithText("Block screenshots")
            .assert(isToggleable())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOn()
            .performClick()
        rule.onNodeWithText("Block screenshots").assertIsOff()
        assertEquals(false, checked)
    }

    @Test
    fun radioRowsAreSelectableInsideASelectableGroup() {
        var selected by mutableStateOf("System")
        setNexaContent {
            SettingsRadioGroup(modifier = Modifier.testTag("group")) {
                listOf("System", "On").forEach { option ->
                    SettingsRow(
                        title = option,
                        trailing = SettingsTrailing.Radio(selected == option),
                        onClick = { selected = option },
                    )
                }
            }
        }
        rule.onNodeWithTag("group")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        rule.onNodeWithText("System")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertIsSelected()
        rule.onNodeWithText("On").assertIsNotSelected().performClick()
        rule.onNodeWithText("On").assertIsSelected()
        rule.onNodeWithText("System").assertIsNotSelected()
    }

    @Test
    fun holdToConfirmSemanticsClickOpensConfirmDialog() {
        var confirmed by mutableIntStateOf(0)
        setNexaContent {
            Column {
                HoldToConfirmButton(
                    text = "Erase everything",
                    onConfirmed = { confirmed++ },
                    modifier = Modifier.testTag("hold"),
                )
            }
        }
        rule.onNodeWithTag("hold")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(
                SemanticsMatcher("click label is Open confirmation") {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open confirmation"
                },
            )
            .performSemanticsAction(SemanticsActions.OnClick)
        // The accessibility click never confirms directly: it opens the dialog.
        assertEquals(0, confirmed)
        rule.onNodeWithText("Cancel").assertIsDisplayed()
        rule.onNode(hasText("Erase everything") and hasClickAction()).performClick()
        assertEquals(1, confirmed)
        rule.onAllNodesWithText("Cancel").assertCountEquals(0)
    }

    @Test
    fun holdToConfirmDialogCanBeCancelled() {
        var confirmed by mutableIntStateOf(0)
        setNexaContent {
            HoldToConfirmButton(text = "Sign out", onConfirmed = { confirmed++ }, modifier = Modifier.testTag("hold"))
        }
        rule.onNodeWithTag("hold").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(0, confirmed)
        rule.onAllNodesWithText("Cancel").assertCountEquals(0)
    }
}
