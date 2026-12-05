// SessionController - SessionRepository: restore, sign-in, registration, Ghost and sign-out.
package com.asylo.nexa.data.session

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.AuthenticationResult
import com.asylo.nexa.core.domain.model.GhostResult
import com.asylo.nexa.core.domain.model.GhostStatus
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.RegistrationResult
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.model.SignOutMode
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.core.domain.model.UsernameCheck
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MessageRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.repository.UiPreferencesRepository
import com.asylo.nexa.core.domain.util.AccountTag
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.domain.util.ProfileUtils
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.data.DataLog
import com.asylo.nexa.data.local.GhostCredentialStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.security.SecureRandom

/**
 * Single owner of "who is signed in". App-level hooks arrive as lambdas because `data` must not
 * import NexaApp. Sign-out never calls `NearbyService.shutdown()` or `DTNMessageManager.stop()`:
 * both cancel their scopes for good and would leave the next account without a mesh (F1).
 */
class SessionController(
    private val accounts: AccountRepository,
    private val settings: SettingsRepository,
    private val identity: IdentityRepository,
    private val messages: MessageRepository,
    private val peers: PeerRepository,
    private val ghostStore: GhostCredentialStore,
    private val uiPrefs: UiPreferencesRepository,
    private val deviceId: () -> String,
    private val deviceFingerprint: () -> KeyFingerprint?,
    private val onActiveUserChanged: suspend (String?) -> Unit,
    private val onSignedIn: suspend () -> Unit,
    private val onSignedOut: suspend () -> Unit,
    private val clearShareCache: () -> Unit,
    private val resetLegacyTrust: suspend () -> Int,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val random: SecureRandom = SecureRandom(),
    /** Encodes the 32-byte Ghost secret (Base64 URL-safe, no wrap, no padding). */
    private val ghostSecretEncoder: (ByteArray) -> String = GhostFlow::encodeSecret,
) : SessionRepository {

    private companion object {
        const val TAG = "SessionController"
    }

    private val _session = MutableStateFlow<SessionState>(SessionState.Loading)
    override val session: StateFlow<SessionState> = _session.asStateFlow()

    private val _activeUserId = MutableStateFlow(settings.getActiveUserId()?.takeIf { it.isNotBlank() })
    override val activeUserId: StateFlow<String?> = _activeUserId.asStateFlow()

    override suspend fun restore(): SessionState = withContext(ioDispatcher) {
        (_session.value as? SessionState.SignedIn)?.let { return@withContext it }
        resetLegacyTrustOnce()
        val rememberedId = settings.getRememberedUserId()?.takeIf { it.isNotBlank() }
        if (settings.isRememberMeEnabled() && rememberedId != null) {
            val user = runCatching {
                // F17: only reuse the current row when it really is the remembered account.
                accounts.getCurrentUser()?.takeIf { it.id == rememberedId }
                    ?: accounts.restoreRememberedUser(rememberedId)
            }.onFailure { DataLog.e(TAG, "Restore failed", it) }.getOrNull()
            if (user != null) {
                return@withContext completeSignIn(user, rememberMe = true)
            }
            settings.clearRememberedUser()
        }
        // A sticky restart of the messaging service may have started the mesh (and the service is
        // running) for the persisted owner: nobody is signed in now, so stop both through the
        // sign-out seam before the owner goes.
        if (_activeUserId.value != null) {
            runCatching { onSignedOut() }.onFailure { DataLog.w(TAG, "Stopping the mesh failed", it) }
        }
        setActiveUser(null)
        SessionState.SignedOut.also { _session.value = it }
    }

    /**
     * Who the mesh may run for right now (NexaAppMeshHost.isSignedIn and the service's sticky
     * restart ask this):
     * - SignedIn: the signed-in account.
     * - Loading, i.e. a process restart before [restore] ran: the persisted owner only if [restore]
     *   will sign that same account back in (remember-me on and it is the remembered account).
     *   Otherwise the radios would advertise for an account the sign-in screen is about to drop.
     * - SignedOut: nobody.
     */
    fun meshOwner(): String? = when (_session.value) {
        is SessionState.SignedIn -> _activeUserId.value
        SessionState.Loading -> _activeUserId.value?.takeIf { owner ->
            runCatching { settings.isRememberMeEnabled() && settings.getRememberedUserId() == owner }
                .getOrDefault(false)
        }
        SessionState.SignedOut -> null
    }

    override suspend fun checkUsername(name: String, excludeUserId: String?): UsernameCheck {
        UsernamePolicy.validate(name)?.let { return it }
        return withContext(ioDispatcher) {
            runCatching { accounts.isUsernameAvailable(name.trim(), excludeUserId) }
                .map { available -> if (available) UsernameCheck.Available else UsernameCheck.Taken }
                .getOrDefault(UsernameCheck.CheckFailed)
        }
    }

    override suspend fun signIn(username: String, password: String, rememberMe: Boolean): AuthenticationResult =
        withContext(ioDispatcher) {
            // Blank, too long and reserved (ghost-) names cannot belong to a Standard account.
            if (UsernamePolicy.validate(username) != null) return@withContext AuthenticationResult.UserNotFound
            val result = accounts.authenticateUser(username.trim(), password)
            if (result is AuthenticationResult.Success) completeSignIn(result.user, rememberMe)
            result
        }

    override suspend fun registerStandard(username: String, password: String, rememberMe: Boolean): RegistrationResult =
        withContext(ioDispatcher) {
            if (UsernamePolicy.validate(username) != null || password.length < UsernamePolicy.MIN_PASSWORD_LENGTH) {
                return@withContext RegistrationResult.InvalidInput
            }
            val result = accounts.registerUser(username.trim(), password)
            if (result is RegistrationResult.Success) completeSignIn(result.user, rememberMe)
            result
        }

    override suspend fun ghostStatus(): GhostStatus = withContext(ioDispatcher) {
        if (!ghostStore.isAvailable() || ghostStore.read() == null) {
            GhostStatus.None
        } else {
            GhostStatus.Resumable(runCatching { deviceFingerprint()?.short }.getOrNull())
        }
    }

    override suspend fun continueAsGhost(newIdentity: Boolean): GhostResult = withContext(ioDispatcher) {
        if (!ghostStore.isAvailable()) return@withContext GhostResult.SecureStorageUnavailable
        GhostFlow(accounts, ghostStore, random, ghostSecretEncoder).run(newIdentity) { user -> completeSignIn(user, rememberMe = true) }
    }

    override suspend fun refreshAccount() {
        val signedIn = _session.value as? SessionState.SignedIn ?: return
        val user = withContext(ioDispatcher) { runCatching { accounts.getCurrentUser() }.getOrNull() } ?: return
        if (user.id == signedIn.account.userId) {
            _session.value = SessionState.SignedIn(toAccount(user, keysReady = signedIn.account.keysReady))
        }
    }

    override suspend fun signOut(mode: SignOutMode) {
        val owner = _activeUserId.value
        DataLog.d(TAG, "Signing out ($mode)")
        // 1. Radios and the foreground service (never shutdown()/stop(): see class KDoc).
        runCatching { onSignedOut() }.onFailure { DataLog.w(TAG, "Stopping the mesh failed", it) }
        withContext(ioDispatcher) {
            // 2. Trim the outgoing owner's caches.
            if (owner != null) {
                runCatching {
                    messages.cleanupConversationCache(owner, deviceId())
                    peers.cleanupOldPeers(owner)
                }.onFailure { DataLog.w(TAG, "Cache cleanup failed", it) }
            }
            // 3-4. Account row and session prefs. Clearing the session resets Trusted-only to Open,
            // so this account is told after its next sign-in (docs/ARCHITECTURE.md, "Session").
            runCatching { accounts.logoutCurrentUser() }.onFailure { DataLog.w(TAG, "Logout failed", it) }
            val wasTrustedOnly = runCatching { settings.getMessagingSecurityMode() }
                .getOrNull() == MessagingSecurityMode.REQUIRE_TRUSTED
            if (wasTrustedOnly && owner != null) uiPrefs.setSecurityResetNoticeFor(AccountTag.of(owner))
            settings.clearSession()
        }
        // 5. Owner gone: networking clears its catalog, the messaging centre detaches.
        setActiveUser(null)
        // 6. In-memory key cache and shared QR images. The Ghost vault is kept so it can resume.
        runCatching { identity.clearKeyCache() }
        runCatching { clearShareCache() }
        // 7.
        _session.value = SessionState.SignedOut
    }

    private suspend fun completeSignIn(user: UserEntity, rememberMe: Boolean): SessionState.SignedIn {
        // Remember-me is written only after the account was verified.
        settings.setRememberMeEnabled(rememberMe)
        if (rememberMe) settings.rememberUser(user.id) else settings.clearRememberedUser()
        // A failure (thrown or no key pair) is shown once after landing: LocalAccount.keysReady.
        val keysReady = withContext(ioDispatcher) {
            runCatching { identity.initializeDeviceKeys() }
                .onFailure { DataLog.w(TAG, "Device keys not ready; mesh start will retry", it) }
                .getOrNull() != null
        }
        setActiveUser(user.id)
        settleSecurityResetNotice(user.id)
        val signedIn = SessionState.SignedIn(toAccount(user, keysReady))
        _session.value = signedIn
        runCatching { onSignedIn() }.onFailure { DataLog.w(TAG, "Post sign-in hook failed", it) }
        return signedIn
    }

    /**
     * Keeps the "Message security is Open" notice only while it is about [userId] and still true.
     * Another account signing in drops it silently (it must not learn that someone else used
     * Trusted-only), and so does a sign-in that finds the mode no longer Open.
     */
    private fun settleSecurityResetNotice(userId: String) {
        val pendingFor = uiPrefs.securityResetNoticeFor.value ?: return
        val stillOpen = runCatching { settings.getMessagingSecurityMode() }.getOrNull() == MessagingSecurityMode.OPEN
        if (pendingFor != AccountTag.of(userId) || !stillOpen) uiPrefs.setSecurityResetNoticeFor(null)
    }

    private suspend fun setActiveUser(userId: String?) {
        writeActiveUser(userId)
        runCatching { onActiveUserChanged(userId) }.onFailure { DataLog.w(TAG, "Owner change hook failed", it) }
    }

    private fun writeActiveUser(userId: String?) {
        _activeUserId.value = userId
        settings.setActiveUserId(userId)
        accounts.setActiveOwnerUserId(userId)
    }

    private fun toAccount(user: UserEntity, keysReady: Boolean): LocalAccount {
        val vaultUserId = runCatching { ghostStore.read()?.userId }.getOrNull()
        return LocalAccount(
            userId = user.id,
            username = user.username,
            displayName = ProfileUtils.buildDisplayName(user),
            type = if (vaultUserId != null && vaultUserId == user.id) AccountType.GHOST else AccountType.STANDARD,
            hasPhoto = user.profilePicture?.isNotEmpty() == true,
            keysReady = keysReady,
        )
    }

    private suspend fun resetLegacyTrustOnce() {
        if (uiPrefs.legacyTrustResetDone) return
        runCatching { resetLegacyTrust() }
            .onSuccess { changed ->
                DataLog.d(TAG, "Legacy trust reset: $changed peer(s) now OPEN")
                // Pending before done: a crash in between still shows the notice (the rerun finds 0 rows).
                if (changed > 0) uiPrefs.setLegacyTrustNoticePending(true)
                uiPrefs.setLegacyTrustResetDone(true)
            }
            .onFailure { DataLog.w(TAG, "Legacy trust reset failed; will retry", it) }
    }
}
