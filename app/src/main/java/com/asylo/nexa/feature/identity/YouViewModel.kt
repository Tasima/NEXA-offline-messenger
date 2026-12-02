// YouViewModel - Own identity for the You tab: account, device fingerprint, QR code and sharing.
package com.asylo.nexa.feature.identity

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.LocalAccount
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.AccountRepository
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Builds the You tab from the signed-in account, the device public key (read on IO) and the device
 * ID (QR content, rendered off main by [images]). The photo is read again on [YouAction.Refresh]
 * because a new photo doesn't change the session's account value.
 *
 * Ghost: no photo, no username and no Share; nothing is ever written to the share cache.
 */
class YouViewModel(
    private val session: SessionRepository,
    private val accounts: AccountRepository,
    private val identity: IdentityRepository,
    private val deviceId: () -> String,
    private val images: IdentityImages,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private data class Local(
        val keyLoaded: Boolean = false,
        val fingerprint: FingerprintUi? = null,
        val settingUpKeys: Boolean = false,
        val qr: QrUi = QrUi.Loading,
        val avatar: ImageBitmap? = null,
        val isSharing: Boolean = false,
    )

    private val local = MutableStateFlow(Local())
    private val refreshes = MutableStateFlow(0)

    // The initial value already reflects the session, so a Ghost's first frame is never Standard.
    val state: StateFlow<YouUiState> = combine(session.session, local) { current, l -> buildState(current, l) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = buildState(session.session.value, local.value),
        )

    private val eventChannel = Channel<YouEvent>(Channel.BUFFERED)
    val events: Flow<YouEvent> = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch { loadKey() }
        viewModelScope.launch { loadQr() }
        viewModelScope.launch {
            combine(signedInAccount().distinctUntilChanged(), refreshes) { account, _ -> account }
                .collectLatest { account -> loadAvatar(account) }
        }
    }

    fun onAction(action: YouAction) {
        when (action) {
            YouAction.Refresh -> {
                refreshes.update { it + 1 }
                viewModelScope.launch { loadKey() }
            }
            YouAction.SetUpKeys -> setUpKeys()
            YouAction.RetryQr -> if (local.value.qr is QrUi.Error) viewModelScope.launch { loadQr() }
            YouAction.Share -> share()
            is YouAction.ShareFinished -> {
                local.update { it.copy(isSharing = false) }
                if (!action.shared) send(YouEvent.ShowMessage(UiText.Res(R.string.identity_you_share_failed)))
            }
            YouAction.ShareCancelled -> local.update { it.copy(isSharing = false) }
        }
    }

    private fun buildState(current: SessionState, l: Local): YouUiState {
        // No account (e.g. mid sign-out): nothing account-specific, never a default "Standard".
        val account = (current as? SessionState.SignedIn)?.account ?: return YouUiState()
        val ghost = account.type == AccountType.GHOST
        return YouUiState(
            loading = !l.keyLoaded,
            signedIn = true,
            isGhost = ghost,
            displayName = if (ghost) null else account.displayName,
            // "@amara" only adds information when the shown name isn't the username itself.
            username = if (ghost) null else account.username.takeIf { it != account.displayName },
            avatar = if (ghost) null else l.avatar,
            fingerprint = l.fingerprint,
            keyMissing = l.keyLoaded && l.fingerprint == null,
            settingUpKeys = l.settingUpKeys,
            qr = l.qr,
            isSharing = l.isSharing,
        )
    }

    private fun signedInAccount(): Flow<LocalAccount?> =
        session.session.map { (it as? SessionState.SignedIn)?.account }

    private suspend fun loadKey() {
        val fingerprint = withContext(ioDispatcher) {
            runCatching { KeyFingerprint.ofOrNull(identity.getDevicePublicKey()) }.getOrNull()
        }
        local.update { it.copy(keyLoaded = true, fingerprint = fingerprint?.let { fp -> FingerprintUi(fp.hex) }) }
    }

    private suspend fun loadQr() {
        local.update { it.copy(qr = QrUi.Loading) }
        val id = withContext(ioDispatcher) { runCatching { deviceId() }.getOrNull() }
        val bitmap = id?.takeIf { it.isNotBlank() }?.let { images.qrCode(it) }
        local.update { it.copy(qr = if (bitmap != null) QrUi.Ready(bitmap) else QrUi.Error) }
    }

    private suspend fun loadAvatar(account: LocalAccount?) {
        if (account == null || account.type == AccountType.GHOST || !account.hasPhoto) {
            local.update { it.copy(avatar = null) }
            return
        }
        val bytes = withContext(ioDispatcher) {
            runCatching { accounts.getCurrentUser() }.getOrNull()
                ?.takeIf { it.id == account.userId }
                ?.profilePicture
        }
        val avatar = bytes?.let { images.avatar(it) }
        local.update { it.copy(avatar = avatar) }
    }

    private fun setUpKeys() {
        if (local.value.settingUpKeys) return
        local.update { it.copy(settingUpKeys = true) }
        viewModelScope.launch {
            withContext(ioDispatcher) { runCatching { identity.initializeDeviceKeys() } }
            loadKey()
            local.update { it.copy(settingUpKeys = false) }
            if (local.value.fingerprint == null) {
                send(YouEvent.ShowMessage(UiText.Res(R.string.identity_you_keys_failed)))
            }
        }
    }

    private fun share() {
        val current = local.value
        val qr = current.qr as? QrUi.Ready ?: return
        val ghost = (session.session.value as? SessionState.SignedIn)?.account?.type != AccountType.STANDARD
        if (ghost || current.isSharing) return
        local.update { it.copy(isSharing = true) }
        send(YouEvent.ShareQr(qr.bitmap))
    }

    private fun send(event: YouEvent) {
        eventChannel.trySend(event)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
