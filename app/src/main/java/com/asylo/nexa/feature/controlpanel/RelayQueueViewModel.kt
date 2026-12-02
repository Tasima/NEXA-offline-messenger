// RelayQueueViewModel - The signed-in account's queued bundles plus a count of bundles carried for others.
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

/**
 * Relay queue (blueprint 5.14): a read-only view of `MessagingRepository.relayQueue`, limited to
 * the signed-in account's own bundles by [ownRelayQueue] (another account's bundles on this phone
 * only add to the carried count), with names from that account's peer contacts. Time-based values
 * (ring, minutes left) are computed in the UI from a minute ticker, so this state only changes
 * when the queue or names change.
 */
class RelayQueueViewModel(
    messaging: MessagingRepository,
    networking: NetworkingRepository,
) : ViewModel() {

    val state: StateFlow<RelayQueueUiState> =
        combine(ownRelayQueue(messaging).catch { emit(RelayQueueSnapshot()) }, networking.peerContacts) { snapshot, contacts ->
            RelayQueueMapper.map(snapshot, contacts)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RelayQueueUiState())

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
