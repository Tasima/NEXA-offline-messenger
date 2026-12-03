// PeerDetailViewModel - Contact detail: trust, presence, security summary and trust changes.
package com.asylo.nexa.feature.peers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.util.GhostHandle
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Blueprint 5.7. Trust changes go through [NetworkingRepository.setPeerVisibility] only (never
 * `markPeerTrusted`): Verify is the only path to TRUSTED. When the peer becomes trusted while this
 * screen's state is observed (Verify was opened from here), a "<name> is trusted" message is sent.
 */
class PeerDetailViewModel(
    private val peerId: String,
    private val networking: NetworkingRepository,
    peers: PeerRepository,
    identity: IdentityRepository,
    settings: SettingsRepository,
    session: SessionRepository,
    private val mesh: MeshController,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private data class Local(val dialog: PeerDetailDialog? = null, val busy: Boolean = false)

    private val source = PeerRecordSource(peerId, networking, peers, identity, session, ioDispatcher)
    private val local = MutableStateFlow(Local())
    private val _events = Channel<PeerDetailEvent>(Channel.BUFFERED)
    val events: Flow<PeerDetailEvent> = _events.receiveAsFlow()

    /** Last visibility seen, to announce a change to TRUSTED made on the Verify screen. */
    private var lastVisibility: PeerVisibility? = null

    private val presence: Flow<PeerPresenceUi> =
        combine(networking.connectivity, networking.discoveredPeers) { link, discovered ->
            when {
                peerId in link.connectedDeviceIds -> PeerPresenceUi.Connected
                discovered.values.any { it.deviceId == peerId } -> PeerPresenceUi.InRange
                else -> PeerPresenceUi.Away
            }
        }.distinctUntilChanged()

    private val record = source.record.onEach(::announceTrustChange)

    val state: StateFlow<PeerDetailUiState> = combine(
        record,
        presence,
        networking.keyChangedPeers.map { peerId in it }.distinctUntilChanged(),
        settings.messagingSecurityModeFlow,
        local,
    ) { record, presence, keyChanged, mode, local ->
        if (record == null) return@combine PeerDetailUiState.NotFound
        PeerDetailUiState.Content(
            deviceId = peerId,
            title = peerTitleOf(record.displayName, record.fingerprint, peerId),
            isGhostPeer = GhostHandle.isGhostHandle(record.displayName),
            fingerprint = record.fingerprint?.toUi(),
            avatarKeyHex = record.avatarKeyHex,
            trust = record.visibility.toTrustLevel(),
            presence = presence,
            lastSeenAt = record.lastSeenAt,
            keysExchangedAt = record.keysExchangedAt,
            keyChanged = keyChanged,
            security = securityOf(mode, record.visibility, record.fingerprint != null),
            dialog = local.dialog,
            busy = local.busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PeerDetailUiState.Loading)

    fun onAction(action: PeerDetailAction) {
        when (action) {
            PeerDetailAction.BlockClicked -> local.update { it.copy(dialog = PeerDetailDialog.ConfirmBlock) }
            PeerDetailAction.RemoveTrustClicked -> local.update { it.copy(dialog = PeerDetailDialog.ConfirmRemoveTrust) }
            PeerDetailAction.DismissDialog -> local.update { it.copy(dialog = null) }
            PeerDetailAction.ConfirmBlock -> changeVisibility(PeerVisibility.BLOCKED, R.string.peer_detail_blocked_done)
            PeerDetailAction.ConfirmRemoveTrust -> changeVisibility(PeerVisibility.OPEN, R.string.peer_detail_trust_removed)
            PeerDetailAction.Unblock -> changeVisibility(PeerVisibility.OPEN, R.string.peer_detail_unblocked_done)
            PeerDetailAction.Disconnect -> disconnect()
        }
    }

    private fun changeVisibility(target: PeerVisibility, doneMessage: Int) {
        if (local.value.busy) return
        local.update { it.copy(dialog = null, busy = true) }
        viewModelScope.launch {
            val updated = runCatching { networking.setPeerVisibility(peerId, target) }.getOrNull()
            local.update { it.copy(busy = false) }
            val message = if (updated != null) doneMessage else R.string.peer_detail_update_failed
            _events.send(PeerDetailEvent.ShowMessage(UiText.Res(message)))
        }
    }

    private fun disconnect() {
        viewModelScope.launch {
            val ok = runCatching { mesh.disconnect(peerId) }.isSuccess
            val message = if (ok) R.string.peer_detail_disconnected else R.string.peer_detail_update_failed
            _events.send(PeerDetailEvent.ShowMessage(UiText.Res(message)))
        }
    }

    private fun announceTrustChange(record: PeerRecord?) {
        val previous = lastVisibility
        val current = record?.visibility
        lastVisibility = current
        if (record != null && previous != null && previous != PeerVisibility.TRUSTED && current == PeerVisibility.TRUSTED) {
            val title = peerTitleOf(record.displayName, record.fingerprint, peerId).asUiText()
            _events.trySend(PeerDetailEvent.ShowMessage(UiText.Res(R.string.peer_detail_now_trusted, title)))
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        /** Pure: what sending to this peer means right now (blueprint 5.7 security card). */
        fun securityOf(mode: MessagingSecurityMode, visibility: PeerVisibility, hasKey: Boolean): PeerSecurityUi =
            when {
                visibility == PeerVisibility.BLOCKED -> PeerSecurityUi.Blocked
                mode == MessagingSecurityMode.OPEN -> PeerSecurityUi.NotEncrypted
                visibility == PeerVisibility.TRUSTED && hasKey -> PeerSecurityUi.Encrypted
                else -> PeerSecurityUi.CantSendUntilVerified
            }
    }
}
