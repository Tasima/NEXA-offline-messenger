// OutboundTransport - Testability seam between MessagingEngine and the DTN/crypto stack.
package com.asylo.nexa.data.messaging

import com.asylo.nexa.core.domain.util.PeerKeyRules
import com.asylo.nexa.data.network.dtn.DTNMessageManager
import com.asylo.nexa.data.network.dtn.DTNMessageState
import com.asylo.nexa.data.network.dtn.RelayQueueSnapshotRaw
import kotlinx.coroutines.flow.StateFlow

interface OutboundTransport {
    /** Sends plaintext under OPEN visibility; returns the DTN bundle id, or null on failure. */
    suspend fun sendOpen(peerDeviceId: String, bytes: ByteArray): String?

    /**
     * Encrypts to [peerPublicKey], the key the caller checked against the account's trust, and
     * sends under TRUSTED visibility. Returns null without sending when the key store no longer
     * holds [peerPublicKey] (the peer's key changed after the check), or on failure.
     */
    suspend fun sendSigned(peerDeviceId: String, bytes: ByteArray, peerPublicKey: ByteArray): String?

    /** In-memory delivery state per bundle id. */
    val deliveryStatus: StateFlow<Map<String, DTNMessageState>>

    fun relayQueueSnapshot(): RelayQueueSnapshotRaw
}

/** Production transport: the single engine-owned [EnhancedMsgHandler] plus the DTN manager. */
class DtnOutboundTransport(
    private val handler: EnhancedMsgHandler,
    private val dtn: DTNMessageManager,
) : OutboundTransport {
    override suspend fun sendOpen(peerDeviceId: String, bytes: ByteArray): String? =
        handler.sendOpenMessage(peerDeviceId, bytes)

    override suspend fun sendSigned(peerDeviceId: String, bytes: ByteArray, peerPublicKey: ByteArray): String? =
        handler.sendSignedMessage(peerDeviceId, bytes, peerPublicKey)

    override val deliveryStatus: StateFlow<Map<String, DTNMessageState>> get() = dtn.deliveryStatus

    override fun relayQueueSnapshot(): RelayQueueSnapshotRaw = dtn.relayQueueSnapshot()
}

/**
 * The shared key a Trusted-only send encrypts with: derived ([derive]) from [checkedKey], the peer
 * key MessagingEngine checked against the account's trust, and only while [storeKey] (the key
 * store's key for the peer, read now) is still that key. Null when a handshake changed or removed
 * it after the check. Never derived from [storeKey] or a cached shared key, so a message can only
 * be encrypted to the key that was checked. Pure, so the rule is JVM-tested without libsodium.
 */
internal fun signedSendKey(
    checkedKey: ByteArray,
    storeKey: ByteArray?,
    derive: (peerPublicKey: ByteArray) -> ByteArray,
): ByteArray? = if (PeerKeyRules.isTrustedKeyCurrent(checkedKey, storeKey)) derive(checkedKey) else null
