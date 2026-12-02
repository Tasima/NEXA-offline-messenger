// OwnRelayQueue - Limits the device-wide relay queue to the bundles of the signed-in account.
package com.asylo.nexa.feature.controlpanel

import com.asylo.nexa.core.domain.model.OutboundBundleInfo
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.repository.MessagingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

// TODO(P5-merge): this filter belongs in the data layer. Move it into MessagingEngine.relayQueue
//  (keep an `own` bundle only when its bundleId is an outgoing messageId stored for the active owner;
//  count every other bundle under carryingForOthers), then make ownRelayQueue return
//  messaging.relayQueue unchanged. Until then every screen that reads relayQueue must go through here.
/**
 * `MessagingRepository.relayQueue` is device-wide: it treats every bundle whose source is this
 * device as "own", and all accounts on the phone share the device ID. Shown as is, a Ghost's
 * queued messages would appear under the Standard account's "Your messages" (and the reverse).
 *
 * This keeps a bundle under `own` only when its ID is an outgoing message stored for the signed-in
 * account: `sendText` stores the message under the bundle ID, and `observeConversation` is
 * owner-scoped. Every other bundle only adds to `carryingForOthers`, so nothing about it is shown.
 *
 * It fails closed: while the account's history loads, when it can't be read, or for a message
 * older than the newest [HISTORY_LIMIT] of its conversation, the bundle counts as carried for others.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun ownRelayQueue(messaging: MessagingRepository): Flow<RelayQueueSnapshot> {
    val ownMessageIds: Flow<Set<String>> = messaging.relayQueue
        .map { snapshot -> snapshot.own.map(OutboundBundleInfo::destinationId).toSortedSet() }
        .distinctUntilChanged()
        .flatMapLatest { peers ->
            if (peers.isEmpty()) {
                flowOf(emptySet<String>())
            } else {
                combine(peers.map { peer -> outgoingMessageIds(messaging, peer) }) { perPeer ->
                    perPeer.flatMap { it }.toSet()
                }
            }
        }
        .distinctUntilChanged()
    return combine(messaging.relayQueue, ownMessageIds) { snapshot, ids -> OwnRelayQueue.partition(snapshot, ids) }
}

private fun outgoingMessageIds(messaging: MessagingRepository, peer: String): Flow<Set<String>> =
    messaging.observeConversation(peer, OwnRelayQueue.HISTORY_LIMIT)
        .map { messages -> messages.filter { it.isOutgoing }.map { it.id }.toSet() }
        .catch { emit(emptySet()) }

/** Pure part of [ownRelayQueue], JVM-tested. */
object OwnRelayQueue {

    /**
     * Newest messages read per conversation. A bundle lives at most one hour, so a queued message
     * falls outside this only after 200 newer messages with the same person within that hour.
     */
    const val HISTORY_LIMIT = 200

    /** Keeps the bundles in [ownMessageIds] as own; the rest are counted as carried for others. */
    fun partition(snapshot: RelayQueueSnapshot, ownMessageIds: Set<String>): RelayQueueSnapshot {
        val (own, foreign) = snapshot.own.partition { it.bundleId in ownMessageIds }
        return RelayQueueSnapshot(own = own, carryingForOthers = snapshot.carryingForOthers + foreign.size)
    }
}
