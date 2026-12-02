// ChatRoute - Entry point of a one-to-one conversation.
package com.asylo.nexa.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Chat with [peerId] (blueprint 5.6; `ChatScreen.kt`). The shell collapses the GlobalStatusBar
 * while the IME is visible; the screen handles `imePadding` + `navigationBarsPadding`.
 *
 * P5 builds:
 * - Header: avatar, title (name or Short fingerprint), subtitle fp · security · presence;
 *   (i) and header tap -> [onOpenPeer].
 * - Security banner (first item, collapsible): Open mode warning [Security settings] ->
 *   [onOpenSafety]; Trusted-only encrypted note with the incoming-auth disclaimer.
 * - Composer gate replacing the composer: not trusted [Verify & trust] -> [onVerifyPeer]
 *   [Use Open mode] -> [onOpenSafety]; no key [Connect now] (`ensureActiveConnection`);
 *   blocked [Unblock] (`setPeerVisibility`).
 * - LazyColumn(reverseLayout) keyed by id, day headers, bubbles (outgoing right, PrimaryContainer),
 *   delivery footer (DeliveryStateIcon + TtlIndicator, 48dp tap -> Message info sheet), "new"
 *   pill; optimistic Sending bubble keyed by clientId; failures return the text to the composer.
 * - Sheets (local state): Message info, Relay window (the "1h" chip never cycles). Attach / mic ->
 *   snackbar "Not available yet". Long-press: Copy (sensitive), Retry, Info.
 * - Data: `MessagingRepository.observeConversation/sendText` (appScope), peerContacts,
 *   `identityRepository.getPeerPublicKey`, security mode, connectivity; draft in SavedStateHandle.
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
    RouteStub(title = stringResource(R.string.stub_title_chat), onBack = onBack, modifier = modifier)
}
