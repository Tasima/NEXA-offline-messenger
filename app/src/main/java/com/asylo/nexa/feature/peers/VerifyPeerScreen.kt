// VerifyPeerScreen - Stateless side-by-side code comparison (blueprint 5.8).
package com.asylo.nexa.feature.peers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NotAvailableBanner
import com.asylo.nexa.core.designsystem.component.TrustChip
import com.asylo.nexa.core.designsystem.component.TrustLevel
import com.asylo.nexa.core.designsystem.component.fingerprintGroups
import com.asylo.nexa.core.designsystem.component.fingerprintSpoken
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

@Composable
fun VerifyPeerScreen(
    state: VerifyPeerUiState,
    snackbarHostState: SnackbarHostState,
    onAction: (VerifyPeerAction) -> Unit,
    onBack: () -> Unit,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(NexaTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            NexaTopBar(
                title = if (state is VerifyPeerUiState.Content) {
                    stringResource(R.string.verify_title, state.peerTitle.text())
                } else {
                    stringResource(R.string.verify_title_generic)
                },
                onNavigate = onBack,
            )
            when (state) {
                VerifyPeerUiState.Loading -> Unit
                VerifyPeerUiState.NotFound -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = NexaIcons.GppMaybe,
                        title = stringResource(R.string.peer_detail_not_found_title),
                        body = stringResource(R.string.peer_detail_not_found_body),
                    )
                }
                is VerifyPeerUiState.Content -> VerifyContent(state, onAction, onScanQr)
            }
        }
        NexaSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        )
    }
    if (state is VerifyPeerUiState.Content && state.showMismatchDialog) {
        NexaConfirmDialog(
            title = stringResource(R.string.verify_mismatch_title),
            body = stringResource(R.string.verify_mismatch_body),
            confirmLabel = stringResource(R.string.verify_mismatch_block),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = { onAction(VerifyPeerAction.ConfirmBlock) },
            onDismiss = { onAction(VerifyPeerAction.DismissDialog) },
            destructive = true,
            icon = NexaIcons.Block,
        )
    }
}

@Composable
private fun VerifyContent(
    state: VerifyPeerUiState.Content,
    onAction: (VerifyPeerAction) -> Unit,
    onScanQr: () -> Unit,
) {
    val colors = NexaTheme.colors
    var showFull by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.verify_intro), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        TrustChip(level = state.trust)
        val theirs = state.theirCode
        if (theirs == null) {
            NotAvailableBanner(
                title = stringResource(R.string.verify_no_key_title),
                body = stringResource(R.string.verify_no_key_body),
                icon = NexaIcons.Key,
            )
        } else {
            CodeCard(
                label = stringResource(R.string.verify_their_code),
                code = theirs,
                form = if (showFull) FingerprintForm.Full else FingerprintForm.Verify,
                container = colors.surfaceElevated,
            ) {
                NexaButton(
                    text = stringResource(if (showFull) R.string.verify_show_short else R.string.verify_show_full),
                    onClick = { showFull = !showFull },
                    variant = NexaButtonVariant.Text,
                )
            }
        }
        val yours = state.yourCode
        if (yours != null) {
            CodeCard(
                label = stringResource(R.string.verify_your_code),
                code = yours,
                form = if (showFull) FingerprintForm.Full else FingerprintForm.Verify,
                container = colors.surface,
            ) {
                Text(stringResource(R.string.verify_your_code_hint), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
            }
        } else {
            Text(stringResource(R.string.verify_your_key_missing), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NexaButton(
                text = stringResource(R.string.verify_codes_match),
                onClick = { onAction(VerifyPeerAction.CodesMatch) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.hasKey,
                loading = state.busy,
                leadingIcon = NexaIcons.VerifiedUser,
            )
            NexaButton(
                text = stringResource(R.string.verify_codes_dont_match),
                onClick = { onAction(VerifyPeerAction.CodesDontMatch) },
                modifier = Modifier.fillMaxWidth(),
                variant = NexaButtonVariant.Secondary,
                enabled = state.hasKey && !state.busy,
            )
        }
        QrCheckResult(state.qrCheck)
        Column {
            NexaButton(
                text = stringResource(R.string.verify_check_qr),
                onClick = onScanQr,
                variant = NexaButtonVariant.Text,
                leadingIcon = NexaIcons.QrCodeScanner,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NexaIcon(NexaIcons.Info, contentDescription = null, tint = colors.onSurfaceMuted, size = 16.dp)
                Text(stringResource(R.string.verify_qr_hint), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
            }
        }
    }
}

@Composable
private fun CodeCard(
    label: String,
    code: FingerprintUi,
    form: FingerprintForm,
    container: Color,
    footer: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(container)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = NexaTheme.colors.onSurface,
        )
        VerifyCodeGroups(code = code, form = form)
        footer()
    }
}

/** Monospace groups, each its own accessibility node: "Group 1 of 8: 7 F 3 A". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VerifyCodeGroups(code: FingerprintUi, form: FingerprintForm, modifier: Modifier = Modifier) {
    val groups = fingerprintGroups(code.hex, form)
    val style = if (form == FingerprintForm.Full) NexaTheme.textStyles.mono else NexaTheme.textStyles.monoVerify
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = GROUPS_PER_ROW,
    ) {
        groups.forEachIndexed { index, group ->
            val spoken = stringResource(R.string.verify_group_spoken, index + 1, groups.size, fingerprintSpoken(listOf(group)))
            Text(
                text = group,
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                style = style,
                color = NexaTheme.colors.onSurface,
            )
        }
    }
}

private const val GROUPS_PER_ROW = 4

/** Neutral for a match (no check glyph, no Success colour); an ErrorContainer note otherwise. */
@Composable
private fun QrCheckResult(check: QrCheck) {
    if (check == QrCheck.None) return
    val colors = NexaTheme.colors
    val same = check == QrCheck.SameDevice
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (same) {
                    Modifier.border(1.dp, colors.outlineVariant, shape)
                } else {
                    Modifier.background(colors.errorContainer)
                },
            )
            .padding(16.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val tint = if (same) colors.onSurfaceMuted else colors.onErrorContainer
        NexaIcon(if (same) NexaIcons.Info else NexaIcons.Warning, contentDescription = null, tint = tint, size = 20.dp)
        Text(
            text = stringResource(if (same) R.string.verify_qr_same_device else R.string.verify_qr_different_device),
            style = MaterialTheme.typography.bodyMedium,
            color = if (same) colors.onSurface else colors.onErrorContainer,
        )
    }
}

@NexaPreviews
@Composable
private fun VerifyPeerScreenPreview() {
    NexaPreviewMatrix {
        VerifyPeerScreen(
            state = VerifyPeerUiState.Content(
                peerTitle = PeerTitleUi.Name("Thandi"),
                trust = TrustLevel.Unverified,
                theirCode = PreviewPeerFingerprint,
                yourCode = FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158"),
                qrCheck = QrCheck.SameDevice,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onAction = {},
            onBack = {},
            onScanQr = {},
        )
    }
}
