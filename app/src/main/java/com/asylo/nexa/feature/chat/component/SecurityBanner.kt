// SecurityBanner - First list item: what is (and isn't) protected in this chat; collapsible to a chip.
package com.asylo.nexa.feature.chat.component

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.feature.chat.ChatSecurity

/** Test tag on the expanded banner. */
const val CHAT_SECURITY_BANNER_TAG = "chat_security_banner"

/**
 * Honest scope, always about messages you SEND; incoming messages are never authenticated.
 * - Open: Warning `lock_open`, "Messages you send aren't encrypted. Relays can read them, and
 *   anyone can fake a message from …".
 * - Encrypted (Trusted-only, trusted peer with a key): Success `lock`, "… encrypted for …'s phone
 *   (fingerprint). Messages you receive aren't checked …".
 */
@Composable
internal fun SecurityBanner(
    security: ChatSecurity,
    peerName: String,
    shortFingerprint: String?,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpenSafety: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val icon = if (security == ChatSecurity.Open) NexaIcons.LockOpen else NexaIcons.Lock
    val tint = if (security == ChatSecurity.Open) colors.warning else colors.success
    if (collapsed) {
        val chip = if (security == ChatSecurity.Open) R.string.chat_banner_chip_open else R.string.chat_banner_chip_encrypted
        val shape = RoundedCornerShape(percent = 50)
        Box(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .nexaFocusRing(shape)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.chat_banner_show), onClick = onToggle)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .border(1.dp, colors.outlineVariant, shape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexaIcon(icon, contentDescription = null, tint = tint, size = 16.dp)
                    Text(stringResource(chip), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                }
            }
        }
        return
    }
    val body = when (security) {
        ChatSecurity.Open -> stringResource(R.string.chat_banner_open, peerName)
        ChatSecurity.Encrypted -> stringResource(R.string.chat_banner_encrypted, peerName, shortFingerprint.orEmpty())
    }
    NexaCard(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp).testTag(CHAT_SECURITY_BANNER_TAG)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            NexaIcon(icon, contentDescription = null, tint = tint, size = 20.dp, modifier = Modifier.padding(top = 2.dp))
            Text(
                text = body,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            IconButton(onClick = onToggle) {
                NexaIcon(NexaIcons.ExpandMore, stringResource(R.string.chat_banner_hide), tint = colors.onSurfaceMuted)
            }
        }
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            NexaButton(
                text = stringResource(R.string.chat_banner_security_settings),
                onClick = onOpenSafety,
                variant = NexaButtonVariant.Text,
            )
        }
    }
}
