// ControlPanelSections - Mesh card with session toggles, connected-phone rows, power card, queue summary.
package com.asylo.nexa.feature.controlpanel

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.component.statusbar.PowerProfileIndicator
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.rememberIdenticon

/**
 * Mesh summary ("Visible · Scanning · 2 connected · 5 nearby"), the wavy indicator while
 * discovering (absent with Reduce motion), and the session-only Visible / Scanning toggles.
 * Without the Nearby permission the toggles are disabled and an [Allow] button is shown.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MeshPanelCard(
    mesh: MeshSummaryUi,
    permissionsMissing: Boolean,
    onSetVisible: (Boolean) -> Unit,
    onSetScanning: (Boolean) -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    NexaCard(modifier = modifier.fillMaxWidth()) {
        Text(stringResource(R.string.control_mesh_title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        Text(
            text = meshSummaryText(mesh),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
        if (mesh.discovering && !NexaTheme.motion.reduced) {
            LinearWavyProgressIndicator(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clearAndSetSemantics { },
                color = colors.primary,
                trackColor = colors.outlineVariant,
            )
        }
        if (permissionsMissing) {
            Text(
                text = stringResource(R.string.control_permissions_missing),
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            NexaButton(stringResource(R.string.control_permissions_fix), onFixPermissions, modifier = Modifier.padding(top = 8.dp))
        }
        Row(
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ToggleButtonDefaults.IconSpacing),
        ) {
            MeshToggle(
                checked = !mesh.advertisingPaused,
                onCheckedChange = onSetVisible,
                enabled = !permissionsMissing,
                icon = if (mesh.advertisingPaused) NexaIcons.VisibilityOff else NexaIcons.Visibility,
                label = stringResource(R.string.control_toggle_visible),
                modifier = Modifier.weight(1f),
            )
            MeshToggle(
                checked = !mesh.discoveryPaused,
                onCheckedChange = onSetScanning,
                enabled = !permissionsMissing,
                icon = NexaIcons.Radar,
                label = stringResource(R.string.control_toggle_scanning),
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = stringResource(R.string.control_toggles_note),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
        )
        if (mesh.advertisingPaused) {
            // Visible off only stops advertising: links and outgoing requests still announce the name.
            Text(
                text = stringResource(R.string.control_hidden_note),
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
        }
        mesh.visibleAs?.let { name ->
            Text(
                text = stringResource(R.string.control_visible_as, name),
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
        }
    }
}

@Composable
private fun meshSummaryText(mesh: MeshSummaryUi): String {
    val parts = buildList {
        when (mesh.phase) {
            MeshPhaseUi.Starting -> add(stringResource(R.string.control_mesh_starting))
            MeshPhaseUi.Failed -> add(stringResource(R.string.control_mesh_failed))
            MeshPhaseUi.RelayPaused -> add(stringResource(R.string.mesh_relay_paused))
            MeshPhaseUi.Off -> add(stringResource(R.string.control_mesh_off))
            MeshPhaseUi.Running -> {
                add(stringResource(if (mesh.advertising) R.string.control_mesh_visible else R.string.control_mesh_hidden))
                add(stringResource(if (mesh.discovering) R.string.control_mesh_scanning else R.string.control_mesh_not_scanning))
            }
        }
        add(pluralStringResource(R.plurals.control_mesh_connected, mesh.connectedCount, mesh.connectedCount))
        add(pluralStringResource(R.plurals.control_mesh_nearby, mesh.nearbyCount, mesh.nearbyCount))
    }
    return parts.joinToString(stringResource(R.string.control_separator))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeshToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.heightIn(min = NexaTheme.dimens.minTouch),
        enabled = enabled,
    ) {
        NexaIcon(icon, contentDescription = null, size = ToggleButtonDefaults.IconSize)
        Text(
            text = label,
            modifier = Modifier.padding(start = ToggleButtonDefaults.IconSpacing),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A connected phone: tap opens PeerDetail (identified only); [Disconnect] drops the link. */
@Composable
fun ConnectedPeerRow(
    peer: ConnectedPeerUi,
    disconnecting: Boolean,
    onDisconnect: () -> Unit,
    onOpenPeer: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val label = peer.label
    val title = label.title.asString()
    val detailsLabel = stringResource(R.string.control_peer_details)
    val click = if (onOpenPeer != null) {
        Modifier.clickable(onClickLabel = detailsLabel, role = Role.Button, onClick = onOpenPeer)
    } else {
        Modifier.semantics(mergeDescendants = true) { }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .then(click)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val avatar = rememberIdenticon(label.avatarKeyHex)
        PeerAvatar(
            seed = avatar.seed,
            modifier = avatar.modifier,
            presence = !peer.identifying,
            ghost = label.isGhost,
            initials = if (peer.identifying) "?" else title,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (label.titleIsFingerprint) NexaTheme.textStyles.mono else MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = if (peer.identifying) stringResource(R.string.control_connected_identifying) else label.subtitle?.asString()
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = if (label.subtitleIsFingerprint && !peer.identifying) {
                        NexaTheme.textStyles.monoSubtitle
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    color = colors.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // TalkBack names the peer ("Disconnect Thandi"); the button is focused apart from the row.
        val disconnectLabel = stringResource(R.string.control_disconnect_peer, title)
        NexaButton(
            text = stringResource(R.string.control_disconnect),
            onClick = onDisconnect,
            modifier = Modifier.semantics { contentDescription = disconnectLabel },
            variant = NexaButtonVariant.Text,
            loading = disconnecting,
        )
    }
}

/** Battery level, power profile and the honest note about what NEXA costs in battery. */
@Composable
fun PowerCard(power: PowerCardUi, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    NexaCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = power.batteryPercent?.let { stringResource(R.string.control_power_percent, it) }
                    ?: stringResource(R.string.control_power_unknown),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            PowerProfileIndicator(state = power.profile)
        }
        Text(
            text = stringResource(if (power.saver) R.string.control_power_saver_on else R.string.control_power_saver_off),
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (power.saver) colors.warning else colors.onSurfaceMuted,
        )
        Text(
            text = stringResource(R.string.control_power_note),
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
    }
}

/** "Last contact with a peer: 3 minutes ago" or "no contact yet"; never called "sync". */
@Composable
fun LastContactRow(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexaIcon(NexaIcons.History, contentDescription = null, tint = NexaTheme.colors.onSurfaceMuted, size = 20.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = NexaTheme.colors.onSurface)
    }
}
