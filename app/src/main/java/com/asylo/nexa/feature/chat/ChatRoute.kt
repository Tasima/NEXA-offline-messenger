// ChatRoute - Entry point of a one-to-one conversation.
package com.asylo.nexa.feature.chat

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.asylo.nexa.R
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.core.ui.rememberSensitiveClipboard
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.launch

/**
 * Chat with [peerId] (blueprint 5.6). The shell collapses the GlobalStatusBar while the IME is
 * visible; the composer handles `imePadding` + `navigationBarsPadding`.
 *
 * - Header: identicon, name or Short fingerprint, fingerprint · security chip (Open / Encrypted)
 *   · presence; header tap and (i) -> [onOpenPeer].
 * - Security banner (first item, collapsible): Open-mode warning or the Trusted-only note, both
 *   with the incoming-messages disclaimer; [Security settings] -> [onOpenSafety].
 * - Composer gates: not trusted [Verify & trust] -> [onVerifyPeer], [Use Open mode] ->
 *   [onOpenSafety]; no key [Connect now]; blocked [Unblock].
 * - Both Verify paths ([Verify & trust], Message info [Verify]) dispatch
 *   [ChatAction.VerifyOpened] before [onVerifyPeer], so "<name> is trusted" shows here when the
 *   chat is back; [onOpenPeer] does not (PeerDetail announces its own).
 * - Optimistic sends, "Not sent · reason" + Retry, Message info and Relay window sheets.
 * - The draft lives in a saveable `TextFieldState` (route args are passed explicitly; no
 *   SavedStateHandle per entry).
 *
 * @param onBack pops the chat.
 * @param onOpenPeer opens PeerDetail for [peerId].
 * @param onOpenSafety opens Safety (security settings).
 * @param onVerifyPeer opens VerifyPeer for [peerId].
 */
@Composable
fun ChatRoute(
    peerId: String,
    onBack: () -> Unit,
    onOpenPeer: () -> Unit,
    onOpenSafety: () -> Unit,
    onVerifyPeer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val viewModel: ChatViewModel = viewModel(
        key = "chat:$peerId",
        factory = ChatViewModel.factory(peerId, features),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft = rememberTextFieldState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = rememberSensitiveClipboard()
    val clipLabel = stringResource(R.string.chat_copy)
    val copied = stringResource(R.string.chat_copied)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ChatEvent.Snackbar -> scope.launch { snackbarHostState.showSnackbar(event.message.asString(context)) }
            is ChatEvent.RestoreDraft -> if (draft.text.isEmpty()) draft.setTextAndPlaceCursorAtEnd(event.text)
            is ChatEvent.ClearDraftIfEquals -> if (draft.text.toString().trim() == event.text) draft.clearText()
            is ChatEvent.CopyText -> {
                clipboard.copy(clipLabel, event.text)
                scope.launch { snackbarHostState.showSnackbar(copied) }
            }
        }
    }

    // Only Verify opened from here is announced on return; PeerDetail (header, (i)) announces its own.
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(ChatAction.ScreenResumed)
        onPauseOrDispose { }
    }
    val navigation = remember(viewModel, onBack, onOpenPeer, onOpenSafety, onVerifyPeer) {
        ChatNavigation(
            onBack = onBack,
            onOpenPeer = onOpenPeer,
            onOpenSafety = onOpenSafety,
            onVerifyPeer = {
                viewModel.onAction(ChatAction.VerifyOpened)
                onVerifyPeer()
            },
        )
    }
    ChatScreen(
        state = state,
        draft = draft,
        onAction = viewModel::onAction,
        onSend = {
            val text = draft.text.toString()
            if (text.isNotBlank()) {
                draft.clearText()
                viewModel.onAction(ChatAction.Send(text))
                scope.launch { listState.scrollToItem(0) }
            }
        },
        navigation = navigation,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        listState = listState,
    )
}
