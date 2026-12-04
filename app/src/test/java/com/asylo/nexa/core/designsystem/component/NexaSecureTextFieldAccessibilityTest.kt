package com.asylo.nexa.core.designsystem.component

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * What an accessibility service reads from [NexaSecureTextField]: the real [AccessibilityNodeInfo]
 * built by the AndroidComposeView's accessibility node provider, not just Compose semantics.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class NexaSecureTextFieldAccessibilityTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var composeView: View
    private val state = TextFieldState()

    private fun setField() = rule.setContent {
        composeView = LocalView.current
        NexaTheme(reducedMotion = true) {
            NexaSecureTextField(state = state, label = "Password", modifier = Modifier.testTag(FIELD))
        }
    }

    private fun fieldNodeInfo(): AccessibilityNodeInfo {
        rule.waitForIdle()
        val id = rule.onNodeWithTag(FIELD).fetchSemanticsNode().id
        return rule.runOnIdle {
            val provider = requireNotNull(composeView.accessibilityNodeProvider) { "no node provider" }
            requireNotNull(provider.createAccessibilityNodeInfo(id)) { "no node info for $id" }
        }
    }

    @Test
    fun hiddenPasswordExposesOnlyTheMaskToAccessibility() {
        setField()
        rule.onNodeWithTag(FIELD).performTextInput(SECRET)

        val info = fieldNodeInfo()
        val text = info.text?.toString().orEmpty()
        assertFalse("node text leaks the secret: $text", text.contains(SECRET))
        assertEquals("•".repeat(SECRET.length), text)
        assertTrue(info.isPassword)
        assertTrue(info.isEditable)
        assertTrue(info.hasAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT))
        assertTrue(info.hasAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_SELECTION))
        assertEquals(SECRET.length, info.textSelectionEnd)
    }

    @Test
    fun maskFollowsEditsAndHidingAgain() {
        setField()
        rule.onNodeWithTag(FIELD).performTextInput("abc")
        assertEquals("•••", fieldNodeInfo().text.toString())

        rule.onNodeWithTag(FIELD).performTextInput("de")
        assertEquals("•".repeat(5), fieldNodeInfo().text.toString())

        rule.onNodeWithContentDescription("Show password").performClick()
        rule.onNodeWithContentDescription("Hide password").performClick()
        val hiddenAgain = fieldNodeInfo()
        assertEquals("•".repeat(5), hiddenAgain.text.toString())
        assertTrue(hiddenAgain.isPassword)
    }

    @Test
    fun revealedPasswordExposesTheTextShownOnScreen() {
        setField()
        rule.onNodeWithTag(FIELD).performTextInput(SECRET)
        rule.onNodeWithContentDescription("Show password").performClick()

        val info = fieldNodeInfo()
        assertEquals(SECRET, info.text.toString())
        assertFalse(info.isPassword)
        assertTrue(info.hasAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT))
    }

    @Test
    fun maskHasOneBulletPerUtf16Char() {
        assertEquals("", obfuscationMask(""))
        assertEquals("••••", obfuscationMask("a😀b"))
    }

    private fun AccessibilityNodeInfo.hasAction(action: AccessibilityNodeInfo.AccessibilityAction) =
        actionList.any { it.id == action.id }

    private companion object {
        const val FIELD = "secure-field"
        const val SECRET = "wrongpw1"
    }
}
