// SessionFakes - In-memory fakes for SessionController's collaborators.
package com.asylo.nexa.data.session

import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PasswordChangeResult
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.ProfileUpdateResult
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.MessageRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.data.local.GhostCredentialStore
import com.asylo.nexa.data.local.GhostCredentials
import kotlinx.coroutines.flow.MutableStateFlow

/** Shared, ordered call log so tests can assert the sign-out sequence across collaborators. */
class CallLog {
    val calls = mutableListOf<String>()
    operator fun plusAssign(call: String) {
        calls += call
    }
}

fun user(id: String, name: String = id) = UserEntity(id = id, username = name, passwordHash = "h")

class FakeAccounts(private val log: CallLog) : AccountRepository {
    val users = mutableMapOf<String, Pair<UserEntity, String>>() // username -> (user, password)
    var current: UserEntity? = null
    val restoreCalls = mutableListOf<String>()
    val authCalls = mutableListOf<Pair<String, String>>()
    /** Results returned by registerUser in order; when empty, registration succeeds. */
    val registrationQueue = ArrayDeque<RegistrationResult>()
    var activeOwner: String? = null

    override fun setActiveOwnerUserId(userId: String?) {
        activeOwner = userId
    }

    override suspend fun getActiveOwnerUserId(): String? = activeOwner

    override suspend fun registerUser(username: String, rawPassword: String, deviceInfo: String?): RegistrationResult {
        registrationQueue.removeFirstOrNull()?.let { return it }
        if (users.containsKey(username)) return RegistrationResult.UsernameTaken
        val created = user("id-$username", username)
        users[username] = created to rawPassword
        current = created
        return RegistrationResult.Success(created)
    }

    override suspend fun authenticateUser(username: String, rawPassword: String): AuthenticationResult {
        authCalls += username to rawPassword
        val (found, password) = users[username] ?: return AuthenticationResult.UserNotFound
        if (password != rawPassword) return AuthenticationResult.InvalidCredentials
        current = found
        return AuthenticationResult.Success(found)
    }

    override suspend fun getCurrentUser(): UserEntity? = current

    override suspend fun isUsernameAvailable(username: String, excludeUserId: String?): Boolean =
        users[username]?.first?.id.let { it == null || it == excludeUserId }

    override suspend fun restoreRememberedUser(userId: String): UserEntity? {
        restoreCalls += userId
        return users.values.map { it.first }.firstOrNull { it.id == userId }?.also { current = it }
    }

    override suspend fun logoutCurrentUser() {
        log += "logout"
        current = null
    }

    override suspend fun updateCurrentUserProfile(
        username: String,
        firstName: String?,
        lastName: String?,
        profilePicture: ByteArray?,
    ): ProfileUpdateResult = ProfileUpdateResult.Failure

    override suspend fun changeCurrentUserPassword(currentPassword: String, newPassword: String): PasswordChangeResult =
        PasswordChangeResult.Failure
}

class FakeSettings(private val log: CallLog) : SettingsRepository {
    var rememberMe = false
    var rememberedId: String? = null
    var activeId: String? = null
    val writes = mutableListOf<String>()
    /** Like SessionManager: clearSession resets the mode to Open. */
    override val messagingSecurityModeFlow = MutableStateFlow(MessagingSecurityMode.OPEN)

    override fun isRememberMeEnabled() = rememberMe
    override fun setRememberMeEnabled(enabled: Boolean) {
        writes += "rememberMe=$enabled"
        rememberMe = enabled
    }
    override fun rememberUser(userId: String) {
        writes += "remember=$userId"
        rememberedId = userId
    }
    override fun getRememberedUserId() = rememberedId
    override fun clearRememberedUser() {
        writes += "clearRemembered"
        rememberedId = null
    }
    override fun setActiveUserId(userId: String?) {
        activeId = userId
    }
    override fun getActiveUserId() = activeId
    override fun shouldAutoLogin() = rememberMe && rememberedId != null
    override fun clearSession() {
        log += "clearSession"
        rememberMe = false
        rememberedId = null
        activeId = null
        messagingSecurityModeFlow.value = MessagingSecurityMode.OPEN
    }
    override fun getMessagingSecurityMode() = messagingSecurityModeFlow.value
    override fun setMessagingSecurityMode(mode: MessagingSecurityMode) {
        messagingSecurityModeFlow.value = mode
    }
    override fun isTrustedMessagingRequired() = messagingSecurityModeFlow.value == MessagingSecurityMode.REQUIRE_TRUSTED
}

class FakeMessages(private val log: CallLog) : MessageRepository {
    override suspend fun saveMessage(message: StoredMessageEntity, ownerUserId: String) = true
    override suspend fun getConversationMessages(
        localDeviceId: String,
        peerDeviceId: String,
        ownerUserId: String,
        limit: Int?,
    ): List<StoredMessageEntity> = emptyList()
    override suspend fun getLatestMessagesByPeer(localDeviceId: String, ownerUserId: String) =
        emptyList<StoredMessageEntity>()
    override suspend fun getOutgoingMessageTimes(localDeviceId: String, ownerUserId: String, sinceMillis: Long) =
        emptyMap<String, Long>()
    override suspend fun cleanupConversationCache(ownerUserId: String, localDeviceId: String) {
        log += "cleanupMessages:$ownerUserId"
    }
}

class FakePeers(private val log: CallLog) : PeerRepository {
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
    ): PeerProfile = throw UnsupportedOperationException()
    override suspend fun getPeerProfile(deviceId: String, ownerUserId: String): PeerProfile? = null
    override suspend fun getPeerProfiles(ownerUserId: String) = emptyList<PeerProfile>()
    override suspend fun getTrustedPeers(ownerUserId: String) = emptyList<PeerProfile>()
    override suspend fun cleanupOldPeers(ownerUserId: String, maxCount: Int) {
        log += "cleanupPeers:$ownerUserId"
    }
}

class FakeGhostVault(var available: Boolean = true) : GhostCredentialStore {
    var stored: GhostCredentials? = null
    var clearCount = 0
    val credentialWrites = mutableListOf<String>()

    override fun isAvailable() = available
    override fun read() = stored
    override fun writeCredentials(handle: String, secret: String, createdAt: Long) {
        check(available) { "unavailable" }
        credentialWrites += handle
        stored = GhostCredentials(handle, secret, null, createdAt)
    }
    override fun writeUserId(userId: String) {
        stored = stored!!.copy(userId = userId)
    }
    override fun clear() {
        clearCount++
        stored = null
    }
}

class FakeUiPrefs : UiPreferencesRepository {
    override val reduceMotion = MutableStateFlow(ReduceMotion.System)
    override fun setReduceMotion(value: ReduceMotion) {
        reduceMotion.value = value
    }
    override val screenSecurity = MutableStateFlow(false)
    override fun setScreenSecurity(enabled: Boolean) {
        screenSecurity.value = enabled
    }
    override val permissionsPrimerDone = MutableStateFlow(false)
    override fun setPermissionsPrimerDone(done: Boolean) {
        permissionsPrimerDone.value = done
    }
    private val asked = mutableSetOf<String>()
    override fun wasAsked(group: String) = group in asked
    override fun markAsked(group: String) {
        asked += group
    }
    override var legacyTrustResetDone: Boolean = false
        private set
    override fun setLegacyTrustResetDone(done: Boolean) {
        legacyTrustResetDone = done
    }
    override val securityResetNoticeFor = MutableStateFlow<String?>(null)
    override fun setSecurityResetNoticeFor(accountTag: String?) {
        securityResetNoticeFor.value = accountTag
    }
    override val legacyTrustNoticePending = MutableStateFlow(false)
    override fun setLegacyTrustNoticePending(pending: Boolean) {
        legacyTrustNoticePending.value = pending
    }
}
