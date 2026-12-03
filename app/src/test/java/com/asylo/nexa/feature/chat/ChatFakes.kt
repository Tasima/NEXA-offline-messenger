// ChatFakes - In-memory fakes for the Chats-tab and Chat ViewModels (no transport, no libsodium).
package com.asylo.nexa.feature.chat

import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.DeliveryState
import com.asylo.nexa.core.domain.model.DeviceStatus
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException

const val LOCAL_ID = "local-device"
const val AMARA = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"
const val THANDI = "7c1d0e2f-3a4b-4c5d-8e6f-001122334455"

val AMARA_KEY = ByteArray(32) { (it * 7 + 1).toByte() }
val THANDI_KEY = ByteArray(32) { (it * 11 + 3).toByte() }

fun peerProfile(
    id: String,
    name: String?,
    visibility: PeerVisibility = PeerVisibility.OPEN,
    key: ByteArray? = null,
    lastSeen: Long = 1_000L,
) = PeerProfile(
    deviceId = id,
    displayName = name,
    lastEndpointId = null,
    lastSeen = lastSeen,
    visibility = visibility,
    handshakeTimestamp = null,
    publicKey = key,
    serviceId = null,
    identityHash = null,
    ownerUserId = "user-1",
    lastInteraction = 0L,
    lastRelayAttempt = 0L,
)

fun message(
    id: String,
    peer: String = AMARA,
    body: String? = "hi",
    at: Long,
    outgoing: Boolean = false,
    delivery: DeliveryState? = if (outgoing) DeliveryState.QUEUED else null,
    relayEndsAt: Long? = null,
) = ConversationMessage(id, peer, body, at, outgoing, delivery, relayEndsAt)

class FakeMessagingRepository : MessagingRepository {
    override val conversationChanges = MutableSharedFlow<String>()
    val conversations = MutableStateFlow<Map<String, List<ConversationMessage>>>(emptyMap())
    val summaries = MutableStateFlow<List<ConversationSummary>>(emptyList())
    var failConversation = false
    var failSummaries = false
    val sent = mutableListOf<Pair<String, String>>()

    /** Results for the next sends, in order; when empty a send succeeds as "bundle-N". */
    val sendResults = ArrayDeque<SendResult>()

    /** When set, sends suspend until it completes (to observe the Sending state). */
    var sendGate: CompletableDeferred<Unit>? = null

    override fun observeConversation(peerDeviceId: String, limit: Int): Flow<List<ConversationMessage>> =
        if (failConversation) flow { throw IOException("query failed") } else conversations.map { it[peerDeviceId].orEmpty() }

    override fun observeConversationSummaries(): Flow<List<ConversationSummary>> =
        if (failSummaries) flow { throw IOException("query failed") } else summaries

    override val relayQueue: Flow<RelayQueueSnapshot> = flowOf(RelayQueueSnapshot())

    override suspend fun sendText(peerDeviceId: String, text: String): SendResult {
        sent += peerDeviceId to text
        sendGate?.await()
        return sendResults.removeFirstOrNull() ?: SendResult.Sent("bundle-${sent.size}")
    }

    /** Simulates the engine storing a sent message under its bundle id. */
    fun store(peer: String, vararg messages: ConversationMessage) {
        conversations.value = conversations.value + (peer to (conversations.value[peer].orEmpty() + messages))
    }
}

class FakeNetworkingRepository : NetworkingRepository {
    override val peerContacts = MutableStateFlow<Map<String, PeerProfile>>(emptyMap())
    override val discoveredPeers = MutableStateFlow<Map<String, PeerEntity>>(emptyMap())
    override val connectivity = MutableStateFlow(ConnectivityState(isAdvertising = true, isDiscovering = true))
    override val events = MutableSharedFlow<NetworkingEvent>()
    override val keyChangedPeers = MutableStateFlow<Set<String>>(emptySet())

    var connectResult = true
    val connectRequests = mutableListOf<String>()
    val visibilityWrites = mutableListOf<Pair<String, PeerVisibility>>()
    val trustWrites = mutableListOf<Pair<String, String>>()

    fun setPeers(vararg profiles: PeerProfile) {
        peerContacts.value = profiles.associateBy { it.deviceId }
    }

    override fun startAdvertising(deviceName: String, onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopAdvertising() = Unit
    override fun refreshLocalDisplayName() = Unit
    override fun startDiscovery(onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopDiscovery() = Unit
    override fun requestConnection(endpointId: String) = Unit
    override fun disconnectFromEndpoint(endpointId: String) = Unit
    override fun cancelConnection(endpointId: String) = Unit

    override suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long): Boolean {
        connectRequests += deviceId
        return connectResult
    }

    override fun isDeviceConnected(deviceId: String) = deviceId in connectivity.value.connectedDeviceIds
    override fun isEndpointConnected(endpointId: String) = false
    override fun getConnectedDeviceIds(): List<String> = connectivity.value.connectedDeviceIds.toList()
    override fun resolveDeviceId(endpointId: String): String? = null
    override fun resolveEndpoint(deviceId: String): String? = null

    override suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile? {
        visibilityWrites += deviceId to visibility
        val updated = peerContacts.value[deviceId]?.copy(visibility = visibility) ?: return null
        peerContacts.value = peerContacts.value + (deviceId to updated)
        return updated
    }

    /** Like NearbyService after a successful pinned save: TRUSTED in the catalog, key-changed cleared. */
    override suspend fun trustPeerKey(deviceId: String, comparedKey: KeyFingerprint): PeerProfile? {
        trustWrites += deviceId to comparedKey.hex
        val updated = peerContacts.value[deviceId]?.copy(visibility = PeerVisibility.TRUSTED) ?: return null
        peerContacts.value = peerContacts.value + (deviceId to updated)
        keyChangedPeers.value = keyChangedPeers.value - deviceId
        return updated
    }

    override fun disconnectAll() = Unit
    override suspend fun onActiveOwnerChanged(ownerId: String?) = Unit
    override fun shutdown() = Unit
}

class FakeSecuritySettings(mode: MessagingSecurityMode = MessagingSecurityMode.OPEN) : SettingsRepository {
    override val messagingSecurityModeFlow = MutableStateFlow(mode)
    override fun isRememberMeEnabled() = false
    override fun setRememberMeEnabled(enabled: Boolean) = Unit
    override fun rememberUser(userId: String) = Unit
    override fun getRememberedUserId(): String? = null
    override fun clearRememberedUser() = Unit
    override fun setActiveUserId(userId: String?) = Unit
    override fun getActiveUserId(): String? = null
    override fun shouldAutoLogin() = false
    override fun clearSession() = Unit
    override fun getMessagingSecurityMode() = messagingSecurityModeFlow.value
    override fun setMessagingSecurityMode(mode: MessagingSecurityMode) {
        messagingSecurityModeFlow.value = mode
    }
    override fun isTrustedMessagingRequired() = messagingSecurityModeFlow.value == MessagingSecurityMode.REQUIRE_TRUSTED
}

/** Key store fake: only peer public keys matter to the chat. */
class FakePeerKeys : IdentityRepository {
    val keys = mutableMapOf<String, ByteArray>()
    var reads = 0

    override fun getPeerPublicKey(peerDeviceId: String): ByteArray? {
        reads++
        return keys[peerDeviceId]
    }

    override fun initializeDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun getDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun getDevicePublicKey(): ByteArray? = null
    override fun getDevicePrivateKey(): ByteArray? = null
    override fun rotateDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun storePeerKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun storePeerPublicKey(peerDeviceId: String, publicKey: ByteArray) {
        keys[peerDeviceId] = publicKey
    }
    override fun cacheSharedKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun getCachedSharedKey(peerDeviceId: String): ByteArray? = null
    override fun getOrDeriveSharedKey(peerDeviceId: String, myPrivateKey: ByteArray): ByteArray? = null
    override fun getPeerKey(peerDeviceId: String): ByteArray = ByteArray(0)
    override fun removePeerKey(peerDeviceId: String) {
        keys.remove(peerDeviceId)
    }
    override fun performKeyExchange(peerPublicKey: ByteArray, myPrivateKey: ByteArray): ByteArray = ByteArray(0)
    override fun storeGroupKey(groupId: String, groupKey: ByteArray) = Unit
    override fun getGroupKey(groupId: String): ByteArray = ByteArray(0)
    override fun removeGroupKey(groupId: String) = Unit
    override fun markHandshakeComplete(peerDeviceId: String, timestamp: Long) = Unit
    override fun getHandshakeTimestamp(peerDeviceId: String): Long? = null
    override fun isHandshakeComplete(peerDeviceId: String, freshnessMs: Long) = false
    override fun clearHandshakeState(peerDeviceId: String) = Unit
    override fun getHandshakeStates(): Map<String, Long> = emptyMap()
    override fun clearKeyCache() = Unit
    override fun getAllPeerIds(): Set<String> = keys.keys
    override fun getAllGroupIds(): Set<String> = emptySet()
}

class FakeDeviceStatus(
    initial: DeviceStatus = DeviceStatus(batteryPercent = 80, bluetoothEnabled = true, wifiEnabled = true),
) : DeviceStatusRepository {
    override val status = MutableStateFlow(initial)
}
