// IdentityFakes - Configurable in-memory fakes for the identity screens' ViewModels.
package com.asylo.nexa.feature.identity

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.ConnectivityState
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.NetworkingEvent
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.core.domain.model.PeerEntity
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

fun localAccount(
    type: AccountType = AccountType.STANDARD,
    userId: String = "user-1",
    username: String = "amara",
    displayName: String = "Amara Okafor",
    hasPhoto: Boolean = false,
) = LocalAccount(userId = userId, username = username, displayName = displayName, type = type, hasPhoto = hasPhoto)

/** A 1x1 bitmap stand-in for JVM tests (never drawn). */
class FakeImageBitmap(val tag: String = "") : ImageBitmap {
    override val width: Int = 1
    override val height: Int = 1
    override val colorSpace: ColorSpace get() = ColorSpaces.Srgb
    override val hasAlpha: Boolean = false
    override val config: ImageBitmapConfig get() = ImageBitmapConfig.Argb8888
    override fun readPixels(
        buffer: IntArray,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
        bufferOffset: Int,
        stride: Int,
    ) = Unit
    override fun prepareToDraw() = Unit
}

class FakeImages : IdentityImages {
    var qr: ImageBitmap? = FakeImageBitmap("qr")
    var processed: ProcessedPhoto? = ProcessedPhoto(byteArrayOf(1, 2, 3), FakeImageBitmap("picked"))
    val qrContents = mutableListOf<String>()
    val avatarCalls = mutableListOf<ByteArray>()
    val pickedUris = mutableListOf<String>()

    override suspend fun qrCode(content: String): ImageBitmap? {
        qrContents += content
        return qr
    }

    override suspend fun avatar(bytes: ByteArray, targetPx: Int): ImageBitmap? {
        avatarCalls += bytes
        return FakeImageBitmap("avatar${avatarCalls.size}")
    }

    override suspend fun processPickedPhoto(uri: String): ProcessedPhoto? {
        pickedUris += uri
        return processed
    }
}

class FakeSession(account: LocalAccount? = localAccount()) : SessionRepository {
    override val session = MutableStateFlow<SessionState>(account?.let { SessionState.SignedIn(it) } ?: SessionState.SignedOut)
    override val activeUserId = MutableStateFlow(account?.userId)
    var usernameCheck: UsernameCheck = UsernameCheck.Available
    val checked = mutableListOf<Pair<String, String?>>()
    var refreshCalls = 0
    var log: MutableList<String>? = null

    override suspend fun restore(): SessionState = session.value
    override suspend fun checkUsername(name: String, excludeUserId: String?): UsernameCheck {
        checked += name to excludeUserId
        return usernameCheck
    }
    override suspend fun signIn(username: String, password: String, rememberMe: Boolean): AuthenticationResult =
        throw UnsupportedOperationException()
    override suspend fun registerStandard(username: String, password: String, rememberMe: Boolean): RegistrationResult =
        throw UnsupportedOperationException()
    override suspend fun ghostStatus(): GhostStatus = GhostStatus.None
    override suspend fun continueAsGhost(newIdentity: Boolean): GhostResult = GhostResult.Failed
    override suspend fun refreshAccount() {
        refreshCalls++
        log?.add("refreshAccount")
    }
    override suspend fun signOut(mode: SignOutMode) = Unit
}

class FakeAccounts(var current: UserEntity? = null) : AccountRepository {
    var updateResult: ProfileUpdateResult? = null
    var passwordResult: PasswordChangeResult = PasswordChangeResult.Success
    val updates = mutableListOf<List<Any?>>()
    val passwordChanges = mutableListOf<Pair<String, String>>()
    val log = mutableListOf<String>()

    override fun setActiveOwnerUserId(userId: String?) = Unit
    override suspend fun getActiveOwnerUserId(): String? = current?.id
    override suspend fun registerUser(username: String, rawPassword: String, deviceInfo: String?) =
        throw UnsupportedOperationException()
    override suspend fun authenticateUser(username: String, rawPassword: String) = throw UnsupportedOperationException()
    override suspend fun getCurrentUser(): UserEntity? = current
    override suspend fun isUsernameAvailable(username: String, excludeUserId: String?) = true
    override suspend fun restoreRememberedUser(userId: String): UserEntity? = null
    override suspend fun logoutCurrentUser() = Unit

    override suspend fun updateCurrentUserProfile(
        username: String,
        firstName: String?,
        lastName: String?,
        profilePicture: ByteArray?,
    ): ProfileUpdateResult {
        log += "update"
        updates += listOf(username, firstName, lastName, profilePicture)
        return updateResult ?: ProfileUpdateResult.Success(current!!.copy(username = username))
    }

    override suspend fun changeCurrentUserPassword(currentPassword: String, newPassword: String): PasswordChangeResult {
        passwordChanges += currentPassword to newPassword
        return passwordResult
    }
}

class FakeIdentity(var publicKey: ByteArray? = ByteArray(32) { it.toByte() }) : IdentityRepository {
    var keyAfterInit: ByteArray? = ByteArray(32) { (it + 1).toByte() }
    var initializeCalls = 0

    override fun initializeDeviceKeys(): Pair<ByteArray, ByteArray>? {
        initializeCalls++
        publicKey = keyAfterInit
        return keyAfterInit?.let { it to ByteArray(32) }
    }
    override fun getDeviceKeys(): Pair<ByteArray, ByteArray>? = publicKey?.let { it to ByteArray(32) }
    override fun getDevicePublicKey(): ByteArray? = publicKey
    override fun getDevicePrivateKey(): ByteArray? = null
    override fun rotateDeviceKeys(): Pair<ByteArray, ByteArray>? = null
    override fun storePeerKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun storePeerPublicKey(peerDeviceId: String, publicKey: ByteArray) = Unit
    override fun getPeerPublicKey(peerDeviceId: String): ByteArray? = null
    override fun cacheSharedKey(peerDeviceId: String, sharedKey: ByteArray) = Unit
    override fun getCachedSharedKey(peerDeviceId: String): ByteArray? = null
    override fun getOrDeriveSharedKey(peerDeviceId: String, myPrivateKey: ByteArray): ByteArray? = null
    override fun getPeerKey(peerDeviceId: String): ByteArray = ByteArray(0)
    override fun removePeerKey(peerDeviceId: String) = Unit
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
    override fun getAllPeerIds(): Set<String> = emptySet()
    override fun getAllGroupIds(): Set<String> = emptySet()
}

fun peerProfile(deviceId: String, visibility: PeerVisibility = PeerVisibility.OPEN, owner: String = "user-1") =
    PeerProfile(
        deviceId = deviceId,
        displayName = "Thandi",
        lastEndpointId = null,
        lastSeen = 0L,
        visibility = visibility,
        handshakeTimestamp = null,
        publicKey = null,
        serviceId = null,
        identityHash = null,
        ownerUserId = owner,
        lastInteraction = 0L,
        lastRelayAttempt = 0L,
    )

class FakeNetworking : NetworkingRepository {
    override val peerContacts = MutableStateFlow<Map<String, PeerProfile>>(emptyMap())
    override val discoveredPeers = MutableStateFlow<Map<String, PeerEntity>>(emptyMap())
    override val connectivity = MutableStateFlow(ConnectivityState())
    override val events = MutableSharedFlow<NetworkingEvent>()
    override val keyChangedPeers = MutableStateFlow<Set<String>>(emptySet())

    val connected = mutableSetOf<String>()

    /** What ensureActiveConnection does; defaults to "not found". */
    var connect: suspend (deviceId: String, timeoutMs: Long) -> Boolean = { _, _ -> false }
    val connectCalls = mutableListOf<Pair<String, Long>>()
    var visibilityResult: (String, PeerVisibility) -> PeerProfile? = { id, v -> peerProfile(id, v) }
    val visibilityCalls = mutableListOf<Pair<String, PeerVisibility>>()
    var refreshNameCalls = 0
    var log: MutableList<String>? = null

    override fun startAdvertising(deviceName: String, onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopAdvertising() = Unit
    override fun refreshLocalDisplayName() {
        refreshNameCalls++
        log?.add("refreshName")
    }
    override fun startDiscovery(onSuccess: (() -> Unit)?, onFailure: ((Exception) -> Unit)?) = Unit
    override fun stopDiscovery() = Unit
    override fun requestConnection(endpointId: String) = Unit
    override fun disconnectFromEndpoint(endpointId: String) = Unit
    override fun cancelConnection(endpointId: String) = Unit
    override suspend fun ensureActiveConnection(deviceId: String, timeoutMs: Long): Boolean {
        connectCalls += deviceId to timeoutMs
        return connect(deviceId, timeoutMs)
    }
    override fun isDeviceConnected(deviceId: String) = deviceId in connected
    override fun isEndpointConnected(endpointId: String) = false
    override fun getConnectedDeviceIds(): List<String> = connected.toList()
    override fun resolveDeviceId(endpointId: String): String? = null
    override fun resolveEndpoint(deviceId: String): String? = null
    override suspend fun setPeerVisibility(deviceId: String, visibility: PeerVisibility): PeerProfile? {
        visibilityCalls += deviceId to visibility
        return visibilityResult(deviceId, visibility)
    }
    override fun disconnectAll() = Unit
    override suspend fun onActiveOwnerChanged(ownerId: String?) = Unit
    override fun shutdown() = Unit
}

class FakePeers : PeerRepository {
    val profiles = mutableMapOf<String, PeerProfile>()
    val upserts = mutableListOf<PeerProfile>()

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
    ) {
        val profile = peerProfile(deviceId, visibility, ownerUserId).copy(displayName = displayName, publicKey = publicKey)
        upserts += profile
        profiles[deviceId] = profile
    }
    override suspend fun markPeerTrusted(
        deviceId: String,
        displayName: String?,
        lastEndpointId: String?,
        publicKey: ByteArray?,
        serviceId: String?,
        ownerUserId: String,
    ): PeerProfile = throw UnsupportedOperationException()
    override suspend fun getPeerProfile(deviceId: String, ownerUserId: String): PeerProfile? = profiles[deviceId]
    override suspend fun getPeerProfiles(ownerUserId: String) = profiles.values.toList()
    override suspend fun getTrustedPeers(ownerUserId: String) =
        profiles.values.filter { it.visibility == PeerVisibility.TRUSTED }
    override suspend fun cleanupOldPeers(ownerUserId: String, maxCount: Int) = Unit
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
