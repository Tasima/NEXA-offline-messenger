package com.asylo.nexa.feature.groups

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class GroupsScreenTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun explains_why_groups_are_off_and_create_is_disabled_with_its_reason() {
        var back = 0
        rule.setContent { NexaTheme(reducedMotion = true) { GroupsScreen(onBack = { back++ }) } }
        rule.onNodeWithText("Group messaging isn't available yet").assertExists()
        rule.onNodeWithText("Groups need a safe way to share a key", substring = true).assertExists()
        rule.onNodeWithText("Create group")
            .assertIsNotEnabled()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Not available: groups need a safe way to share a key first.",
                ),
            )
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, back)
    }
}
