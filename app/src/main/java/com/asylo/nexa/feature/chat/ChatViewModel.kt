// ChatViewModel - One conversation: stored messages, optimistic sends, send gates and sheets.
package com.asylo.nexa.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.core.domain.model.ConversationMessage
import com.asylo.nexa.core.domain.model.MessagingSecurityMode
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.SendFailure
import com.asylo.nexa.core.domain.model.SendResult
import com.asylo.nexa.core.domain.repository.IdentityRepository
import com.asylo.nexa.core.domain.repository.MessagingRepository
import com.asylo.nexa.core.domain.repository.NetworkingRepository
import com.asylo.nexa.core.domain.repository.SettingsRepository
import com.asylo.nexa.core.domain.util.KeyFingerprint
import com.asylo.nexa.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private sealed interface MessagesLoad {
    data object Loading : MessagesLoad
    data class Loaded(val messages: List<ConversationMessage>) : MessagesLoad
    data object Failed : MessagesLoad
}

private data class PeerInputs(val snapshot: PeerSnapshot?, val key: PeerKeyState, val presence: PeerPresenceUi)

private data class ScreenInputs(val sheet: ChatSheet?, val bannerCollapsed: Boolean, val connecting: Boolean)

/**
 * Chat with [peerId].
 *
 * - Sends go through [MessagingRepository.sendText], which runs in the app scope, so leaving the
 *   screen never loses a half-finished send. A Sending bubble keyed by a client id appears at once;
 *   on success the id maps to the bundle id so the list key stays stable; on failure the bubble
 *   shows "Not sent", nothing is stored and the text goes back to the composer.
 * - The peer key is read from the key store on [ioDispatcher] whenever the stored profile, the
 *   key-changed set or a connection attempt may have changed it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val peerId: String,
    private val messaging: MessagingRepository,
    private val networking: NetworkingRepository,
    private val identity: IdentityRepository,
    private val settings: SettingsRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val offsetAt: (Long) -> Int = MessageDays::defaultOffset,
    private val newClientId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val eventChannel = Channel<ChatEvent>(Channel.BUFFERED)
    val events: Flow<ChatEvent> = eventChannel.receiveAsFlow()

    private val pending = MutableStateFlow<List<PendingSend>>(emptyList())
    private val sheet = MutableStateFlow<ChatSheet?>(null)
    private val bannerCollapsed = MutableStateFlow(false)
    private val connecting = MutableStateFlow(false)
    private val keyRefresh = MutableStateFlow(0)
    private val reload = MutableStateFlow(0)

    private val snapshot: Flow<PeerSnapshot?> =
        networking.peerContacts.map { contacts -> contacts[peerId]?.let(PeerSnapshot::of) }.distinctUntilChanged()

    private val keyState: Flow<PeerKeyState> = combine(
        snapshot.map { it?.copy(lastSeenMillis = 0L) }.distinctUntilChanged(),
        networking.keyChangedPeers.map { peerId in it }.distinctUntilChanged(),
        keyRefresh,
    ) { _, _, _ -> }
        .mapLatest { readKey() }
        .onStart { emit(PeerKeyState.Loading) }

    private val messages: Flow<MessagesLoad> = reload.flatMapLatest {
        messaging.observeConversation(peerId)
            .map<List<ConversationMessage>, MessagesLoad> { MessagesLoad.Loaded(it) }
            .onStart { emit(MessagesLoad.Loading) }
            .catch { emit(MessagesLoad.Failed) }
    }

    private val peerInputs: Flow<PeerInputs> = combine(
        snapshot,
        keyState,
        networking.connectivity,
        networking.discoveredPeers,
        connecting,
    ) { snap, key, connectivity, discovered, isConnecting ->
        val presence = MessagingUiMapper.presenceOf(peerId, connectivity, discovered.values, snap?.lastSeenMillis)
        val shown = if (isConnecting && presence != PeerPresenceUi.Connected) PeerPresenceUi.Connecting else presence
        PeerInputs(snap, key, shown)
    }

    private val screenInputs: Flow<ScreenInputs> = combine(sheet, bannerCollapsed, connecting, ::ScreenInputs)

    val state: StateFlow<ChatUiState> = combine(
        messages,
        pending,
        peerInputs,
        settings.messagingSecurityModeFlow,
        screenInputs,
    ) { load, pendingSends, peer, mode, screen -> buildState(load, pendingSends, peer, mode, screen) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ChatUiState(peer = ChatLogic.header(peerId, null, PeerKeyState.Loading, PeerPresenceUi.Unknown)),
        )

    fun onAction(action: ChatAction) {
        when (action) {
            is ChatAction.Send -> send(action.text)
            is ChatAction.Retry -> retry(action.key)
            is ChatAction.Copy -> copy(action.key)
            is ChatAction.OpenInfo -> sheet.value = ChatSheet.MessageInfo(action.key)
            ChatAction.OpenRelayWindow -> sheet.value = ChatSheet.RelayWindow
            ChatAction.DismissSheet -> sheet.value = null
            ChatAction.ConnectNow -> connect()
            ChatAction.Unblock -> unblock()
            ChatAction.Attach, ChatAction.Mic -> emit(ChatEvent.Snackbar(UiText.Res(R.string.chat_not_available)))
            ChatAction.ToggleSecurityBanner -> bannerCollapsed.update { !it }
            ChatAction.RetryLoad -> reload.update { it + 1 }
        }
    }

    private fun buildState(
        load: MessagesLoad,
        pendingSends: List<PendingSend>,
        peer: PeerInputs,
        mode: MessagingSecurityMode,
        screen: ScreenInputs,
    ): ChatUiState {
        val block = ChatLogic.sendBlockOf(peer.snapshot?.visibility, mode, peer.key)
        val stored = (load as? MessagesLoad.Loaded)?.messages.orEmpty()
        return ChatUiState(
            peer = ChatLogic.header(peerId, peer.snapshot, peer.key, peer.presence),
            security = ChatLogic.securityOf(mode, block, peer.key),
            bannerCollapsed = screen.bannerCollapsed,
            sendBlock = block,
            items = ChatLogic.buildItems(stored, pendingSends, offsetAt),
            isLoading = load is MessagesLoad.Loading,
            loadError = load is MessagesLoad.Failed,
            isConnecting = screen.connecting,
            sheet = screen.sheet,
        )
    }

    private suspend fun readKey(): PeerKeyState = withContext(ioDispatcher) {
        val key = try {
            identity.getPeerPublicKey(peerId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        KeyFingerprint.ofOrNull(key)?.let { PeerKeyState.Present(it.hex) } ?: PeerKeyState.Missing
    }

    private fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        if (state.value.sendBlock != null) {
            emit(ChatEvent.RestoreDraft(raw))
            return
        }
        val clientId = CLIENT_ID_PREFIX + newClientId()
        pending.update { it + PendingSend(clientId, text, clock(), PendingStatus.Sending) }
        launchSend(clientId, text)
    }

    private fun retry(key: String) {
        val target = pending.value.firstOrNull { it.clientId == key && it.status is PendingStatus.Failed } ?: return
        pending.update { list ->
            list.map { if (it.clientId == key) it.copy(status = PendingStatus.Sending, createdAtMillis = clock()) else it }
        }
        emit(ChatEvent.ClearDraftIfEquals(target.text))
        launchSend(key, target.text)
    }

    private fun launchSend(clientId: String, text: String) {
        viewModelScope.launch {
            val result = try {
                messaging.sendText(peerId, text)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SendResult.Failed(SendFailure.UNKNOWN)
            }
            val status = when (result) {
                is SendResult.Sent -> PendingStatus.Sent(result.messageId)
                is SendResult.Failed -> PendingStatus.Failed(result.reason)
            }
            pending.update { list -> list.map { if (it.clientId == clientId) it.copy(status = status) else it } }
            if (result is SendResult.Failed) emit(ChatEvent.RestoreDraft(text))
        }
    }

    private fun copy(key: String) {
        val bubble = state.value.items.firstOrNull { it.key == key } as? ChatItem.Bubble ?: return
        bubble.text?.let { emit(ChatEvent.CopyText(it)) }
    }

    private fun connect() {
        if (connecting.value) return
        connecting.value = true
        viewModelScope.launch {
            val connected = try {
                networking.ensureActiveConnection(peerId, CONNECT_TIMEOUT_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            connecting.value = false
            keyRefresh.update { it + 1 }
            val message = if (connected) R.string.chat_connected else R.string.chat_connect_failed
            emit(ChatEvent.Snackbar(UiText.Res(message)))
        }
    }

    private fun unblock() {
        viewModelScope.launch {
            val updated = try {
                networking.setPeerVisibility(peerId, PeerVisibility.OPEN)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val message = if (updated != null) R.string.chat_unblocked else R.string.chat_unblock_failed
            emit(ChatEvent.Snackbar(UiText.Res(message)))
        }
    }

    private fun emit(event: ChatEvent) {
        eventChannel.trySend(event)
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val CLIENT_ID_PREFIX = "local-"

        /** AppModule getters are only read inside the initializer, i.e. when the ViewModel is first built. */
        fun factory(peerId: String, provided: ChatDependencies?) = viewModelFactory {
            initializer {
                val deps = provided ?: ChatDependencies.fromAppModule()
                ChatViewModel(
                    peerId = peerId,
                    messaging = deps.messaging,
                    networking = deps.networking,
                    identity = deps.identity,
                    settings = deps.settings,
                )
            }
        }
    }
}
