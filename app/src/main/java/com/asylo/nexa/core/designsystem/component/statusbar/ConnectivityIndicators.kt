// ConnectivityIndicators - Centre slot of the status bar: radio glyphs and the connected count.
package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Which radio a glyph stands for. */
enum class RadioKind { Bluetooth, Wifi, Tor }

/**
 * Glyph for [radio] in [state]. Off: `bluetooth_disabled` / `wifi_off`. Idle: the base glyph.
 * Active: `bluetooth_searching` / `wifi_find`. Tor is always `layers_clear`. Pure; tested.
 */
@DrawableRes
fun linkIcon(radio: RadioKind, state: LinkState): Int = when (radio) {
    RadioKind.Tor -> NexaIcons.LayersClear
    RadioKind.Bluetooth -> when (state) {
        LinkState.Off, LinkState.Unavailable -> NexaIcons.BluetoothDisabled
        LinkState.Idle -> NexaIcons.Bluetooth
        LinkState.Active -> NexaIcons.BluetoothSearching
    }
    RadioKind.Wifi -> when (state) {
        LinkState.Off, LinkState.Unavailable -> NexaIcons.WifiOff
        LinkState.Idle -> NexaIcons.Wifi
        LinkState.Active -> NexaIcons.WifiFind
    }
}

/** Only an active radio is OnSurface; off, idle and unavailable radios are muted. */
fun linkTint(state: LinkState, colors: NexaColors): Color =
    if (state == LinkState.Active) colors.onSurface else colors.onSurfaceMuted

/** Spoken name of [radio] in [state]. Pure; tested. */
@StringRes
fun linkDescriptionRes(radio: RadioKind, state: LinkState): Int = when (radio) {
    RadioKind.Tor -> R.string.status_tor_unavailable
    RadioKind.Bluetooth -> when (state) {
        LinkState.Off, LinkState.Unavailable -> R.string.status_bt_off
        LinkState.Idle -> R.string.status_bt_idle
        LinkState.Active -> R.string.status_bt_active
    }
    RadioKind.Wifi -> when (state) {
        LinkState.Off, LinkState.Unavailable -> R.string.status_wifi_off
        LinkState.Idle -> R.string.status_wifi_idle
        LinkState.Active -> R.string.status_wifi_active
    }
}

/** Visible label for an override ("No access" / "Mesh off" / "Relay paused" / "Mesh starting"). */
@StringRes
fun overrideLabelRes(override: ConnectivityOverride): Int = when (override) {
    ConnectivityOverride.NoAccess -> R.string.status_override_no_access
    ConnectivityOverride.MeshOff -> R.string.status_override_mesh_off
    ConnectivityOverride.RelayPaused -> R.string.mesh_relay_paused
    ConnectivityOverride.MeshStarting -> R.string.status_override_mesh_starting
}

/** Glyph in place of the radios: `warning` for a mesh that can't run, `hourglass` while starting. */
@DrawableRes
fun overrideIcon(override: ConnectivityOverride): Int =
    if (override.isWarning()) NexaIcons.Warning else NexaIcons.HourglassBottom

/** The connected count is shown only when at least one peer is connected. */
fun showConnectedCount(connectedCount: Int): Boolean = connectedCount > 0

/**
 * Spoken summary of the centre slot, e.g. "Bluetooth searching, Wi-Fi off, Tor not available in
 * this build, 2 peers connected".
 */
@Composable
fun connectivityDescription(
    bt: LinkState,
    wifi: LinkState,
    tor: LinkState,
    connectedCount: Int,
    override: ConnectivityOverride?,
): String {
    val parts = buildList {
        when (override) {
            ConnectivityOverride.NoAccess -> add(stringResource(R.string.status_override_spoken_no_access))
            ConnectivityOverride.MeshOff -> add(stringResource(R.string.status_override_mesh_off))
            ConnectivityOverride.RelayPaused -> add(stringResource(R.string.mesh_relay_paused_reason))
            ConnectivityOverride.MeshStarting -> add(stringResource(R.string.status_override_mesh_starting))
            null -> {
                add(stringResource(linkDescriptionRes(RadioKind.Bluetooth, bt)))
                add(stringResource(linkDescriptionRes(RadioKind.Wifi, wifi)))
            }
        }
        add(stringResource(linkDescriptionRes(RadioKind.Tor, tor)))
        add(
            if (showConnectedCount(connectedCount)) {
                pluralStringResource(R.plurals.status_peers_connected, connectedCount, connectedCount)
            } else {
                stringResource(R.string.status_no_peers_connected)
            },
        )
    }
    return parts.joinToString(", ")
}

/**
 * Bluetooth, Wi-Fi and Tor glyphs plus "·N" connected peers (Success, hidden at 0).
 *
 * - Off: `bluetooth_disabled` / `wifi_off`, muted. Idle: base glyph, muted. Active:
 *   `bluetooth_searching` / `wifi_find`, OnSurface.
 * - Tor: `layers_clear`, muted, described as "Tor not available in this build".
 * - [override] replaces the radio glyphs with `warning` + "No access" / "Mesh off" (Warning), or
 *   with `hourglass_bottom` + "Mesh starting" (muted) while the radios start.
 *
 * Carries one merged content description, so it reads well on its own; inside the
 * [GlobalStatusBar] it is replaced by the bar's single sentence.
 */
@Composable
fun ConnectivityIndicators(
    bt: LinkState,
    wifi: LinkState,
    connectedCount: Int,
    modifier: Modifier = Modifier,
    tor: LinkState = LinkState.Unavailable,
    override: ConnectivityOverride? = null,
) {
    val colors = NexaTheme.colors
    val description = connectivityDescription(bt, wifi, tor, connectedCount, override)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (override != null) {
            val tint = if (override.isWarning()) colors.warning else colors.onSurfaceMuted
            NexaIcon(overrideIcon(override), contentDescription = null, tint = tint, size = 16.dp)
            Text(
                text = stringResource(overrideLabelRes(override)),
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            NexaIcon(linkIcon(RadioKind.Bluetooth, bt), contentDescription = null, tint = linkTint(bt, colors), size = 16.dp)
            NexaIcon(linkIcon(RadioKind.Wifi, wifi), contentDescription = null, tint = linkTint(wifi, colors), size = 16.dp)
        }
        NexaIcon(linkIcon(RadioKind.Tor, tor), contentDescription = null, tint = linkTint(tor, colors), size = 16.dp)
        if (showConnectedCount(connectedCount)) {
            Text(
                text = stringResource(R.string.status_connected_count, connectedCount),
                style = MaterialTheme.typography.labelMedium,
                color = colors.success,
                maxLines = 1,
            )
        }
    }
}

@NexaPreviews
@Composable
private fun ConnectivityIndicatorsPreview() {
    NexaPreviewMatrix {
        ConnectivityIndicators(bt = LinkState.Active, wifi = LinkState.Idle, connectedCount = 2)
        ConnectivityIndicators(bt = LinkState.Off, wifi = LinkState.Off, connectedCount = 0)
        ConnectivityIndicators(
            bt = LinkState.Idle,
            wifi = LinkState.Idle,
            connectedCount = 0,
            override = ConnectivityOverride.NoAccess,
        )
        ConnectivityIndicators(
            bt = LinkState.Idle,
            wifi = LinkState.Idle,
            connectedCount = 0,
            override = ConnectivityOverride.MeshOff,
        )
        ConnectivityIndicators(
            bt = LinkState.Idle,
            wifi = LinkState.Idle,
            connectedCount = 0,
            override = ConnectivityOverride.RelayPaused,
        )
        ConnectivityIndicators(
            bt = LinkState.Idle,
            wifi = LinkState.Idle,
            connectedCount = 0,
            override = ConnectivityOverride.MeshStarting,
        )
    }
}
