// ConversationsViewModel - State of the Chats tab: summaries joined with peers, filters and mesh banner.
package com.asylo.nexa.feature.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.domain.model.ConversationSummary
import com.asylo.nexa.core.domain.model.SessionState
import com.asylo.nexa.core.domain.repository.DeviceStatusRepository
import com.asylo.nexa.core.domain.repository.MeshController
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SessionRepository
import com.asylo.nexa.di.FeatureDependencies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How far the summaries query got. */
internal sealed interface SummariesLoad {
    data object Loading : SummariesLoad
    data class Loaded(val summaries: List<ConversationSummary>) : SummariesLoad
    data object Failed : SummariesLoad
}

private data class ListInputs(
    val filter: ConversationFilter,
    val query: String,
    val sheetOpen: Boolean,
)

/**
 * One summaries query (newest message per peer) joined in memory with the peer catalog: no N+1
 * queries and no `runBlocking`. The list refreshes on every stored message because the engine
 * re-queries on `conversationChanges`. There is no unread badge: NEXA stores no read state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ConversationsViewModel(
    private val messaging: MessagingRepository,
    private val networking: NetworkingRepository,
    private val session: SessionRepository,
    private val mesh: MeshController,
    private val deviceStatus: DeviceStatusRepository,
    private val localDeviceId: () -> String,
    nearbyPermissionGranted: Boolean,
) : ViewModel() {

    private val filter = MutableStateFlow(ConversationFilter.All)
    private val query = MutableStateFlow("")
    private val sheetOpen = MutableStateFlow(false)
    private val nearbyGranted = MutableStateFlow(nearbyPermissionGranted)
    private val retry = MutableStateFlow(0)

    private val summaries: Flow<SummariesLoad> = retry.flatMapLatest {
        messaging.observeConversationSummaries()
            .map<List<ConversationSummary>, SummariesLoad> { SummariesLoad.Loaded(it) }
            .onStart { emit(SummariesLoad.Loading) }
            .catch { emit(SummariesLoad.Failed) }
    }

    private val peers: Flow<PeerInputs> = combine(
        networking.peerContacts,
        networking.connectivity,
        networking.discoveredPeers,
    ) { contacts, connectivity, discovered -> PeerInputs(contacts, connectivity, discovered.values.toList()) }

    private val banner: Flow<MeshBanner?> = combine(
        nearbyGranted,
        deviceStatus.status,
        mesh.status,
        networking.connectivity,
    ) { granted, device, meshStatus, connectivity ->
        ConversationsLogic.banner(granted, device, meshStatus, connectivity)
    }

    private val listInputs: Flow<ListInputs> = combine(filter, query, sheetOpen, ::ListInputs)

    val state: StateFlow<ConversationsUiState> =
        combine(summaries, session.session, peers, banner, listInputs) { load, sessionState, peerInputs, meshBanner, list ->
            buildState(load, sessionState, peerInputs, meshBanner, list)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ConversationsUiState())

    fun onAction(action: ConversationsAction) {
        when (action) {
            is ConversationsAction.SelectFilter -> filter.value = action.filter
            is ConversationsAction.QueryChanged -> query.value = action.query
            ConversationsAction.OpenNewChat -> sheetOpen.value = true
            ConversationsAction.DismissNewChat -> sheetOpen.value = false
            ConversationsAction.Retry -> retry.update { it + 1 }
            is ConversationsAction.NearbyPermissionChanged -> nearbyGranted.value = action.granted
            ConversationsAction.RestartMesh -> restartMesh()
        }
    }

    /** The relay-paused banner's Restart (the same restart as Restart radios). */
    private fun restartMesh() {
        viewModelScope.launch {
            try {
                mesh.restartAll()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Nothing more to say here: the banner follows the phase the controller settles on.
            }
        }
    }

    private fun buildState(
        load: SummariesLoad,
        sessionState: SessionState,
        peerInputs: PeerInputs,
        meshBanner: MeshBanner?,
        list: ListInputs,
    ): ConversationsUiState {
        val local = localDeviceId()
        val summaryList = (load as? SummariesLoad.Loaded)?.summaries.orEmpty()
        val signedIn = sessionState is SessionState.SignedIn
        val allRows = if (signedIn) ConversationsLogic.rows(summaryList, peerInputs, local) else emptyList()
        val visible = ConversationsLogic.visibleRows(allRows, list.filter, list.query)
        val loading = load is SummariesLoad.Loading || sessionState is SessionState.Loading
        val failed = load is SummariesLoad.Failed
        val sheet = if (list.sheetOpen) {
            NewChatSheetUi(
                inRangeCount = ConversationsLogic.inRangeCount(peerInputs.connectivity, peerInputs.discovered),
                knownContacts = ConversationsLogic.knownContacts(
                    peers = peerInputs,
                    conversationPeerIds = allRows.mapTo(HashSet()) { it.peerId },
                    localDeviceId = local,
                ),
            )
        } else {
            null
        }
        return ConversationsUiState(
            isLoading = loading,
            rows = visible,
            filter = list.filter,
            query = list.query,
            empty = if (loading || failed) null else ConversationsLogic.emptyReason(allRows, visible, list.filter, list.query),
            banner = meshBanner,
            loadError = failed,
            newChat = sheet,
        )
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        /** [features] getters are only read inside the initializer, i.e. when the ViewModel is first built. */
        fun factory(features: FeatureDependencies, nearbyPermissionGranted: Boolean) = viewModelFactory {
            initializer {
                val deps = ConversationsDependencies.from(features)
                ConversationsViewModel(
                    messaging = deps.messaging,
                    networking = deps.networking,
                    session = deps.session,
                    mesh = deps.mesh,
                    deviceStatus = deps.deviceStatus,
                    localDeviceId = deps.localDeviceId,
                    nearbyPermissionGranted = nearbyPermissionGranted,
                )
            }
        }
    }
}
