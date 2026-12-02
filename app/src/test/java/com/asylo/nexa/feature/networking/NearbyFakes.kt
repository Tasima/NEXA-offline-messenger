// NearbyFakes - In-memory fakes for the Nearby / Connectivity & power / relay queue tests.
package com.asylo.nexa.feature.networking

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map

const val SELF_ID = "self-device"

/** A 32-byte key whose fingerprint is stable across tests. */
fun key(seed: Int): ByteArray = ByteArray(32) { (it * 7 + seed).toByte() }

fun endpoint(
    endpointId: String,
    name: String,
    deviceId: String? = null,
    displayName: String? = null,
    publicKey: ByteArray? = null,
    lastSeen: Long = 0L,
) = PeerEntity(
    endpointId = endpointId,
    endpointName = name,
    serviceId = "svc",
    deviceId = deviceId,
    deviceDisplayName = displayName,
    publicKey = publicKey,
    lastSeenMillis = lastSeen,
)

fun profile(
    deviceId: String,
    name: String?,
    visibility: PeerVisibility = PeerVisibility.OPEN,
    publicKey: ByteArray? = null,
    handshakeAt: Long? = null,
) = PeerProfile(
    deviceId = deviceId,
    displayName = name,
    lastEndpointId = null,
    lastSeen = 0L,
    visibility = visibility,
    handshakeTimestamp = handshakeAt,
    publicKey = publicKey,
    serviceId = null,
    identityHash = null,
    ownerUserId = "owner",
    lastInteraction = 0L,
    lastRelayAttempt = 0L,
)

class FakeNetworkingRepository : NetworkingRepository {
    override val peerContacts = MutableStateFlow<Map<String, PeerProfile>>(emptyMap())
    override val discoveredPeers = MutableStateFlow<Map<String, PeerEntity>>(emptyMap())
    override val connectivity = MutableStateFlow(ConnectivityState())
    override val events = MutableSharedFlow<NetworkingEvent>(extraBufferCapacity = 16)
    override val keyChangedPeers = MutableStateFlow<Set<String>>(emptySet())

    val requested = mutableListOf<String>()
    val disconnected = mutableListOf<String>()

    /** Runs inside [requestConnection], e.g. to emit a synchronous failure. */
    var onRequest: (String) -> Unit = {}

    override fun requestConnection(endpointId: String) {
        requested += endpointId
        onRequest(endpointId)
    }

    override fun disconnectFromEndpoint(endpointId: String) {
        disconnected += endpointId
    }

    override fun resolveDeviceId(endpointId: String): String? = discoveredPeers.value[endpointId]?.deviceId
    override fun resolveEndpoint(deviceId: String): String? =
        discoveredPeers.value.values.firstOrNull { it.deviceId == deviceId }?.endpointId

    override fun startAdvertising(deviceName: String, onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopAdvertising() = Unit
    override fun refreshLocalDisplayName() = Unit
    override fun startDiscovery(onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopDiscovery() = Unit
    override suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long) = false
    override fun isDeviceConnected(deviceId: String) = deviceId in connectivity.value.connectedDeviceIds
    override fun isEndpointConnected(endpointId: String) = endpointId in connectivity.value.connectedEndpointIds
    override fun getConnectedDeviceIds() = connectivity.value.connectedDeviceIds.toList()
    override suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile? = null
    override fun disconnectAll() = Unit
    override suspend fun onActiveOwnerChanged(ownerId: String?) = Unit
    override fun shutdown() = Unit
}

/** MeshController that records every call. */
class RecordingMesh : MeshController {
    override val status = MutableStateFlow(MeshStatus())
    var ensureStartedCalls = 0
    var restartDiscoveryCalls = 0
    var restartAllCalls = 0
    val advertisingPaused = mutableListOf<Boolean>()
    val discoveryPaused = mutableListOf<Boolean>()
    val disconnects = mutableListOf<String>()
    var failRestart = false

    /** When set, [restartDiscovery] suspends until it completes (to observe the in-progress state). */
    var restartDiscoveryGate: CompletableDeferred<Unit>? = null

    override fun ensureStarted() {
        ensureStartedCalls++
    }

    override suspend fun restartDiscovery() {
        restartDiscoveryCalls++
        restartDiscoveryGate?.await()
    }

    override suspend fun restartAll() {
        restartAllCalls++
        if (failRestart) error("radio stack unavailable")
    }

    override fun setAdvertisingPaused(paused: Boolean) {
        advertisingPaused += paused
        status.value = status.value.copy(advertisingPaused = paused)
    }

    override fun setDiscoveryPaused(paused: Boolean) {
        discoveryPaused += paused
        status.value = status.value.copy(discoveryPaused = paused)
    }

    override suspend fun disconnect(deviceId: String) {
        disconnects += deviceId
    }

    override suspend fun stopForSignOut() = Unit
}

class FakeDeviceStatus(
    initial: DeviceStatus = DeviceStatus(batteryPercent = 64, bluetoothEnabled = true, wifiEnabled = true, locationEnabled = true),
) : DeviceStatusRepository {
    override val status = MutableStateFlow(initial)
}

class FakeMessaging : MessagingRepository {
    val queue = MutableStateFlow(RelayQueueSnapshot())

    /** Messages stored for the signed-in account, by peer: what [observeConversation] returns. */
    val conversations = MutableStateFlow<Map<String, List<ConversationMessage>>>(emptyMap())

    /** Peers whose history can't be read: [observeConversation] fails for them. */
    val unreadable = mutableSetOf<String>()

    override val conversationChanges = MutableSharedFlow<String>()
    override fun observeConversation(peerDeviceId: String, limit: Int): Flow<List<ConversationMessage>> =
        conversations.map { stored ->
            if (peerDeviceId in unreadable) error("history unavailable")
            stored[peerDeviceId].orEmpty()
        }
    override fun observeConversationSummaries(): Flow<List<ConversationSummary>> = emptyFlow()
    override val relayQueue: Flow<RelayQueueSnapshot> = queue
    override suspend fun sendText(peerDeviceId: String, text: String): SendResult = error("not used")

    /** Queues [snapshot] and stores each of its own bundles as an outgoing message of the signed-in account. */
    fun queueOwn(snapshot: RelayQueueSnapshot) {
        conversations.value = snapshot.own.groupBy { it.destinationId }
            .mapValues { (peer, bundles) -> bundles.map { outgoingMessage(it.bundleId, peer) } }
        queue.value = snapshot
    }
}

/** An outgoing message stored for the signed-in account; its ID is the bundle ID. */
fun outgoingMessage(id: String, peer: String) = ConversationMessage(
    id = id,
    peerDeviceId = peer,
    body = "hi",
    timestampMillis = 0L,
    isOutgoing = true,
    delivery = DeliveryState.QUEUED,
    relayWindowEndsAt = null,
)
