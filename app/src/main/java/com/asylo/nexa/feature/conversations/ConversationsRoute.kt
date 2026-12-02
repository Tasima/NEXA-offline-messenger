// ConversationsRoute - Entry point of the Chats tab (conversation list + New-chat sheet).
package com.asylo.nexa.feature.conversations

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Chats tab root (blueprint 5.5; `ChatsScreen.kt`). The shell draws the GlobalStatusBar above and
 * the navigation bar below; Back from here exits the app (handled by the shell).
 *
 * P5 builds:
 * - SearchBar (inputField only; query in SavedStateHandle; Back clears a query first) and
 *   All / Connected / Trusted / Blocked FilterChips ("All" excludes BLOCKED).
 * - Mesh banner only when blocking: No access [Allow] -> [onFixPermissions]; Bluetooth & Wi-Fi off
 *   [Turn on] (system settings); Mesh off [Open Nearby] -> [onOpenNearby].
 * - Rows: identicon + presence, title/Short fingerprint, preview ("You: ..."), delivery icon,
 *   timestamp (DateUtils), TrustChip; tap -> [onOpenChat]; "Peer details" custom action and
 *   long-press -> [onOpenPeer]. No unread badge. Exclude self.
 * - ExtendedFAB "New chat" -> New-chat sheet (local state, not a route): Scan a QR code ->
 *   [onOpenScanner]; Nearby devices -> [onOpenNearby]; known contacts -> [onOpenChat];
 *   New group -> [onOpenGroups].
 * - States: loading, empty-all ([Find nearby] [Scan QR]), empty-filter, empty-search, error.
 * - Data: `MessagingRepository.observeConversationSummaries()`, `peerContacts`, `connectivity`,
 *   `SessionRepository.session`, `MeshController.status`; no runBlocking, no N+1 queries.
 */
@Composable
fun ConversationsRoute(
    onOpenChat: (peerId: String) -> Unit,
    onOpenPeer: (peerId: String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenNearby: () -> Unit,
    onOpenGroups: () -> Unit,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_conversations), onBack = null, modifier = modifier)
}
