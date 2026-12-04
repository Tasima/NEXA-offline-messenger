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
import com.asylo.nexa.core.domain.util.TrustTransition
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Trust changes go through [NetworkingRepository.setPeerVisibility], which refuses TRUSTED:
 * Verify ([NetworkingRepository.trustPeerKey]) is the only path to TRUSTED.
 *
 * "<name> is trusted" is announced only for a change to TRUSTED seen after
 * [PeerDetailAction.VerifyOpened] and before this screen is back ([PeerDetailAction.ScreenResumed]),
 * and only once, as in the chat. So trust given elsewhere (the chat's Verify, another tab, a scan)
 * while this screen sits in a back stack, or after a Verify opened here was left without trusting,
 * is not announced here. The watch reads the catalog in `viewModelScope`, not the UI state, so a
 * change made while Verify is on top is caught (Verify's save reaches the catalog before it pops)
 * and the event waits in the channel until the screen collects again.
 *
 * Known gap (same as the chat): the flag can't tell who gave the trust. If a Verify opened here is
 * still open and the peer is trusted somewhere else meanwhile (another tab), it is announced here
 * too when this screen is next shown.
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

    /** Verify was opened from here and this screen hasn't been resumed since. Main thread only. */
    private var awaitingVerify = false

    private val presence: Flow<PeerPresenceUi> =
        combine(networking.connectivity, networking.discoveredPeers) { link, discovered ->
            when {
                peerId in link.connectedDeviceIds -> PeerPresenceUi.Connected
                discovered.values.any { it.deviceId == peerId } -> PeerPresenceUi.InRange
                else -> PeerPresenceUi.Away
            }
        }.distinctUntilChanged()

    init {
        announceWhenTrusted()
    }

    val state: StateFlow<PeerDetailUiState> = combine(
        source.record,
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
            PeerDetailAction.VerifyOpened -> awaitingVerify = true
            PeerDetailAction.ScreenResumed -> awaitingVerify = false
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

    /**
     * Announces a change to TRUSTED (from a known, non-trusted visibility) made while
     * [awaitingVerify] is set, then clears it: one announcement per Verify opened from here.
     */
    private fun announceWhenTrusted() {
        viewModelScope.launch {
            var previous: PeerVisibility? = null
            networking.peerContacts.map { it[peerId] }.distinctUntilChanged().collect { profile ->
                val current = profile?.visibility ?: return@collect
                if (awaitingVerify && TrustTransition.becameTrusted(previous, current)) {
                    awaitingVerify = false
                    val fingerprint = source.currentFingerprint()
                    val title = peerTitleOf(profile.displayName, fingerprint, peerId).asUiText()
                    _events.trySend(PeerDetailEvent.ShowMessage(UiText.Res(R.string.peer_detail_now_trusted, title)))
                }
                previous = current
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        /** Pure: what sending to this peer means right now (the security card). */
        fun securityOf(mode: MessagingSecurityMode, visibility: PeerVisibility, hasKey: Boolean): PeerSecurityUi =
            when {
                visibility == PeerVisibility.BLOCKED -> PeerSecurityUi.Blocked
                mode == MessagingSecurityMode.OPEN -> PeerSecurityUi.NotEncrypted
                visibility == PeerVisibility.TRUSTED && hasKey -> PeerSecurityUi.Encrypted
                else -> PeerSecurityUi.CantSendUntilVerified
            }
    }
}
