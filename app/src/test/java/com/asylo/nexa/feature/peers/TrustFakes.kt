// TrustFakes - In-memory fakes for the PeerDetail, VerifyPeer, Safety and Settings ViewModels.
package com.asylo.nexa.feature.peers

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.MeshStatus
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update

const val OWNER = "user-1"
const val PEER = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6"

fun key(seed: Int): ByteArray = ByteArray(32) { (it * 7 + seed).toByte() }

fun profile(
    deviceId: String = PEER,
    name: String? = "Thandi",
    visibility: PeerVisibility = PeerVisibility.OPEN,
    publicKey: ByteArray? = key(1),
    lastSeen: Long = 1_000L,
    handshake: Long? = 2_000L,
) = PeerProfile(
    deviceId = deviceId,
    displayName = name,
    lastEndpointId = null,
    lastSeen = lastSeen,
    visibility = visibility,
    handshakeTimestamp = handshake,
    publicKey = publicKey,
    serviceId = null,
    identityHash = null,
    ownerUserId = OWNER,
    lastInteraction = 0L,
    lastRelayAttempt = 0L,
)

fun signedIn(type: AccountType = AccountType.STANDARD, userId: String = OWNER) = SessionState.SignedIn(
    LocalAccount(userId = userId, username = "amara", displayName = "Amara Okafor", type = type, hasPhoto = false),
)

/** Networking whose catalog and links tests drive; visibility and trust writes update the catalog. */
class FakeNetworking : NetworkingRepository {
    override val peerContacts = MutableStateFlow<Map<String, PeerProfile>>(emptyMap())
    override val discoveredPeers = MutableStateFlow<Map<String, PeerEntity>>(emptyMap())
    override val connectivity = MutableStateFlow(ConnectivityState())
    override val events = MutableSharedFlow<NetworkingEvent>()
    override val keyChangedPeers = MutableStateFlow<Set<String>>(emptySet())
    val visibilityCalls = mutableListOf<Pair<String, PeerVisibility>>()
    var failVisibility = false

    /** Device id and compared fingerprint (hex) of every trust request. */
    val trustCalls = mutableListOf<Pair<String, String>>()
    var failTrust = false

    fun put(vararg profiles: PeerProfile) {
        peerContacts.value = profiles.associateBy { it.deviceId }
    }

    override suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile? {
        visibilityCalls += deviceId to visibility
        // Like NearbyService: TRUSTED must pin the compared key, so only trustPeerKey sets it.
        if (failVisibility || visibility == PeerVisibility.TRUSTED) return null
        val updated = peerContacts.value[deviceId]?.copy(visibility = visibility) ?: return null
        peerContacts.update { it + (deviceId to updated) }
        return updated
    }

    override suspend fun trustPeerKey(deviceId: String, comparedKey: KeyFingerprint): PeerProfile? {
        trustCalls += deviceId to comparedKey.hex
        if (failTrust) return null
        val updated = peerContacts.value[deviceId]?.copy(visibility = PeerVisibility.TRUSTED) ?: return null
        peerContacts.update { it + (deviceId to updated) }
        keyChangedPeers.update { it - deviceId }
        return updated
    }

    override fun startAdvertising(deviceName: String, onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopAdvertising() = Unit
    override fun refreshLocalDisplayName() = Unit
    override fun startDiscovery(onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopDiscovery() = Unit
    override fun requestConnection(endpointId: String) = Unit
    override fun disconnectFromEndpoint(endpointId: String) = Unit
    override fun cancelConnection(endpointId: String) = Unit
    override suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long) = false
    override fun isDeviceConnected(deviceId: String) = deviceId in connectivity.value.connectedDeviceIds
    override fun isEndpointConnected(endpointId: String) = false
    override fun getConnectedDeviceIds() = connectivity.value.connectedDeviceIds.toList()
    override fun resolveDeviceId(endpointId: String): String? = null
    override fun resolveEndpoint(deviceId: String): String? = null
    override fun disconnectAll() = Unit
    override suspend fun onActiveOwnerChanged(ownerId: String?) = Unit
    override fun shutdown() = Unit
}

/** Database peers; `markPeerTrusted` must never be used by the trust screens. */
class FakePeerRepository : PeerRepository {
    val stored = mutableMapOf<String, PeerProfile>()
    var markTrustedCalls = 0

    override suspend fun upsertPeerProfile(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        lastSeen: Long,
        visibility: PeerVisibility,
        publicKey: ByteArray?,
        handshakeTimestamp: Long?,
        serviceId: String?,
        identityHash: String?,
        ownerUserId: String,
        lastRelayAttempt: Long?,
    ) = Unit

    override suspend fun markPeerTrusted(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        publicKey: ByteArray?,
        serviceId: String?,
        ownerUserId: String,
    ): PeerProfile {
        markTrustedCalls++
        throw AssertionError("Trust must go through NetworkingRepository.trustPeerKey")
    }

    override suspend fun getPeerProfile(deviceId: String, ownerUserId: String) =
        stored[deviceId]?.takeIf { it.ownerUserId == ownerUserId }

    override suspend fun getPeerProfiles(ownerUserId: String) = stored.values.toList()
    override suspend fun getTrustedPeers(ownerUserId: String) =
        stored.values.filter { it.visibility == PeerVisibility.TRUSTED }

    override suspend fun cleanupOldPeers(ownerUserId: String, maxCount: Int) = Unit
}

/** Keys keyed by peer; [deviceKey] is this phone's key. */
class FakeKeys : IdentityRepository {
    val peerKeys = mutableMapOf<String, ByteArray>()
    var deviceKey: ByteArray? = key(9)

    override fun getPeerPublicKey(peerDeviceId: String): ByteArray? = peerKeys[peerDeviceId]
    override fun getDevicePublicKey(): ByteArray? = deviceKey
    override fun getHandshakeTimestamp(peerDeviceId: String): Long? = null

    override fun initializeDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun getDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun getDevicePrivateKey(): ByteArray? = null
    override fun rotateDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun storePeerKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun storePeerPublicKey(peerDeviceId: String, publicKey: ByteArray) {
        peerKeys[peerDeviceId] = publicKey
    }
    override fun cacheSharedKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun getCachedSharedKey(peerDeviceId: String): ByteArray? = null
    override fun getOrDeriveSharedKey(peerDeviceId: String, myPrivateKey: ByteArray): ByteArray? = null
    override fun getPeerKey(peerDeviceId: String): ByteArray = ByteArray(0)
    override fun removePeerKey(peerDeviceId: String) {
        peerKeys.remove(peerDeviceId)
    }
    override fun performKeyExchange(peerPublicKey: ByteArray, myPrivateKey: ByteArray): ByteArray = ByteArray(0)
    override fun storeGroupKey(groupId: String, groupKey: ByteArray) = Unit
    override fun getGroupKey(groupId: String): ByteArray = ByteArray(0)
    override fun removeGroupKey(groupId: String) = Unit
    override fun markHandshakeComplete(peerDeviceId: String, timestamp: Long) = Unit
    override fun isHandshakeComplete(peerDeviceId: String, freshnessMs: Long) = false
    override fun clearHandshakeState(peerDeviceId: String) = Unit
    override fun getHandshakeStates(): Map<String, Long> = emptyMap()
    override fun clearKeyCache() = Unit
    override fun getAllPeerIds(): Set<String> = peerKeys.keys
    override fun getAllGroupIds(): Set<String> = emptySet()
}

class FakeSettingsRepository : SettingsRepository {
    override val messagingSecurityModeFlow = MutableStateFlow(MessagingSecurityMode.OPEN)
    var rememberMe = false
    var rememberedId: String? = null

    override fun isRememberMeEnabled() = rememberMe
    override fun setRememberMeEnabled(enabled: Boolean) {
        rememberMe = enabled
    }
    override fun rememberUser(userId: String) {
        rememberedId = userId
    }
    override fun getRememberedUserId() = rememberedId
    override fun clearRememberedUser() {
        rememberedId = null
    }
    override fun setActiveUserId(userId: String?) = Unit
    override fun getActiveUserId(): String? = OWNER
    override fun shouldAutoLogin() = rememberMe && rememberedId != null
    override fun clearSession() = Unit
    override fun getMessagingSecurityMode() = messagingSecurityModeFlow.value
    override fun setMessagingSecurityMode(mode: MessagingSecurityMode) {
        messagingSecurityModeFlow.value = mode
    }
    override fun isTrustedMessagingRequired() = messagingSecurityModeFlow.value == MessagingSecurityMode.REQUIRE_TRUSTED
}

/** Session that records sign-out modes and then reports SignedOut. */
class FakeSession(initial: SessionState = signedIn()) : SessionRepository {
    override val session = MutableStateFlow(initial)
    override val activeUserId = MutableStateFlow<String?>(OWNER)
    val signOutModes = mutableListOf<SignOutMode>()

    override suspend fun signOut(mode: SignOutMode) {
        signOutModes += mode
        activeUserId.value = null
        session.value = SessionState.SignedOut
    }

    override suspend fun restore(): SessionState = session.value
    override suspend fun checkUsername(name: String, excludeUserId: String?) = UsernameCheck.Available
    override suspend fun signIn(username: String, password: String, rememberMe: Boolean): AuthenticationResult =
        throw UnsupportedOperationException()
    override suspend fun registerStandard(username: String, password: String, rememberMe: Boolean): RegistrationResult =
        throw UnsupportedOperationException()
    override suspend fun ghostStatus(): GhostStatus = GhostStatus.None
    override suspend fun continueAsGhost(newIdentity: Boolean): GhostResult = GhostResult.Failed
    override suspend fun refreshAccount() = Unit
}

class FakeMesh : MeshController {
    override val status = MutableStateFlow(MeshStatus())
    val disconnected = mutableListOf<String>()

    override suspend fun disconnect(deviceId: String) {
        disconnected += deviceId
    }

    override fun ensureStarted() = Unit
    override suspend fun restartDiscovery() = Unit
    override suspend fun restartAll() = Unit
    override fun setAdvertisingPaused(paused: Boolean) = Unit
    override fun setDiscoveryPaused(paused: Boolean) = Unit
    override suspend fun stopForSignOut() = Unit
}

class FakeMessaging : MessagingRepository {
    val summaries = MutableStateFlow<List<ConversationSummary>>(emptyList())
    override val conversationChanges = MutableSharedFlow<String>()
    override fun observeConversation(peerDeviceId: String, limit: Int): Flow<List<ConversationMessage>> = emptyFlow()
    override fun observeConversationSummaries(): Flow<List<ConversationSummary>> = summaries
    override val relayQueue: Flow<RelayQueueSnapshot> = emptyFlow()
    override suspend fun sendText(peerDeviceId: String, text: String): SendResult = throw UnsupportedOperationException()
}

fun summary(peer: String) = ConversationSummary(
    peerDeviceId = peer,
    lastBody = "hi",
    lastAt = 1L,
    lastIsOutgoing = true,
    lastDelivery = null,
)
