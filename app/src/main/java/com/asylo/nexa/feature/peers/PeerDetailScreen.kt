// PeerDetailScreen - Stateless contact detail screen (blueprint 5.7).
package com.asylo.nexa.feature.peers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Test tag of the scrolling content column. */
const val PEER_DETAIL_CONTENT_TAG = "peer_detail_content"

/**
 * Contact detail. [nowMillis] drives the relative "last seen" / "keys exchanged" labels.
 * Navigation and clipboard work is passed in as lambdas; trust changes go through [onAction].
 */
@Composable
fun PeerDetailScreen(
    state: PeerDetailUiState,
    snackbarHostState: SnackbarHostState,
    nowMillis: Long,
    onAction: (PeerDetailAction) -> Unit,
    onBack: () -> Unit,
    onMessage: () -> Unit,
    onVerify: () -> Unit,
    onOpenSafety: () -> Unit,
    onCopyDeviceId: () -> Unit,
    onCopied: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(NexaTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            NexaTopBar(
                title = stringResource(R.string.peer_detail_title),
                onNavigate = onBack,
                actions = {
                    if (state is PeerDetailUiState.Content) {
                        PeerOverflowMenu(
                            connected = state.isConnected,
                            onCopyDeviceId = onCopyDeviceId,
                            onDisconnect = { onAction(PeerDetailAction.Disconnect) },
                        )
                    }
                },
            )
            when (state) {
                PeerDetailUiState.Loading -> Unit
                PeerDetailUiState.NotFound -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = NexaIcons.GppMaybe,
                        title = stringResource(R.string.peer_detail_not_found_title),
                        body = stringResource(R.string.peer_detail_not_found_body),
                    )
                }
                is PeerDetailUiState.Content -> PeerDetailContent(
                    state = state,
                    nowMillis = nowMillis,
                    onAction = onAction,
                    onMessage = onMessage,
                    onVerify = onVerify,
                    onOpenSafety = onOpenSafety,
                    onCopied = onCopied,
                )
            }
        }
        NexaSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
    if (state is PeerDetailUiState.Content) PeerDetailDialogs(state.dialog, onAction)
}

@Composable
private fun PeerDetailContent(
    state: PeerDetailUiState.Content,
    nowMillis: Long,
    onAction: (PeerDetailAction) -> Unit,
    onMessage: () -> Unit,
    onVerify: () -> Unit,
    onOpenSafety: () -> Unit,
    onCopied: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .testTag(PEER_DETAIL_CONTENT_TAG)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PeerHeader(state = state, nowMillis = nowMillis, onCopied = onCopied)
        if (state.keyChanged) KeyChangedBanner(canVerify = state.hasKey, onVerify = onVerify)
        PeerPrimaryActions(hasKey = state.hasKey, onMessage = onMessage, onVerify = onVerify)
        PeerSecurityCard(security = state.security, hasKey = state.hasKey, onOpenSafety = onOpenSafety)
        PeerDetailsCard(state = state, nowMillis = nowMillis, onCopied = onCopied)
        PeerTrustActions(trust = state.trust, busy = state.busy, onAction = onAction)
    }
}

@Composable
private fun PeerOverflowMenu(connected: Boolean, onCopyDeviceId: () -> Unit, onDisconnect: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            NexaIcon(NexaIcons.MoreVert, stringResource(R.string.common_more))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = NexaTheme.colors.surfaceOverlay,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.peer_detail_copy_device_id)) },
                onClick = {
                    expanded = false
                    onCopyDeviceId()
                },
                leadingIcon = { NexaIcon(NexaIcons.ContentCopy, contentDescription = null) },
            )
            if (connected) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.peer_detail_disconnect)) },
                    onClick = {
                        expanded = false
                        onDisconnect()
                    },
                    leadingIcon = { NexaIcon(NexaIcons.Close, contentDescription = null) },
                )
            }
        }
    }
}

@Composable
private fun PeerDetailDialogs(dialog: PeerDetailDialog?, onAction: (PeerDetailAction) -> Unit) {
    val dismiss = { onAction(PeerDetailAction.DismissDialog) }
    when (dialog) {
        null -> Unit
        PeerDetailDialog.ConfirmBlock -> NexaConfirmDialog(
            title = stringResource(R.string.peer_detail_block_title),
            body = stringResource(R.string.peer_detail_block_body),
            confirmLabel = stringResource(R.string.peer_detail_block_confirm),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = { onAction(PeerDetailAction.ConfirmBlock) },
            onDismiss = dismiss,
            destructive = true,
            icon = NexaIcons.Block,
        )
        PeerDetailDialog.ConfirmRemoveTrust -> NexaConfirmDialog(
            title = stringResource(R.string.peer_detail_remove_trust_title),
            body = stringResource(R.string.peer_detail_remove_trust_body),
            confirmLabel = stringResource(R.string.peer_detail_remove_trust),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = { onAction(PeerDetailAction.ConfirmRemoveTrust) },
            onDismiss = dismiss,
            destructive = true,
            icon = NexaIcons.GppMaybe,
        )
    }
}

internal val PreviewPeerFingerprint =
    FingerprintUi("A1B2C3D4E5F607187F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F44")

internal fun previewPeerContent(trust: TrustLevel = TrustLevel.Trusted) = PeerDetailUiState.Content(
    deviceId = "3f2a91c0-1b2c-4d5e-8f90-a1b2c3d4e5f6",
    title = PeerTitleUi.Name("Thandi"),
    isGhostPeer = false,
    fingerprint = PreviewPeerFingerprint,
    avatarKeyHex = PreviewPeerFingerprint.hex,
    trust = trust,
    presence = PeerPresenceUi.Connected,
    lastSeenAt = PREVIEW_NOW - 3 * 60_000L,
    keysExchangedAt = PREVIEW_NOW - 2 * 3_600_000L,
    keyChanged = trust == TrustLevel.Unverified,
    security = PeerSecurityUi.Encrypted,
)

internal const val PREVIEW_NOW = 1_750_000_000_000L

@NexaPreviews
@Composable
private fun PeerDetailScreenPreview() {
    NexaPreviewMatrix {
        PeerDetailScreen(
            state = previewPeerContent(),
            snackbarHostState = remember { SnackbarHostState() },
            nowMillis = PREVIEW_NOW,
            onAction = {},
            onBack = {},
            onMessage = {},
            onVerify = {},
            onOpenSafety = {},
            onCopyDeviceId = {},
            onCopied = {},
        )
    }
}
