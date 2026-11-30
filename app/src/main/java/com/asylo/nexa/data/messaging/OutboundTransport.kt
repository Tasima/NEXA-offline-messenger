// OutboundTransport - Testability seam between MessagingEngine and the DTN/crypto stack.
package com.asylo.nexa.data.messaging

import com.asylo.nexa.data.network.dtn.DTNMessageManager
import com.asylo.nexa.data.network.dtn.DTNMessageState
import com.asylo.nexa.data.network.dtn.RelayQueueSnapshotRaw
import kotlinx.coroutines.flow.StateFlow

interface OutboundTransport {
    /** Sends plaintext under OPEN visibility; returns the DTN bundle id, or null on failure. */
    suspend fun sendOpen(peerDeviceId: String, bytes: ByteArray): String?

    /** Encrypts with the peer's shared key and sends under TRUSTED visibility. */
    suspend fun sendSigned(peerDeviceId: String, bytes: ByteArray): String?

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

    override suspend fun sendSigned(peerDeviceId: String, bytes: ByteArray): String? =
        handler.sendSignedMessage(peerDeviceId, bytes)

    override val deliveryStatus: StateFlow<Map<String, DTNMessageState>> get() = dtn.deliveryStatus

    override fun relayQueueSnapshot(): RelayQueueSnapshotRaw = dtn.relayQueueSnapshot()
}
