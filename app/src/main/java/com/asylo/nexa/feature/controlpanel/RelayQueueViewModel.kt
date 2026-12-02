// RelayQueueViewModel - This device's own queued bundles plus a count of bundles carried for others.
package com.asylo.nexa.feature.controlpanel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asylo.nexa.core.domain.model.RelayQueueSnapshot
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

// TODO(P5-merge): MessagingRepository.relayQueue is device-wide (`sourceID == deviceID`), so bundles
//  queued by another account on this phone also show up here. Needed in MessagingEngine.relayQueue:
//  keep only `own` bundles whose bundleId is an outgoing messageId stored for the active owner
//  (sendText records messageId = bundleId), and count the rest under carryingForOthers.
/**
 * Relay queue (blueprint 5.14): a read-only view of `MessagingRepository.relayQueue`, with names
 * from the signed-in user's peer contacts. Time-based values (ring, minutes left) are computed in
 * the UI from a minute ticker, so this state only changes when the queue or names change.
 */
class RelayQueueViewModel(
    messaging: MessagingRepository,
    networking: NetworkingRepository,
) : ViewModel() {

    val state: StateFlow<RelayQueueUiState> =
        combine(messaging.relayQueue.catch { emit(RelayQueueSnapshot()) }, networking.peerContacts) { snapshot, contacts ->
            RelayQueueMapper.map(snapshot, contacts)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RelayQueueUiState())

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
