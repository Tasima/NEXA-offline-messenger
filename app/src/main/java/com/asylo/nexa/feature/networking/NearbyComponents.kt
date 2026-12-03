// NearbyComponents - Mesh card, peer rows and the collapsible Blocked header of the Nearby tab.
package com.asylo.nexa.feature.networking

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.NexaSpinner
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.PresenceLabel
import com.asylo.nexa.core.designsystem.component.PresenceState
import com.asylo.nexa.core.designsystem.component.TrustChip
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.RelativeTime
import com.asylo.nexa.core.ui.label
import com.asylo.nexa.core.ui.rememberIdenticon
import com.asylo.nexa.core.ui.rememberNow

/** Which section a row sits in: it decides the trailing action. */
enum class NearbyRowKind { Connected, InRange, Unidentified, Blocked }

/** Older than this, a row shows "Last seen 2m" (blueprint 5.9). */
private const val LAST_SEEN_AFTER_MS = 60_000L

/**
 * "Visible as ..." card: what other phones see, whether this phone is discoverable and scanning
 * (icon + text, never colour alone), the wavy indicator while discovering (absent when Reduce
 * motion is on; the "Scanning" label stays), and battery-saver / Wi-Fi notes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun MeshCard(mesh: MeshCardUi, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    NexaCard(modifier = modifier.fillMaxWidth()) {
        val title = when {
            mesh.advertising && mesh.visibleAs != null -> stringResource(R.string.nearby_mesh_visible_as, mesh.visibleAs)
            mesh.advertising -> stringResource(R.string.nearby_mesh_visible)
            mesh.advertisingPaused -> stringResource(R.string.nearby_mesh_hidden)
            else -> stringResource(R.string.nearby_mesh_not_visible)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StatusItem(
                icon = if (mesh.advertising) NexaIcons.Visibility else NexaIcons.VisibilityOff,
                text = stringResource(if (mesh.advertising) R.string.nearby_mesh_discoverable else R.string.nearby_mesh_not_discoverable),
                active = mesh.advertising,
            )
            StatusItem(
                icon = NexaIcons.Radar,
                text = stringResource(
                    when {
                        mesh.discovering -> R.string.nearby_mesh_scanning
                        mesh.discoveryPaused -> R.string.nearby_mesh_scanning_paused
                        else -> R.string.nearby_mesh_not_scanning
                    },
                ),
                active = mesh.discovering,
            )
        }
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
        if (mesh.advertising) {
            Note(text = stringResource(R.string.nearby_mesh_name_note), icon = NexaIcons.Info, tint = colors.onSurfaceMuted)
        } else if (mesh.advertisingPaused) {
            // Pausing only stops advertising: links and outgoing requests still announce the name.
            Note(text = stringResource(R.string.nearby_mesh_hidden_note), icon = NexaIcons.Info, tint = colors.onSurfaceMuted)
        }
        if (mesh.batterySaver) {
            Note(text = stringResource(R.string.nearby_mesh_battery_saver), icon = NexaIcons.EnergySavingsLeaf, tint = colors.warning)
        }
        if (mesh.wifiOff) {
            Note(text = stringResource(R.string.nearby_mesh_wifi_off), icon = NexaIcons.WifiOff, tint = colors.onSurfaceMuted)
        }
    }
}

@Composable
private fun StatusItem(@DrawableRes icon: Int, text: String, active: Boolean) {
    val colors = NexaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NexaIcon(icon, contentDescription = null, tint = if (active) colors.onSurface else colors.onSurfaceMuted, size = 16.dp)
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (active) colors.onSurface else colors.onSurfaceMuted)
    }
}

@Composable
private fun Note(text: String, @DrawableRes icon: Int, tint: Color) {
    Row(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexaIcon(icon, contentDescription = null, tint = tint, size = 16.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = NexaTheme.colors.onSurfaceMuted)
    }
}

/**
 * One peer. Identified rows open PeerDetail on tap; the trailing button is Message (connected),
 * Connect / Cancel / Retry (in range, not identified) or a chevron (blocked).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NearbyPeerRow(
    peer: NearbyPeerUi,
    kind: NearbyRowKind,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
    onMessage: () -> Unit,
    onOpenPeer: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val label = peer.label
    val title = label.title.asString()
    val detailsLabel = stringResource(R.string.nearby_peer_details)
    // One TalkBack node per row (texts merged); the trailing button stays separately focusable.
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
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val avatar = rememberIdenticon(label.avatarKeyHex)
        PeerAvatar(
            seed = avatar.seed,
            modifier = avatar.modifier,
            presence = if (kind == NearbyRowKind.Connected) true else null,
            ghost = label.isGhost,
            initials = if (kind == NearbyRowKind.Unidentified) "?" else title,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = if (label.titleIsFingerprint) NexaTheme.textStyles.mono else MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            label.subtitle?.let { subtitle ->
                Text(
                    text = subtitle.asString(),
                    style = if (label.subtitleIsFingerprint) NexaTheme.textStyles.monoSubtitle else MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                RowStatus(peer, kind)
            }
        }
        RowAction(peer, kind, title, onConnect = onConnect, onCancel = onCancel, onMessage = onMessage, onOpenPeer = onOpenPeer)
    }
}

@Composable
private fun RowStatus(peer: NearbyPeerUi, kind: NearbyRowKind) {
    val colors = NexaTheme.colors
    when (peer.connect) {
        ConnectUi.Requesting, ConnectUi.Handshaking -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NexaSpinner(size = 14.dp, color = colors.primary)
            val res = if (peer.connect == ConnectUi.Requesting) R.string.nearby_connect_requesting else R.string.nearby_connect_handshaking
            Text(stringResource(res), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
        }
        ConnectUi.Failed -> StatusText(NexaIcons.Error, colors.error, stringResource(R.string.nearby_connect_failed), colors.errorText)
        ConnectUi.TimedOut -> StatusText(NexaIcons.Schedule, colors.onSurfaceMuted, stringResource(R.string.nearby_connect_timed_out), colors.onSurfaceMuted)
        ConnectUi.Idle -> {
            peer.trust?.let { TrustChip(it) }
            if (kind == NearbyRowKind.Connected) {
                PresenceLabel(PresenceState.Connected)
            } else {
                LastSeen(peer.lastSeenAt)
            }
        }
    }
}

@Composable
private fun LastSeen(lastSeenAt: Long?) {
    if (lastSeenAt == null) return
    val now by rememberNow()
    if (now - lastSeenAt < LAST_SEEN_AFTER_MS) return
    PresenceLabel(PresenceState.Away(RelativeTime.of(lastSeenAt, now).label()))
}

@Composable
private fun StatusText(@DrawableRes icon: Int, iconTint: Color, text: String, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NexaIcon(icon, contentDescription = null, tint = iconTint, size = 16.dp)
        Text(text, style = MaterialTheme.typography.labelMedium, color = textColor)
    }
}

/** The trailing button; its TalkBack label names the peer ("Connect to Ben"), the visible text stays short. */
@Composable
private fun RowAction(
    peer: NearbyPeerUi,
    kind: NearbyRowKind,
    title: String,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
    onMessage: () -> Unit,
    onOpenPeer: (() -> Unit)?,
) {
    when (kind) {
        NearbyRowKind.Connected -> PeerAction(R.string.nearby_action_message, R.string.nearby_action_message_peer, title, onMessage)
        NearbyRowKind.InRange, NearbyRowKind.Unidentified -> when (peer.connect) {
            ConnectUi.Idle -> PeerAction(R.string.nearby_action_connect, R.string.nearby_action_connect_peer, title, onConnect)
            ConnectUi.Requesting, ConnectUi.Handshaking ->
                PeerAction(R.string.common_cancel, R.string.nearby_action_cancel_peer, title, onCancel)
            ConnectUi.Failed, ConnectUi.TimedOut ->
                PeerAction(R.string.nearby_action_retry, R.string.nearby_action_retry_peer, title, onConnect)
        }
        NearbyRowKind.Blocked -> if (onOpenPeer != null) {
            NexaIcon(NexaIcons.ChevronRight, contentDescription = null, tint = NexaTheme.colors.onSurfaceMuted)
        }
    }
}

@Composable
private fun PeerAction(@StringRes text: Int, @StringRes spoken: Int, peerTitle: String, onClick: () -> Unit) {
    val description = stringResource(spoken, peerTitle)
    NexaButton(
        text = stringResource(text),
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
        variant = NexaButtonVariant.Text,
    )
}

/** "BLOCKED (n)" header that expands / collapses the blocked rows (collapsed by default). */
@Composable
fun BlockedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val stateLabel = stringResource(if (expanded) R.string.nearby_blocked_expanded else R.string.nearby_blocked_collapsed)
    val actionLabel = stringResource(if (expanded) R.string.nearby_blocked_collapse else R.string.nearby_blocked_expand)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onToggle)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = stateLabel
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.nearby_section_blocked, count).uppercase(LocalConfiguration.current.locales[0]),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceMuted,
        )
        NexaIcon(
            icon = NexaIcons.ExpandMore,
            contentDescription = null,
            modifier = Modifier.rotate(if (expanded) 180f else 0f),
            tint = colors.onSurfaceMuted,
        )
    }
}
