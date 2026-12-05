package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryStateIcon
import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryStatusLabel
import com.asylo.nexa.core.designsystem.component.statusbar.BatteryImpact
import com.asylo.nexa.core.designsystem.component.statusbar.GLOBAL_STATUS_BAR_TAG
import com.asylo.nexa.core.designsystem.component.statusbar.GlobalStatusBar
import com.asylo.nexa.core.designsystem.component.statusbar.LinkState
import com.asylo.nexa.core.designsystem.component.statusbar.PowerUi
import com.asylo.nexa.core.designsystem.component.statusbar.StatusBarState
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Robolectric Compose tests for the GlobalStatusBar node and DeliveryStateIcon captions. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class StatusAndDeliveryUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val now = 1_700_000_000_000L

    private val barState = StatusBarState(
        power = PowerUi.Low(14),
        ghost = true,
        bluetooth = LinkState.Active,
        wifi = LinkState.Off,
        connectedCount = 2,
        impact = BatteryImpact.Moderate,
        lastContactAt = now - 5 * 60_000L,
    )

    private fun setNexaContent(fontScale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            NexaTheme(identityMode = NexaIdentityMode.Ghost, reducedMotion = true, content = content)
        }
    }

    @Test
    fun statusBarIsOneMergedButtonWithOneSentence() {
        var clicks by mutableIntStateOf(0)
        setNexaContent { GlobalStatusBar(state = barState, nowMillis = now, onClick = { clicks++ }) }

        val bar = rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG)
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(
                SemanticsMatcher("click label") {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open connectivity and power"
                },
            )
        val description = bar.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        listOf(
            "Ghost mode",
            "Battery low, 14 percent",
            "Bluetooth searching",
            "Wi-Fi off",
            "Tor not available in this build",
            "2 peers connected",
            "Estimated battery impact moderate",
            "Last contact just now",
        ).forEach { part -> assertTrue("missing '$part' in '$description'", description.contains(part)) }

        // Children are not separate accessibility nodes.
        rule.onAllNodesWithText("Low 14%").assertCountEquals(0)
        bar.performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun descriptionUsesLastContactWordingWhenNobodyIsConnected() {
        setNexaContent {
            GlobalStatusBar(state = barState.copy(connectedCount = 0), nowMillis = now, onClick = {})
        }
        val description = rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].single()
        assertTrue(description, description.contains("No peers connected"))
        assertTrue(description, description.contains("Last contact 5 minutes ago"))
        assertTrue(description, !description.contains("sync", ignoreCase = true))
    }

    @Test
    fun connectedCountHasItsOwnPoliteLiveRegion() {
        setNexaContent { GlobalStatusBar(state = barState, nowMillis = now, onClick = {}) }
        rule.onNode(
            hasContentDescription("2 peers connected") and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion),
        ).assertExists()
    }

    @Test
    fun barIsFortyDpAtDefaultFontScale() {
        setNexaContent { GlobalStatusBar(state = barState, nowMillis = now, onClick = {}) }
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertHeightIsEqualTo(40.dp)
    }

    @Test
    fun barGrowsToFortyEightDpAtLargeFontScale() {
        setNexaContent(fontScale = 1.3f) { GlobalStatusBar(state = barState, nowMillis = now, onClick = {}) }
        rule.onNodeWithTag(GLOBAL_STATUS_BAR_TAG).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun deliveryCaptionsMatchTheTable() {
        setNexaContent {
            Column {
                DeliveryStatusLabel(DeliveryIndicator.Sending, retrying = false)
                DeliveryStatusLabel(DeliveryIndicator.Queued, retrying = true, timeLeft = "42m left", ttlConsumed = { 0.3f })
                DeliveryStatusLabel(DeliveryIndicator.Forwarded, retrying = true)
                DeliveryStatusLabel(DeliveryIndicator.Forwarded, retrying = false)
                DeliveryStatusLabel(DeliveryIndicator.Delivered, retrying = false)
                DeliveryStatusLabel(DeliveryIndicator.Expired, retrying = false, onContainer = true)
                DeliveryStatusLabel(DeliveryIndicator.Failed, retrying = false, failureReason = "peer not trusted")
                DeliveryStatusLabel(DeliveryIndicator.Unknown, retrying = false)
            }
        }
        listOf(
            "Sending",
            "Queued · retrying, 42m left",
            "Forwarded · NEXA keeps retrying for up to 1 hour; delivery can't be confirmed",
            "Forwarded · delivery not confirmed",
            "Sent directly",
            "Expired · NEXA stopped retrying after 1 hour · delivery not confirmed",
            "Not sent · peer not trusted",
            "Status unavailable",
        ).forEach { caption -> rule.onNodeWithText(caption).assertExists() }
        // The glyph is decorative next to a visible caption: no duplicate descriptions.
        rule.onAllNodes(hasContentDescription("Sent directly")).assertCountEquals(0)
    }

    @Test
    fun standaloneIconIsDescribedByItsCaption() {
        setNexaContent {
            DeliveryStateIcon(DeliveryIndicator.Delivered, retrying = false)
        }
        rule.onNodeWithContentDescription("Sent directly").assertExists()
    }
}
