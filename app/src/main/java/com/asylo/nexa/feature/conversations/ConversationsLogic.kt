// ConversationsLogic - Pure rules of the Chats tab: rows, filters, search, empty reasons, mesh banner.
package com.asylo.nexa.feature.conversations

import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshPhase
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.util.IdentityDisplay
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.feature.chat.MessagingUiMapper
import com.asylo.nexa.feature.chat.PeerPresenceUi

/** Live peer data the rows are built from. */
data class PeerInputs(
    val contacts: Map<String, PeerProfile> = emptyMap(),
    val connectivity: ConnectivityState = ConnectivityState(),
    val discovered: List<PeerEntity> = emptyList(),
)

/**
 * Rules (JVM-tested):
 * - One row per conversation summary, self excluded; peer names and keys come from the contacts.
 * - Ghost peers are titled by their Short fingerprint ([IdentityDisplay]).
 * - Sort: newest message, then last seen, then title.
 * - "All" excludes BLOCKED; Connected / Trusted exclude BLOCKED too; Blocked shows only BLOCKED.
 * - Search matches the title, the display name and the fingerprint (spaces ignored).
 */
object ConversationsLogic {

    fun rows(
        summaries: List<ConversationSummary>,
        peers: PeerInputs,
        localDeviceId: String,
    ): List<ConversationRowUi> =
        summaries
            .asSequence()
            .filter { it.peerDeviceId != localDeviceId && it.peerDeviceId.isNotBlank() }
            .distinctBy { it.peerDeviceId }
            .map { summary -> rowOf(summary, peers) }
            .sortedWith(
                compareByDescending<ConversationRowUi> { it.timestampMillis }
                    .thenByDescending { it.lastSeenMillis }
                    .thenBy { it.title.lowercase() },
            )
            .toList()

    private fun rowOf(summary: ConversationSummary, peers: PeerInputs): ConversationRowUi {
        val peerId = summary.peerDeviceId
        val profile = peers.contacts[peerId]
        val fingerprint = KeyFingerprint.ofOrNull(profile?.publicKey)
        val label = IdentityDisplay.labelFor(profile?.displayName, fingerprint, peerId)
        return ConversationRowUi(
            peerId = peerId,
            title = label.title,
            titleIsFingerprint = label.titleIsFingerprint,
            shortFingerprint = label.fingerprintSubtitle,
            fingerprintHex = fingerprint?.hex,
            isGhost = label.isGhost,
            preview = summary.lastBody,
            previewOutgoing = summary.lastIsOutgoing,
            lastDelivery = if (summary.lastIsOutgoing) MessagingUiMapper.deliveryOf(summary.lastDelivery) else null,
            lastRelayEndsAt = MessagingUiMapper.relayWindowEndsAt(summary.lastAt, summary.lastDelivery),
            timestampMillis = summary.lastAt,
            presence = MessagingUiMapper.presenceOf(peerId, peers.connectivity, peers.discovered, profile?.lastSeen),
            trust = MessagingUiMapper.trustOf(profile?.visibility),
            lastSeenMillis = profile?.lastSeen ?: 0L,
        )
    }

    fun matchesFilter(row: ConversationRowUi, filter: ConversationFilter): Boolean = when (filter) {
        ConversationFilter.All -> row.trust != TrustLevel.Blocked
        ConversationFilter.Connected -> row.trust != TrustLevel.Blocked && row.presence == PeerPresenceUi.Connected
        ConversationFilter.Trusted -> row.trust == TrustLevel.Trusted
        ConversationFilter.Blocked -> row.trust == TrustLevel.Blocked
    }

    /** The title already is the display name, or the fingerprint for Ghost and nameless peers. */
    fun matchesQuery(row: ConversationRowUi, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        if (row.title.contains(needle, ignoreCase = true)) return true
        val hexNeedle = needle.replace(" ", "")
        return hexNeedle.isNotEmpty() && row.fingerprintHex?.contains(hexNeedle, ignoreCase = true) == true
    }

    fun visibleRows(rows: List<ConversationRowUi>, filter: ConversationFilter, query: String): List<ConversationRowUi> =
        rows.filter { matchesFilter(it, filter) && matchesQuery(it, query) }

    /**
     * Search wins. Without any non-blocked conversation every filter but Blocked shows the
     * "no conversations yet" state (with its Find nearby / Scan QR actions).
     */
    fun emptyReason(
        allRows: List<ConversationRowUi>,
        visible: List<ConversationRowUi>,
        filter: ConversationFilter,
        query: String,
    ): ConversationsEmpty? = when {
        visible.isNotEmpty() -> null
        query.isNotBlank() -> ConversationsEmpty.NoSearchMatch(query.trim())
        filter == ConversationFilter.Blocked -> ConversationsEmpty.NothingInFilter(filter)
        filter == ConversationFilter.All || allRows.none { it.trust != TrustLevel.Blocked } ->
            ConversationsEmpty.NoConversations
        else -> ConversationsEmpty.NothingInFilter(filter)
    }

    /**
     * Only blocking problems: no Nearby permission, then both radios off, then a mesh that is
     * neither starting nor doing any radio work (the same rule as the status bar's "Mesh off").
     */
    fun banner(
        nearbyGranted: Boolean,
        device: DeviceStatus,
        mesh: MeshStatus,
        connectivity: ConnectivityState,
    ): MeshBanner? {
        if (!nearbyGranted) return MeshBanner.NoAccess
        if (device.bluetoothEnabled == false && device.wifiEnabled == false) return MeshBanner.RadiosOff
        val working = connectivity.isAdvertising || connectivity.isDiscovering ||
            connectivity.connectedDeviceIds.isNotEmpty() || connectivity.connectedEndpointIds.isNotEmpty()
        return if (working || mesh.phase == MeshPhase.Starting) null else MeshBanner.MeshOff
    }

    /** Known peers without a conversation, blocked and self excluded; nearest and newest first. */
    fun knownContacts(
        peers: PeerInputs,
        conversationPeerIds: Set<String>,
        localDeviceId: String,
    ): List<ContactRowUi> =
        peers.contacts.values
            .asSequence()
            .filter { it.deviceId != localDeviceId && it.deviceId !in conversationPeerIds }
            .filter { MessagingUiMapper.trustOf(it.visibility) != TrustLevel.Blocked }
            .map { profile ->
                val fingerprint = KeyFingerprint.ofOrNull(profile.publicKey)
                val label = IdentityDisplay.labelFor(profile.displayName, fingerprint, profile.deviceId)
                profile.lastSeen to ContactRowUi(
                    peerId = profile.deviceId,
                    title = label.title,
                    titleIsFingerprint = label.titleIsFingerprint,
                    shortFingerprint = label.fingerprintSubtitle,
                    fingerprintHex = fingerprint?.hex,
                    isGhost = label.isGhost,
                    trust = MessagingUiMapper.trustOf(profile.visibility),
                    presence = MessagingUiMapper.presenceOf(
                        profile.deviceId,
                        peers.connectivity,
                        peers.discovered,
                        profile.lastSeen,
                    ),
                )
            }
            .sortedWith(
                compareBy<Pair<Long, ContactRowUi>> { presenceRank(it.second.presence) }
                    .thenByDescending { it.first }
                    .thenBy { it.second.title.lowercase() },
            )
            .map { it.second }
            .toList()

    private fun presenceRank(presence: PeerPresenceUi): Int = when (presence) {
        PeerPresenceUi.Connected -> 0
        PeerPresenceUi.InRange, PeerPresenceUi.Connecting -> 1
        else -> 2
    }

    /** Devices in range for the sheet's "Nearby devices" row. */
    fun inRangeCount(connectivity: ConnectivityState, discovered: List<PeerEntity>): Int =
        maxOf(connectivity.discoveredEndpointCount, discovered.size)
}
