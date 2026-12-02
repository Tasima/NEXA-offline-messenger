// ChatScreen - Stateless conversation screen: header, security banner, reversed message list, composer.
package com.asylo.nexa.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.rememberNow
import com.asylo.nexa.feature.chat.component.ChatBubble
import com.asylo.nexa.feature.chat.component.ChatComposer
import com.asylo.nexa.feature.chat.component.ChatMeshStrip
import com.asylo.nexa.feature.chat.component.ChatTopBar
import com.asylo.nexa.feature.chat.component.ComposerGate
import com.asylo.nexa.feature.chat.component.DayHeader
import com.asylo.nexa.feature.chat.component.SecurityBanner
import com.asylo.nexa.feature.chat.info.MessageInfoSheet
import com.asylo.nexa.feature.chat.info.RelayWindowSheet
import kotlinx.coroutines.launch

/** Test tag on the Chat root (used by the shell tests). */
const val CHAT_SCREEN_TAG = "chat_screen"

/** Navigation out of the chat; the Route wires these to the shell's lambdas. */
class ChatNavigation(
    val onBack: () -> Unit,
    val onOpenPeer: () -> Unit,
    val onOpenSafety: () -> Unit,
    val onVerifyPeer: () -> Unit,
)

/**
 * @param onSend reads and clears [draft], then dispatches [ChatAction.Send] (owned by the Route).
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    draft: TextFieldState,
    onAction: (ChatAction) -> Unit,
    onSend: () -> Unit,
    navigation: ChatNavigation,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    listState: LazyListState = rememberLazyListState(),
) {
    val colors = NexaTheme.colors
    val now by rememberNow()
    val peerName = if (state.peer.titleIsFingerprint) stringResource(R.string.chat_this_contact) else state.peer.title
    val speaker = if (state.peer.titleIsFingerprint) stringResource(R.string.chat_them) else state.peer.title

    Scaffold(
        modifier = modifier.testTag(CHAT_SCREEN_TAG),
        containerColor = colors.background,
        contentColor = colors.onSurface,
        topBar = {
            ChatTopBar(
                peer = state.peer,
                security = state.security,
                nowMillis = now,
                onBack = navigation.onBack,
                onOpenPeer = navigation.onOpenPeer,
            )
        },
        bottomBar = {
            Column {
                // Above the composer: the shell hides the global status bar while the keyboard is up.
                state.meshBanner?.let { ChatMeshStrip(it) }
                val block = state.sendBlock
                if (block != null) {
                    ComposerGate(
                        block = block,
                        peerName = peerName,
                        isConnecting = state.isConnecting,
                        onVerify = navigation.onVerifyPeer,
                        onOpenSafety = navigation.onOpenSafety,
                        onConnect = { onAction(ChatAction.ConnectNow) },
                        onUnblock = { onAction(ChatAction.Unblock) },
                    )
                } else {
                    ChatComposer(
                        draft = draft,
                        onSend = onSend,
                        onAttach = { onAction(ChatAction.Attach) },
                        onMic = { onAction(ChatAction.Mic) },
                        onRelayWindow = { onAction(ChatAction.OpenRelayWindow) },
                    )
                }
            }
        },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                state.loadError -> LoadError(onRetry = { onAction(ChatAction.RetryLoad) })
                state.isLoading -> Loading()
                else -> MessageList(
                    state = state,
                    peerName = peerName,
                    speaker = speaker,
                    nowMillis = now,
                    listState = listState,
                    onAction = onAction,
                    onOpenSafety = navigation.onOpenSafety,
                )
            }
        }
    }

    when (val sheet = state.sheet) {
        is ChatSheet.MessageInfo -> {
            val bubble = state.infoBubble
            if (bubble != null) {
                MessageInfoSheet(
                    bubble = bubble,
                    peer = state.peer,
                    peerName = peerName,
                    nowMillis = now,
                    onCopy = { onAction(ChatAction.Copy(bubble.key)) },
                    onRetry = { onAction(ChatAction.DismissSheet); onAction(ChatAction.Retry(bubble.key)) },
                    onVerify = { onAction(ChatAction.DismissSheet); navigation.onVerifyPeer() },
                    onDismiss = { onAction(ChatAction.DismissSheet) },
                )
            } else {
                LaunchedEffect(sheet) { onAction(ChatAction.DismissSheet) }
            }
        }
        ChatSheet.RelayWindow -> RelayWindowSheet(onDismiss = { onAction(ChatAction.DismissSheet) })
        null -> Unit
    }
}

@Composable
private fun MessageList(
    state: ChatUiState,
    peerName: String,
    speaker: String,
    nowMillis: Long,
    listState: LazyListState,
    onAction: (ChatAction) -> Unit,
    onOpenSafety: () -> Unit,
) {
    val unseen = rememberAutoScroll(state.items, listState)
    val scope = rememberCoroutineScope()
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
        ) {
            if (state.items.isEmpty()) {
                item(key = "empty") { EmptyHint(peerName) }
            }
            items(state.items, key = { it.key }, contentType = { if (it is ChatItem.DayHeader) 0 else 1 }) { item ->
                when (item) {
                    is ChatItem.DayHeader -> DayHeader(dayMillis = item.dayMillis, nowMillis = nowMillis)
                    is ChatItem.Bubble -> ChatBubble(
                        bubble = item,
                        peerName = speaker,
                        nowMillis = nowMillis,
                        onInfo = { onAction(ChatAction.OpenInfo(item.key)) },
                        onCopy = { onAction(ChatAction.Copy(item.key)) },
                        onRetry = { onAction(ChatAction.Retry(item.key)) },
                    )
                }
            }
            state.security?.let { security ->
                // Last item = top of a reversed list: the first thing above the conversation.
                item(key = "security-banner") {
                    SecurityBanner(
                        security = security,
                        peerName = peerName,
                        shortFingerprint = state.peer.shortFingerprint ?: state.peer.title.takeIf { state.peer.titleIsFingerprint },
                        collapsed = state.bannerCollapsed,
                        onToggle = { onAction(ChatAction.ToggleSecurityBanner) },
                        onOpenSafety = onOpenSafety,
                    )
                }
            }
        }
        if (unseen.value > 0) {
            val count = unseen.value
            val jump = stringResource(R.string.chat_jump_to_newest)
            val label = pluralStringResource(R.plurals.chat_new_messages, count, count)
            Surface(
                onClick = {
                    unseen.value = 0
                    scope.launch { listState.scrollToItem(0) }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "$label. $jump" },
                shape = RoundedCornerShape(percent = 50),
                color = NexaTheme.colors.surfaceOverlay,
                contentColor = NexaTheme.colors.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NexaIcon(NexaIcons.ExpandMore, contentDescription = null, size = 18.dp)
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/** Mutable count of unseen incoming messages; see [rememberAutoScroll]. */
private class UnseenCount(initial: Int) {
    var value by mutableIntStateOf(initial)
}

/**
 * Auto-scrolls to the newest message only when the list was already at the bottom, or when the
 * newest message is your own. Otherwise counts unseen incoming messages for the "N new" pill.
 */
@Composable
private fun rememberAutoScroll(items: List<ChatItem>, listState: LazyListState): UnseenCount {
    val reduced = NexaTheme.motion.reduced
    val unseen = remember { UnseenCount(0) }
    var lastNewest by remember { mutableStateOf<String?>(null) }
    val currentItems by rememberUpdatedState(items)
    val newestKey = items.firstOrNull()?.key
    LaunchedEffect(newestKey) {
        val previous = lastNewest
        lastNewest = newestKey
        if (previous == null || newestKey == null) return@LaunchedEffect
        val list = currentItems
        val inserted = list.indexOfFirst { it.key == previous }
        if (inserted <= 0) return@LaunchedEffect
        val newest = list.first()
        val mine = newest is ChatItem.Bubble && newest.outgoing
        if (mine || listState.firstVisibleItemIndex <= inserted) {
            unseen.value = 0
            if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        } else {
            unseen.value += list.take(inserted).count { it is ChatItem.Bubble && !it.outgoing }
        }
    }
    val atBottom by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    LaunchedEffect(atBottom) { if (atBottom) unseen.value = 0 }
    return unseen
}

@Composable
private fun EmptyHint(peerName: String) {
    EmptyState(
        icon = NexaIcons.Forum,
        title = stringResource(R.string.chat_empty_title),
        body = stringResource(R.string.chat_empty_body, peerName),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Loading() {
    val label = stringResource(R.string.chat_loading)
    val color = NexaTheme.colors.primary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (NexaTheme.motion.reduced) {
            CircularProgressIndicator(progress = { 0.75f }, modifier = Modifier.size(32.dp), color = color, trackColor = Color.Transparent)
        } else {
            CircularProgressIndicator(modifier = Modifier.size(32.dp), color = color)
        }
    }
}

@Composable
private fun LoadError(onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            icon = NexaIcons.Error,
            title = stringResource(R.string.chat_error_title),
            body = stringResource(R.string.chat_error_body),
            action = {
                NexaButton(
                    text = stringResource(R.string.chat_error_retry),
                    onClick = onRetry,
                    variant = NexaButtonVariant.Secondary,
                    leadingIcon = NexaIcons.Refresh,
                )
            },
        )
    }
}
