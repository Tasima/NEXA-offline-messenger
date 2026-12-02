// NewChatSheet - "New chat" bottom sheet: scan, nearby, known contacts without a chat, groups.
package com.asylo.nexa.feature.conversations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.component.TrustChip
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.nexaFocusRing
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.messaging.MessagingUiMapper
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi

/** Test tag on the sheet's content column. */
const val NEW_CHAT_SHEET_TAG = "new_chat_sheet"

/**
 * Local-state sheet (not a route). Every entry closes the sheet before navigating. "New group"
 * opens the Groups placeholder, which explains why groups don't exist yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewChatSheet(
    sheet: NewChatSheetUi,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onScan: () -> Unit,
    onNearby: () -> Unit,
    onOpenChat: (String) -> Unit,
    onGroups: () -> Unit,
) {
    NexaModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(NEW_CHAT_SHEET_TAG),
        ) {
            item(key = "title") {
                Text(
                    text = stringResource(R.string.new_chat_title),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    color = NexaTheme.colors.onSurface,
                )
            }
            item(key = "scan") {
                SettingsRow(
                    title = stringResource(R.string.new_chat_scan),
                    subtitle = stringResource(R.string.new_chat_scan_body),
                    icon = NexaIcons.QrCodeScanner,
                    trailing = SettingsTrailing.Chevron,
                    onClick = onScan,
                )
            }
            item(key = "nearby") {
                val subtitle = if (sheet.inRangeCount > 0) {
                    pluralStringResource(R.plurals.new_chat_nearby_in_range, sheet.inRangeCount, sheet.inRangeCount)
                } else {
                    stringResource(R.string.new_chat_nearby_none)
                }
                SettingsRow(
                    title = stringResource(R.string.new_chat_nearby),
                    subtitle = subtitle,
                    icon = NexaIcons.Radar,
                    trailing = SettingsTrailing.Chevron,
                    onClick = onNearby,
                )
            }
            if (sheet.knownContacts.isNotEmpty()) {
                item(key = "contacts-header") { SectionHeader(stringResource(R.string.new_chat_known_contacts)) }
                items(sheet.knownContacts, key = { "contact-${it.peerId}" }) { contact ->
                    ContactRow(contact, nowMillis, onClick = { onOpenChat(contact.peerId) })
                }
            }
            item(key = "group") {
                SettingsRow(
                    title = stringResource(R.string.new_chat_group),
                    subtitle = stringResource(R.string.new_chat_group_body),
                    icon = NexaIcons.Group,
                    trailing = SettingsTrailing.Chevron,
                    onClick = onGroups,
                )
            }
            item(key = "bottom-space") { Spacer(Modifier.heightIn(min = 16.dp)) }
        }
    }
}

@Composable
private fun ContactRow(contact: ContactRowUi, nowMillis: Long, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val seed = remember(contact.fingerprintHex) { MessagingUiMapper.identiconSeed(contact.fingerprintHex) }
        PeerAvatar(
            seed = seed,
            presence = if (contact.presence == PeerPresenceUi.Connected) true else null,
            ghost = contact.isGhost,
            initials = contact.title.take(1),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PeerTitle(contact.title, contact.titleIsFingerprint)
            SubtitleLine(contact.titleIsFingerprint, contact.shortFingerprint, contact.isGhost, contact.presence, nowMillis)
        }
        if (contact.trust == TrustLevel.Trusted) TrustChip(contact.trust)
    }
}
