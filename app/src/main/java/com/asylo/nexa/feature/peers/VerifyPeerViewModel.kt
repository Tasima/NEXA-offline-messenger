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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Blueprint 5.8.
 *
 * The code the person compares is pinned ([Local.comparedHex]): the first code shown, or the code
 * shown when they acknowledged a change. When the live code moves away from it, or the peer enters
 * `keyChangedPeers`, the screen raises a key-changed banner and "Codes match" stays off until it
 * is acknowledged. "Codes match" also re-reads the key right before saving and refuses unless it
 * is still the pinned code; then `trustPeerKey(pinned code)`, which stores exactly that key with
 * the trust (and refuses if the key moved meanwhile) and clears keyChanged.
 *
 * "Codes don't match" on a trusted peer removes trust first (`setPeerVisibility(OPEN)`): the stored
 * trusted key isn't theirs. It then offers Block. The QR check only compares device IDs.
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
        val mismatchDialog: MismatchDialog? = null,
        val busy: Boolean = false,
        /** The code being compared (null until a key is shown). */
        val comparedHex: String? = null,
        /** The key changed after [comparedHex] was shown and the person hasn't acknowledged it. */
        val codeChanged: Boolean = false,
    )

    private val source = PeerRecordSource(peerId, networking, peers, identity, session, ioDispatcher)
    private val local = MutableStateFlow(Local())
    private val _events = Channel<VerifyPeerEvent>(Channel.BUFFERED)
    val events: Flow<VerifyPeerEvent> = _events.receiveAsFlow()

    /** Last record seen (main thread only): its trust and code drive the actions. */
    private var latest: PeerRecord? = null

    /** Last `keyChangedPeers` membership seen; null before the first value. */
    private var flaggedBefore: Boolean? = null

    private val yourCode: Flow<FingerprintUi?> = flow {
        val key = withContext(ioDispatcher) { runCatching { identity.getDevicePublicKey() }.getOrNull() }
        emit(KeyFingerprint.ofOrNull(key)?.toUi())
    }

    private val record: Flow<PeerRecord?> = source.record.onEach(::onRecord)

    private val keyChangeFlag: Flow<Boolean> = networking.keyChangedPeers
        .map { peerId in it }
        .distinctUntilChanged()
        .onEach(::onKeyChangeFlag)

    val state: StateFlow<VerifyPeerUiState> = combine(record, yourCode, local, keyChangeFlag) { record, yours, local, _ ->
        if (record == null) return@combine VerifyPeerUiState.NotFound
        VerifyPeerUiState.Content(
            peerTitle = peerTitleOf(record.displayName, record.fingerprint, peerId),
            trust = record.visibility.toTrustLevel(),
            theirCode = record.fingerprint?.toUi(),
            yourCode = yours,
            qrCheck = local.qrCheck,
            mismatchDialog = local.mismatchDialog,
            codeChanged = local.codeChanged,
            busy = local.busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), VerifyPeerUiState.Loading)

    fun onAction(action: VerifyPeerAction) {
        when (action) {
            VerifyPeerAction.CodesMatch -> trust()
            VerifyPeerAction.CodesDontMatch -> codesDontMatch()
            VerifyPeerAction.DismissDialog -> local.update { it.copy(mismatchDialog = null) }
            VerifyPeerAction.ConfirmBlock -> block()
            VerifyPeerAction.AcknowledgeCodeChange ->
                local.update { it.copy(codeChanged = false, comparedHex = latest?.fingerprint?.hex) }
            is VerifyPeerAction.QrScanned -> local.update { it.copy(qrCheck = qrCheckOf(action.deviceId, peerId)) }
        }
    }

    /** Pins the first code shown; any later, different code is a change the person must see. */
    private fun onRecord(record: PeerRecord?) {
        latest = record
        val hex = record?.fingerprint?.hex ?: return
        val compared = local.value.comparedHex
        if (compared == null) {
            local.update { it.copy(comparedHex = hex) }
        } else if (compared != hex) {
            markCodeChanged()
        }
    }

    /**
     * The peer newly entered `keyChangedPeers` while this screen was open. The new key is stored
     * before the catalog updates, so re-read it now.
     */
    private fun onKeyChangeFlag(flagged: Boolean) {
        val before = flaggedBefore
        flaggedBefore = flagged
        if (before == false && flagged) {
            source.reload()
            markCodeChanged()
        }
    }

    private fun markCodeChanged() {
        val current = local.value
        if (current.comparedHex == null || current.codeChanged) return
        local.update { it.copy(codeChanged = true) }
        _events.trySend(VerifyPeerEvent.ShowMessage(UiText.Res(R.string.verify_key_changed_while_open)))
    }

    private fun trust() {
        val current = local.value
        if (current.busy || current.codeChanged) return
        val compared = current.comparedHex ?: return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            // Never trust a key the person didn't compare: re-read it right before saving.
            if (source.currentFingerprint()?.hex != compared) {
                local.update { it.copy(busy = false) }
                source.reload()
                markCodeChanged()
                return@launch
            }
            val updated = runCatching { networking.trustPeerKey(peerId, KeyFingerprint(compared)) }.getOrNull()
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

    /** A trusted peer whose codes don't match has a wrong trusted key: drop trust before asking. */
    private fun codesDontMatch() {
        if (local.value.busy) return
        if (latest?.visibility != PeerVisibility.TRUSTED) {
            local.update { it.copy(mismatchDialog = MismatchDialog.OfferBlock) }
            return
        }
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            val updated = runCatching { networking.setPeerVisibility(peerId, PeerVisibility.OPEN) }.getOrNull()
            if (updated != null) {
                local.update { it.copy(busy = false, mismatchDialog = MismatchDialog.TrustRemoved) }
            } else {
                local.update { it.copy(busy = false) }
                _events.send(VerifyPeerEvent.ShowMessage(UiText.Res(R.string.verify_untrust_failed)))
            }
        }
    }

    private fun block() {
        if (local.value.busy) return
        local.update { it.copy(mismatchDialog = null, busy = true) }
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
