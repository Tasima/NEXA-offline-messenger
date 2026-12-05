package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.DefaultNexaDimens
import com.asylo.nexa.core.designsystem.theme.StandardNexaColors
import com.asylo.nexa.core.ui.RelativeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules behind the GlobalStatusBar and its indicators. */
class StatusBarRulesTest {

    private val colors = StandardNexaColors

    @Test
    fun labelsHideAtFontScaleOnePointFive() {
        assertTrue(statusLabelsVisible(1f))
        assertTrue(statusLabelsVisible(1.3f))
        assertFalse(statusLabelsVisible(1.5f))
        assertFalse(statusLabelsVisible(2f))
    }

    @Test
    fun barGrowsToTouchTargetAtOnePointThree() {
        assertEquals(40.dp, statusBarHeight(1f, DefaultNexaDimens))
        assertEquals(40.dp, statusBarHeight(1.29f, DefaultNexaDimens))
        assertEquals(48.dp, statusBarHeight(1.3f, DefaultNexaDimens))
        assertEquals(48.dp, statusBarHeight(2f, DefaultNexaDimens))
    }

    @Test
    fun powerGlyphsAndColours() {
        assertEquals(NexaIcons.BatteryChargingFull, powerIcon(PowerUi.Charging))
        assertEquals(NexaIcons.EnergySavingsLeaf, powerIcon(PowerUi.Saver))
        assertEquals(NexaIcons.BatteryAlert, powerIcon(PowerUi.Low(14)))
        assertEquals(NexaIcons.BatteryAlert, powerIcon(PowerUi.Critical(8)))
        assertEquals(NexaIcons.BatteryFull, powerIcon(PowerUi.Normal))
        // Charging is OnSurface, never Success.
        assertEquals(colors.onSurface, powerIconTint(PowerUi.Charging, colors))
        assertEquals(colors.warning, powerIconTint(PowerUi.Low(14), colors))
        assertEquals(colors.error, powerIconTint(PowerUi.Critical(8), colors))
        assertEquals(colors.errorText, powerLabelColor(PowerUi.Critical(8), colors))
        assertEquals(colors.onSurfaceMuted, powerLabelColor(PowerUi.Normal, colors))
    }

    @Test
    fun linkGlyphs() {
        assertEquals(NexaIcons.BluetoothDisabled, linkIcon(RadioKind.Bluetooth, LinkState.Off))
        assertEquals(NexaIcons.Bluetooth, linkIcon(RadioKind.Bluetooth, LinkState.Idle))
        assertEquals(NexaIcons.BluetoothSearching, linkIcon(RadioKind.Bluetooth, LinkState.Active))
        assertEquals(NexaIcons.WifiOff, linkIcon(RadioKind.Wifi, LinkState.Off))
        assertEquals(NexaIcons.Wifi, linkIcon(RadioKind.Wifi, LinkState.Idle))
        assertEquals(NexaIcons.WifiFind, linkIcon(RadioKind.Wifi, LinkState.Active))
        assertEquals(NexaIcons.LayersClear, linkIcon(RadioKind.Tor, LinkState.Unavailable))
        assertEquals(colors.onSurface, linkTint(LinkState.Active, colors))
        assertEquals(colors.onSurfaceMuted, linkTint(LinkState.Idle, colors))
        assertEquals(colors.onSurfaceMuted, linkTint(LinkState.Off, colors))
        assertEquals(R.string.status_tor_unavailable, linkDescriptionRes(RadioKind.Tor, LinkState.Unavailable))
    }

    @Test
    fun overridesAreLabelledAndOnlyAMeshThatCannotRunWarns() {
        assertEquals(R.string.status_override_no_access, overrideLabelRes(ConnectivityOverride.NoAccess))
        assertEquals(R.string.status_override_mesh_off, overrideLabelRes(ConnectivityOverride.MeshOff))
        assertEquals(R.string.status_override_mesh_starting, overrideLabelRes(ConnectivityOverride.MeshStarting))
        assertTrue(ConnectivityOverride.NoAccess.isWarning())
        assertTrue(ConnectivityOverride.MeshOff.isWarning())
        assertFalse(ConnectivityOverride.MeshStarting.isWarning())
        assertEquals(NexaIcons.Warning, overrideIcon(ConnectivityOverride.MeshOff))
        assertEquals(NexaIcons.HourglassBottom, overrideIcon(ConnectivityOverride.MeshStarting))
    }

    @Test
    fun aPausedRelayIsLabelledAndWarns() {
        assertEquals(R.string.mesh_relay_paused, overrideLabelRes(ConnectivityOverride.RelayPaused))
        assertTrue(ConnectivityOverride.RelayPaused.isWarning())
        assertEquals(NexaIcons.Warning, overrideIcon(ConnectivityOverride.RelayPaused))
    }

    @Test
    fun connectedCountHiddenAtZero() {
        assertFalse(showConnectedCount(0))
        assertTrue(showConnectedCount(1))
    }

    @Test
    fun batteryImpactIsShapeCoded() {
        assertEquals(0f, impactFillFraction(BatteryImpact.Low))
        assertEquals(0.5f, impactFillFraction(BatteryImpact.Moderate))
        assertEquals(1f, impactFillFraction(BatteryImpact.High))
        assertEquals(colors.onSurfaceMuted, impactColor(BatteryImpact.Low, colors))
        assertEquals(colors.onSurface, impactColor(BatteryImpact.Moderate, colors))
        assertEquals(colors.warning, impactColor(BatteryImpact.High, colors))
    }

    @Test
    fun lastContact() {
        val now = 10_000_000L
        assertEquals(RelativeTime.Now, lastContactTime(null, connectedCount = 2, nowMillis = now))
        assertEquals(RelativeTime.None, lastContactTime(null, 0, now))
        assertEquals(RelativeTime.Now, lastContactTime(now - 30_000L, 0, now))
        assertEquals(RelativeTime.Minutes(3), lastContactTime(now - 3 * 60_000L, 0, now))
        assertEquals(RelativeTime.Hours(2), lastContactTime(now - 2 * 3_600_000L - 1, 0, now))
    }
}
