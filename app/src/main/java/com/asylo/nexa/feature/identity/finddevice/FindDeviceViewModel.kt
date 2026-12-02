// FindDeviceViewModel - Blocked check, then a bounded connection attempt to a scanned device ID.
package com.asylo.nexa.feature.identity.finddevice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.PeerRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.ui.UiText
import com.asylo.nexa.feature.identity.IdentityUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Finds [deviceId] after a Connect scan (blueprint 5.12):
 * 1. a stored BLOCKED profile -> [FindPhase.Blocked] ([FindDeviceAction.Unblock] then continues);
 * 2. already connected -> [FindDeviceEvent.OpenChat];
 * 3. otherwise `ensureActiveConnection(deviceId, timeoutMs)`, which only reaches endpoints NEXA has
 *    already identified (the device ID is never used as an endpoint ID): success opens the chat,
 *    failure shows the NotFound sheet.
 *
 * [FindDeviceAction.Cancel] cancels the attempt and closes; after it, nothing opens the chat even
 * if the connection completes in the background. "Message anyway" never overwrites a stored
 * profile: only an unknown device is saved, with no name and OPEN visibility, and only in Open mode.
 */
class FindDeviceViewModel(
    private val deviceId: String,
    private val session: SessionRepository,
    private val networking: NetworkingRepository,
    private val peers: PeerRepository,
    settings: SettingsRepository,
    private val timeoutMs: Long = CONNECT_TIMEOUT_MS,
) : ViewModel() {

    private val local = MutableStateFlow(FindDeviceUiState(deviceIdPrefix = IdentityUi.deviceIdPrefix(deviceId)))

    val state: StateFlow<FindDeviceUiState> =
        combine(local, settings.messagingSecurityModeFlow) { current, mode ->
            current.copy(trustedOnly = mode == MessagingSecurityMode.REQUIRE_TRUSTED)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), local.value)

    private val trustedOnly = settings.messagingSecurityModeFlow

    private val eventChannel = Channel<FindDeviceEvent>(Channel.BUFFERED)
    val events: Flow<FindDeviceEvent> = eventChannel.receiveAsFlow()

    private var connectJob: Job? = null
    private var closed = false

    init {
        connectJob = viewModelScope.launch {
            val profile = lookupProfile()
            local.update { it.copy(knownPeer = profile != null) }
            if (profile?.visibility == PeerVisibility.BLOCKED) {
                local.update { it.copy(phase = FindPhase.Blocked) }
            } else {
                attemptConnection()
            }
        }
    }

    fun onAction(action: FindDeviceAction) {
        if (closed) return
        when (action) {
            FindDeviceAction.Cancel -> close(FindDeviceEvent.Close)
            FindDeviceAction.Unblock -> unblock()
            FindDeviceAction.Retry -> connect()
            FindDeviceAction.ShowOptions -> local.update { it.copy(sheetVisible = true) }
            FindDeviceAction.DismissSheet -> local.update { it.copy(sheetVisible = false) }
            FindDeviceAction.MessageAnyway -> messageAnyway()
            FindDeviceAction.OpenNearby -> close(FindDeviceEvent.OpenNearby)
        }
    }

    private fun connect() {
        connectJob?.cancel()
        connectJob = viewModelScope.launch { attemptConnection() }
    }

    private suspend fun attemptConnection() {
        if (networking.isDeviceConnected(deviceId)) {
            openChat()
            return
        }
        local.update { it.copy(phase = FindPhase.Connecting, sheetVisible = false) }
        val connected = try {
            networking.ensureActiveConnection(deviceId, timeoutMs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (connected) {
            openChat()
        } else {
            val known = lookupProfile() != null
            local.update { it.copy(phase = FindPhase.NotFound, sheetVisible = true, knownPeer = known) }
        }
    }

    private fun unblock() {
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            val updated = try {
                networking.setPeerVisibility(deviceId, PeerVisibility.OPEN)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            local.update { it.copy(busy = false) }
            if (updated == null) {
                send(FindDeviceEvent.ShowMessage(UiText.Res(R.string.identity_find_unblock_failed)))
            } else {
                connect()
            }
        }
    }

    private fun messageAnyway() {
        val current = local.value
        if (current.busy) return
        val trusted = trustedOnly.value == MessagingSecurityMode.REQUIRE_TRUSTED
        if (!current.knownPeer && trusted) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            val saved = saveIfUnknown(trusted)
            local.update { it.copy(busy = false) }
            if (saved) {
                openChat()
            } else {
                send(FindDeviceEvent.ShowMessage(UiText.Res(R.string.identity_find_save_failed)))
            }
        }
    }

    /** True when the device is (now) stored for this account. Never replaces an existing profile. */
    private suspend fun saveIfUnknown(trustedOnlyMode: Boolean): Boolean {
        if (lookupProfile() != null) return true
        if (trustedOnlyMode) return false
        val owner = session.activeUserId.value ?: return false
        return try {
            peers.upsertPeerProfile(
                deviceId = deviceId,
                displayName = null,
                lastEndpointId = null,
                visibility = PeerVisibility.OPEN,
                ownerUserId = owner,
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun lookupProfile(): PeerProfile? {
        networking.peerContacts.value[deviceId]?.let { return it }
        val owner = session.activeUserId.value ?: return null
        return try {
            peers.getPeerProfile(deviceId, owner)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun openChat() {
        if (closed) return
        closed = true
        connectJob?.cancel()
        send(FindDeviceEvent.OpenChat(deviceId))
    }

    private fun close(event: FindDeviceEvent) {
        closed = true
        connectJob?.cancel()
        send(event)
    }

    private fun send(event: FindDeviceEvent) {
        eventChannel.trySend(event)
    }

    companion object {
        /** Per-endpoint wait for the connection (blueprint 5.12: 10s). */
        const val CONNECT_TIMEOUT_MS = 10_000L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
