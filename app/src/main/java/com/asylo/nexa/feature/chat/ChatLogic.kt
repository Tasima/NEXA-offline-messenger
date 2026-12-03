// ChatLogic - Pure rules of the Chat screen: send gates, security claim, header and the bubble list.
package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.designsystem.component.ephemeral.DeliveryIndicator
import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.util.IdentityDisplay
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.messaging.MessageDays
import com.asylo.nexa.core.ui.messaging.MessagingUiMapper
import com.asylo.nexa.core.ui.messaging.PeerPresenceUi

/** The parts of a stored peer profile the chat uses (no key bytes, comparable by value). */
data class PeerSnapshot(
    val displayName: String?,
    val visibility: PeerVisibility,
    val profileKeyHex: String?,
    val lastSeenMillis: Long,
) {
    companion object {
        fun of(profile: PeerProfile): PeerSnapshot = PeerSnapshot(
            displayName = profile.displayName,
            visibility = profile.visibility,
            profileKeyHex = KeyFingerprint.ofOrNull(profile.publicKey)?.hex,
            lastSeenMillis = profile.lastSeen,
        )
    }
}

/** Key used for encryption, as read from the key store. */
sealed interface PeerKeyState {
    data object Loading : PeerKeyState
    data object Missing : PeerKeyState
    data class Present(val fingerprintHex: String) : PeerKeyState
}

/** An optimistic send that exists only in the [ChatOutbox] (memory) until the stored message shows up. */
data class PendingSend(
    val clientId: String,
    val text: String,
    val createdAtMillis: Long,
    val status: PendingStatus,
)

sealed interface PendingStatus {
    data object Sending : PendingStatus
    data class Sent(val bundleId: String) : PendingStatus
    data class Failed(val reason: SendFailure) : PendingStatus
}

/**
 * Rules (JVM-tested):
 * - Gate: BLOCKED always blocks. Trusted-only blocks a peer that isn't TRUSTED, then a trusted peer
 *   without a stored key (the engine would refuse with NO_PEER_KEY). Open mode needs no key.
 * - Security claim: Open in Open mode; Encrypted only in Trusted-only for a trusted peer with a
 *   key; none while sending is blocked. Incoming messages are never claimed to be authenticated.
 * - List: stored and optimistic bubbles in time order with local-day headers, reversed (newest
 *   first) for `reverseLayout`; an optimistic bubble keeps its client-id key once stored.
 */
object ChatLogic {

    fun sendBlockOf(visibility: PeerVisibility?, mode: MessagingSecurityMode, key: PeerKeyState): SendBlock? = when {
        visibility == PeerVisibility.BLOCKED -> SendBlock.Blocked
        mode == MessagingSecurityMode.REQUIRE_TRUSTED && visibility != PeerVisibility.TRUSTED -> SendBlock.NotTrusted
        mode == MessagingSecurityMode.REQUIRE_TRUSTED && key == PeerKeyState.Missing -> SendBlock.NoKey
        else -> null
    }

    /** A change to TRUSTED from a known, non-trusted visibility (never the first value seen). */
    fun becameTrusted(previous: PeerVisibility?, current: PeerVisibility): Boolean =
        previous != null && previous != PeerVisibility.TRUSTED && current == PeerVisibility.TRUSTED

    /** "Encrypted" is claimed only once the key store has confirmed the peer's key. */
    fun securityOf(mode: MessagingSecurityMode, block: SendBlock?, key: PeerKeyState): ChatSecurity? = when {
        block != null -> null
        mode == MessagingSecurityMode.OPEN -> ChatSecurity.Open
        key is PeerKeyState.Present -> ChatSecurity.Encrypted
        else -> null
    }

    fun header(
        peerId: String,
        snapshot: PeerSnapshot?,
        key: PeerKeyState,
        presence: PeerPresenceUi,
    ): PeerHeaderUi {
        val keyHex = (key as? PeerKeyState.Present)?.fingerprintHex ?: snapshot?.profileKeyHex
        val fingerprint = keyHex?.let(::KeyFingerprint)
        val label = IdentityDisplay.labelFor(snapshot?.displayName, fingerprint, peerId)
        return PeerHeaderUi(
            peerId = peerId,
            title = label.title,
            titleIsFingerprint = label.titleIsFingerprint,
            shortFingerprint = label.fingerprintSubtitle,
            fingerprintHex = keyHex,
            avatarKeyHex = snapshot?.profileKeyHex,
            isGhost = label.isGhost,
            hasKey = key is PeerKeyState.Present,
            trust = MessagingUiMapper.trustOf(snapshot?.visibility),
            presence = presence,
        )
    }

    fun buildItems(
        messages: List<ConversationMessage>,
        pending: List<PendingSend>,
        offsetAt: (Long) -> Int,
    ): List<ChatItem> {
        val storedIds = messages.mapTo(HashSet()) { it.id }
        val aliases = pending.mapNotNull { p -> (p.status as? PendingStatus.Sent)?.let { it.bundleId to p.clientId } }.toMap()
        val stored = messages.map { message ->
            ChatItem.Bubble(
                key = aliases[message.id] ?: message.id,
                messageId = message.id,
                text = message.body,
                outgoing = message.isOutgoing,
                timeMillis = message.timestampMillis,
                delivery = if (message.isOutgoing) MessagingUiMapper.deliveryOf(message.delivery) else null,
                relayEndsAt = message.relayWindowEndsAt,
                failure = null,
                local = false,
            )
        }
        val optimistic = pending
            .filter { p -> (p.status as? PendingStatus.Sent)?.bundleId !in storedIds }
            .map { p ->
                val failed = p.status as? PendingStatus.Failed
                ChatItem.Bubble(
                    key = p.clientId,
                    messageId = (p.status as? PendingStatus.Sent)?.bundleId,
                    text = p.text,
                    outgoing = true,
                    timeMillis = p.createdAtMillis,
                    delivery = if (failed != null) DeliveryIndicator.Failed else DeliveryIndicator.Sending,
                    relayEndsAt = null,
                    failure = failed?.reason,
                    local = true,
                )
            }
        val chronological = (stored + optimistic).sortedBy { it.timeMillis }
        val withHeaders = ArrayList<ChatItem>(chronological.size + 4)
        var currentDay: Long? = null
        for (bubble in chronological) {
            val day = MessageDays.localDay(bubble.timeMillis, offsetAt(bubble.timeMillis))
            if (day != currentDay) {
                withHeaders += ChatItem.DayHeader(key = "day-$day", dayMillis = bubble.timeMillis)
                currentDay = day
            }
            withHeaders += bubble
        }
        return withHeaders.asReversed().toList()
    }
}
