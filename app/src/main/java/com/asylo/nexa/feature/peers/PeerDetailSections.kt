// PeerDetailSections - Header, banners, cards and trust actions of the contact detail screen.
package com.asylo.nexa.feature.peers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.FingerprintLayout
import com.asylo.nexa.core.designsystem.component.FingerprintText
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.PresenceLabel
import com.asylo.nexa.core.designsystem.component.PresenceState
import com.asylo.nexa.core.designsystem.component.TrustChip
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.RelativeTime
import com.asylo.nexa.core.ui.label
import com.asylo.nexa.core.ui.rememberIdenticon
import com.asylo.nexa.core.ui.spokenLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeerHeader(state: PeerDetailUiState.Content, nowMillis: Long, onCopied: () -> Unit) {
    val colors = NexaTheme.colors
    val avatar = rememberIdenticon(state.avatarKeyHex)
    val title = state.title
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PeerAvatar(
            seed = avatar.seed,
            modifier = avatar.modifier,
            size = NexaTheme.dimens.avatarLarge,
            ghost = state.isGhostPeer,
            initials = (title as? PeerTitleUi.Name)?.name,
        )
        val titleStyle = MaterialTheme.typography.headlineMedium
        val spokenTitle = title.spokenOrNull()
        Text(
            text = title.text(),
            modifier = Modifier.semantics {
                heading()
                if (spokenTitle != null) contentDescription = spokenTitle
            },
            style = if (title is PeerTitleUi.Fingerprint) titleStyle.copy(fontFamily = FontFamily.Monospace) else titleStyle,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        val fingerprint = state.fingerprint
        if (title is PeerTitleUi.Name && fingerprint != null) {
            FingerprintText(fp = fingerprint, color = colors.onSurfaceMuted, onCopy = onCopied)
        }
        val notes = buildList {
            if (state.isGhostPeer) add(stringResource(R.string.peer_detail_ghost))
            if (fingerprint == null) add(stringResource(R.string.peer_detail_no_key))
        }
        if (notes.isNotEmpty()) {
            Text(notes.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PresenceLabel(
                state = presenceStateOf(state.presence, state.lastSeenAt, nowMillis),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            TrustChip(level = state.trust, modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
}

@Composable
private fun presenceStateOf(presence: PeerPresenceUi, lastSeenAt: Long?, nowMillis: Long): PresenceState =
    when (presence) {
        PeerPresenceUi.Connected -> PresenceState.Connected
        PeerPresenceUi.InRange -> PresenceState.InRange
        PeerPresenceUi.Away -> PresenceState.Away(RelativeTime.of(lastSeenAt, nowMillis).label())
    }

/** ErrorContainer banner: the key changed since it was last verified. */
@Composable
internal fun KeyChangedBanner(canVerify: Boolean, onVerify: () -> Unit) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.errorContainer)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexaIcon(NexaIcons.Warning, contentDescription = null, tint = colors.onErrorContainer, size = 20.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.peer_detail_key_changed),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onErrorContainer,
            )
            NexaButton(
                text = stringResource(R.string.peer_detail_verify),
                onClick = onVerify,
                modifier = Modifier.align(Alignment.End),
                variant = NexaButtonVariant.Text,
                enabled = canVerify,
                containerColorOverride = colors.onErrorContainer,
            )
        }
    }
}

@Composable
internal fun PeerPrimaryActions(hasKey: Boolean, onMessage: () -> Unit, onVerify: () -> Unit) {
    val needsKey = stringResource(R.string.peer_detail_verify_needs_key)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NexaButton(
                text = stringResource(R.string.peer_detail_message),
                onClick = onMessage,
                modifier = Modifier.weight(1f),
                leadingIcon = NexaIcons.Forum,
            )
            NexaButton(
                text = stringResource(R.string.peer_detail_verify),
                onClick = onVerify,
                modifier = Modifier
                    .weight(1f)
                    .then(if (hasKey) Modifier else Modifier.semantics { stateDescription = needsKey }),
                variant = NexaButtonVariant.Secondary,
                enabled = hasKey,
                leadingIcon = NexaIcons.VerifiedUser,
            )
        }
        if (!hasKey) {
            Text(
                text = needsKey,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium,
                color = NexaTheme.colors.onSurfaceMuted,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
internal fun PeerSecurityCard(security: PeerSecurityUi, hasKey: Boolean, onOpenSafety: () -> Unit) {
    val colors = NexaTheme.colors
    val (icon, tint) = when (security) {
        PeerSecurityUi.NotEncrypted -> NexaIcons.LockOpen to colors.warning
        PeerSecurityUi.Encrypted -> NexaIcons.Lock to colors.success
        PeerSecurityUi.CantSendUntilVerified -> NexaIcons.GppMaybe to colors.onSurfaceMuted
        PeerSecurityUi.Blocked -> NexaIcons.Block to colors.errorText
    }
    val (title, body) = when (security) {
        PeerSecurityUi.NotEncrypted -> R.string.peer_detail_security_open_title to R.string.peer_detail_security_open_body
        PeerSecurityUi.Encrypted -> R.string.peer_detail_security_encrypted_title to R.string.peer_detail_security_encrypted_body
        PeerSecurityUi.CantSendUntilVerified -> R.string.peer_detail_security_unverified_title to
            if (hasKey) R.string.peer_detail_security_unverified_body else R.string.peer_detail_security_no_key_body
        PeerSecurityUi.Blocked -> R.string.peer_detail_security_blocked_title to R.string.peer_detail_security_blocked_body
    }
    NexaCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenSafety) {
        CardHeading(stringResource(R.string.peer_detail_security_heading))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NexaIcon(icon, contentDescription = null, tint = tint)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.peer_detail_security_action), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            NexaIcon(NexaIcons.ChevronRight, contentDescription = null, tint = colors.primary, size = 20.dp)
        }
    }
}

@Composable
internal fun PeerDetailsCard(state: PeerDetailUiState.Content, nowMillis: Long, onCopied: () -> Unit) {
    val colors = NexaTheme.colors
    var showFull by rememberSaveable { mutableStateOf(false) }
    NexaCard(modifier = Modifier.fillMaxWidth()) {
        CardHeading(stringResource(R.string.peer_detail_details_heading))
        DetailRow(
            label = stringResource(R.string.peer_detail_keys_exchanged),
            value = relativeOrNotYet(state.keysExchangedAt, nowMillis),
        )
        DetailRow(
            label = stringResource(R.string.peer_detail_last_seen),
            value = relativeOrNotYet(state.lastSeenAt, nowMillis),
        )
        val fingerprint = state.fingerprint ?: return@NexaCard
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.peer_detail_full_fingerprint),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            val toggleDescription = stringResource(
                if (showFull) R.string.peer_detail_hide_full_fingerprint else R.string.peer_detail_show_full_fingerprint,
            )
            NexaButton(
                text = stringResource(if (showFull) R.string.peer_detail_hide else R.string.peer_detail_show),
                onClick = { showFull = !showFull },
                modifier = Modifier.semantics { contentDescription = toggleDescription },
                variant = NexaButtonVariant.Text,
            )
        }
        if (showFull) {
            FingerprintText(
                fp = fingerprint,
                form = FingerprintForm.Full,
                layout = FingerprintLayout.Grid,
                onCopy = onCopied,
            )
        }
    }
}

@Composable
private fun relativeOrNotYet(at: Long?, nowMillis: Long): String {
    val relative = RelativeTime.of(at, nowMillis)
    return if (relative == RelativeTime.None) stringResource(R.string.peer_detail_not_yet) else relative.spokenLabel()
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = NexaTheme.colors.onSurfaceMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = NexaTheme.colors.onSurface, textAlign = TextAlign.End)
    }
}

@Composable
private fun CardHeading(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = NexaTheme.colors.onSurfaceMuted,
    )
}

/** Remove trust · Block this device, or Unblock. Trust is only ever granted on VerifyPeer. */
@Composable
internal fun PeerTrustActions(trust: TrustLevel, busy: Boolean, onAction: (PeerDetailAction) -> Unit) {
    val colors = NexaTheme.colors
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        if (trust == TrustLevel.Trusted) {
            NexaButton(
                text = stringResource(R.string.peer_detail_remove_trust),
                onClick = { onAction(PeerDetailAction.RemoveTrustClicked) },
                variant = NexaButtonVariant.Text,
                enabled = !busy,
                leadingIcon = NexaIcons.GppMaybe,
            )
        }
        if (trust == TrustLevel.Blocked) {
            NexaButton(
                text = stringResource(R.string.peer_detail_unblock),
                onClick = { onAction(PeerDetailAction.Unblock) },
                variant = NexaButtonVariant.Text,
                enabled = !busy,
                loading = busy,
            )
        } else {
            NexaButton(
                text = stringResource(R.string.peer_detail_block),
                onClick = { onAction(PeerDetailAction.BlockClicked) },
                variant = NexaButtonVariant.Text,
                enabled = !busy,
                leadingIcon = NexaIcons.Block,
                containerColorOverride = colors.errorText,
            )
        }
    }
}
