// ChatTopBar - Chat header: back, identicon, title, fingerprint, security chip, presence, details.
package com.asylo.nexa.feature.chat.component

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.PresenceLabel
import com.asylo.nexa.core.designsystem.component.fingerprintGroups
import com.asylo.nexa.core.designsystem.component.fingerprintSpoken
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.feature.chat.ChatSecurity
import com.asylo.nexa.core.ui.messaging.MessagingUiMapper
import com.asylo.nexa.feature.chat.PeerHeaderUi
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi
import com.asylo.nexa.core.ui.messaging.toPresenceState

/**
 * Custom header rather than NexaTopBar: the subtitle carries a fingerprint, a security chip and a
 * presence label, and it may wrap at large font scales (a TopAppBar would clip it). The header
 * area and the (i) button both open PeerDetail.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ChatTopBar(
    peer: PeerHeaderUi,
    security: ChatSecurity?,
    nowMillis: Long,
    onBack: () -> Unit,
    onOpenPeer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val details = stringResource(R.string.chat_contact_details)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            NexaIcon(NexaIcons.ArrowBack, stringResource(R.string.common_back), tint = colors.onSurface)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .nexaFocusRing(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = details, onClick = onOpenPeer)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val seed = remember(peer.fingerprintHex) { MessagingUiMapper.identiconSeed(peer.fingerprintHex) }
            PeerAvatar(
                seed = seed,
                presence = if (peer.presence == PeerPresenceUi.Connected) true else null,
                ghost = peer.isGhost,
                initials = peer.title.take(1),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HeaderTitle(peer)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    HeaderSubtitle(peer)
                    if (security != null) SecurityChip(security)
                    peer.presence.toPresenceState(nowMillis)?.let { PresenceLabel(it) }
                }
            }
        }
        IconButton(onClick = onOpenPeer) {
            NexaIcon(NexaIcons.Info, details, tint = colors.onSurface)
        }
    }
}

@Composable
private fun HeaderTitle(peer: PeerHeaderUi) {
    val colors = NexaTheme.colors
    val spoken = if (peer.titleIsFingerprint) {
        stringResource(R.string.identity_fingerprint_spoken, fingerprintSpoken(fingerprintGroups(peer.title, FingerprintForm.Short)))
    } else {
        peer.title
    }
    // A fingerprint title is the peer's only identity (Ghost / nameless): it wraps between groups
    // and is never cut off. A name may ellipsize: its fingerprint is in the subtitle.
    Text(
        text = peer.title,
        modifier = Modifier.semantics {
            heading()
            contentDescription = spoken
        },
        style = if (peer.titleIsFingerprint) NexaTheme.textStyles.monoVerify else MaterialTheme.typography.headlineMedium,
        color = colors.onSurface,
        maxLines = if (peer.titleIsFingerprint) Int.MAX_VALUE else 1,
        overflow = if (peer.titleIsFingerprint) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

@Composable
private fun HeaderSubtitle(peer: PeerHeaderUi) {
    val colors = NexaTheme.colors
    val short = peer.shortFingerprint
    when {
        short != null -> {
            val spoken = stringResource(
                R.string.identity_fingerprint_spoken,
                fingerprintSpoken(fingerprintGroups(short, FingerprintForm.Short)),
            )
            Text(
                text = short,
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                style = NexaTheme.textStyles.monoSubtitle,
                color = colors.onSurfaceMuted,
                maxLines = 1,
            )
        }
        peer.titleIsFingerprint && peer.isGhost -> SubtitleText(stringResource(R.string.chat_ghost))
        !peer.titleIsFingerprint -> SubtitleText(stringResource(R.string.chat_no_key))
    }
}

@Composable
private fun SubtitleText(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = NexaTheme.colors.onSurfaceMuted, maxLines = 1)
}

/** lock_open + "Open" (Warning glyph) or lock + "Encrypted" (Success glyph); text stays muted. */
@Composable
internal fun SecurityChip(security: ChatSecurity, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val (icon, label, spoken, tint) = when (security) {
        ChatSecurity.Open -> SecurityChipSpec(
            NexaIcons.LockOpen,
            R.string.chat_security_open,
            R.string.chat_security_open_spoken,
            colors.warning,
        )
        ChatSecurity.Encrypted -> SecurityChipSpec(
            NexaIcons.Lock,
            R.string.chat_security_encrypted,
            R.string.chat_security_encrypted_spoken,
            colors.success,
        )
    }
    val description = stringResource(spoken)
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NexaIcon(icon, contentDescription = null, tint = tint, size = 14.dp)
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
    }
}

private data class SecurityChipSpec(
    val icon: Int,
    val label: Int,
    val spoken: Int,
    val tint: Color,
)
