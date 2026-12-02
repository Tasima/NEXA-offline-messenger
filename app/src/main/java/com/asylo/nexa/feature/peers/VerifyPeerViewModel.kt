// VerifyPeerViewModel - Compares fingerprints in person and records trust or a block.
package com.asylo.nexa.feature.peers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Blueprint 5.8. "Codes match" re-reads the peer's key first and refuses to trust if it changed
 * since the code was shown; then `setPeerVisibility(TRUSTED)` (which also clears keyChanged).
 * "Codes don't match" offers Block. The QR check only compares device IDs.
 */
class VerifyPeerViewModel(
    private val peerId: String,
    private val networking: NetworkingRepository,
    peers: PeerRepository,
    private val identity: IdentityRepository,
    session: SessionRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private data class Local(
        val qrCheck: QrCheck = QrCheck.None,
        val mismatchDialog: Boolean = false,
        val busy: Boolean = false,
    )

    private val source = PeerRecordSource(peerId, networking, peers, identity, session, ioDispatcher)
    private val local = MutableStateFlow(Local())
    private val _events = Channel<VerifyPeerEvent>(Channel.BUFFERED)
    val events: Flow<VerifyPeerEvent> = _events.receiveAsFlow()

    private val yourCode: Flow<FingerprintUi?> = flow {
        val key = withContext(ioDispatcher) { runCatching { identity.getDevicePublicKey() }.getOrNull() }
        emit(KeyFingerprint.ofOrNull(key)?.toUi())
    }

    val state: StateFlow<VerifyPeerUiState> = combine(source.record, yourCode, local) { record, yours, local ->
        if (record == null) return@combine VerifyPeerUiState.NotFound
        VerifyPeerUiState.Content(
            peerTitle = peerTitleOf(record.displayName, record.fingerprint, peerId),
            trust = record.visibility.toTrustLevel(),
            theirCode = record.fingerprint?.toUi(),
            yourCode = yours,
            qrCheck = local.qrCheck,
            showMismatchDialog = local.mismatchDialog,
            busy = local.busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), VerifyPeerUiState.Loading)

    fun onAction(action: VerifyPeerAction) {
        when (action) {
            VerifyPeerAction.CodesMatch -> trust()
            VerifyPeerAction.CodesDontMatch -> local.update { it.copy(mismatchDialog = true) }
            VerifyPeerAction.DismissDialog -> local.update { it.copy(mismatchDialog = false) }
            VerifyPeerAction.ConfirmBlock -> block()
            is VerifyPeerAction.QrScanned -> local.update { it.copy(qrCheck = qrCheckOf(action.deviceId, peerId)) }
        }
    }

    private fun trust() {
        val shown = (state.value as? VerifyPeerUiState.Content)?.theirCode ?: return
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            // Never trust a key the person didn't just compare.
            if (source.currentFingerprint()?.hex != shown.hex) {
                source.reload()
                local.update { it.copy(busy = false, qrCheck = QrCheck.None) }
                _events.send(VerifyPeerEvent.ShowMessage(UiText.Res(R.string.verify_key_changed_while_open)))
                return@launch
            }
            val updated = runCatching { networking.setPeerVisibility(peerId, PeerVisibility.TRUSTED) }.getOrNull()
            local.update { it.copy(busy = false) }
            _events.send(
                if (updated != null) {
                    VerifyPeerEvent.Verified
                } else {
                    VerifyPeerEvent.ShowMessage(UiText.Res(R.string.verify_save_failed))
                },
            )
        }
    }

    private fun block() {
        if (local.value.busy) return
        local.update { it.copy(mismatchDialog = false, busy = true) }
        viewModelScope.launch {
            val updated = runCatching { networking.setPeerVisibility(peerId, PeerVisibility.BLOCKED) }.getOrNull()
            local.update { it.copy(busy = false) }
            _events.send(
                if (updated != null) {
                    VerifyPeerEvent.Blocked
                } else {
                    VerifyPeerEvent.ShowMessage(UiText.Res(R.string.verify_save_failed))
                },
            )
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        /** Pure: device IDs are UUIDs; compare them trimmed and case-insensitively. */
        fun qrCheckOf(scannedDeviceId: String, peerId: String): QrCheck =
            if (scannedDeviceId.trim().equals(peerId.trim(), ignoreCase = true)) {
                QrCheck.SameDevice
            } else {
                QrCheck.DifferentDevice
            }
    }
}
