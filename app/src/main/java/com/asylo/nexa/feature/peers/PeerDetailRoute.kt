// PeerDetailRoute - Entry point of a contact's detail and trust screen.
package com.asylo.nexa.feature.peers

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Contact details for [peerId] (blueprint 5.7; `PeerDetailScreen.kt`).
 *
 * P5 builds:
 * - Top bar "Contact" with overflow (Copy device ID · Disconnect).
 * - Identicon 64, title + Short fingerprint [copy], PresenceLabel + TrustChip.
 * - Key-changed ErrorContainer banner "Their key changed, so trust was removed. Verify again."
 *   [Verify] -> [onVerify].
 * - [Message] -> [onOpenChat] (the shell pops back to an existing Chat(peerId) if stacked);
 *   [Verify] -> [onVerify] (disabled with "Meet nearby once to exchange keys" when no key).
 * - Security card (Not encrypted / Encrypted for their phone / Can't send until verified /
 *   Blocked) -> [onOpenSafety]; Details (keys exchanged, last seen, full fingerprint Grid).
 * - Remove trust · Block (confirm copy in blueprint 5.7) | Unblock, via
 *   `NetworkingRepository.setPeerVisibility` only (never `markPeerTrusted`).
 * - UiState Loading | NotFound | Content(...).
 */
@Composable
fun PeerDetailRoute(
    peerId: String,
    onBack: () -> Unit,
    onOpenChat: (peerId: String) -> Unit,
    onVerify: () -> Unit,
    onOpenSafety: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_peer_detail), onBack = onBack, modifier = modifier)
}
