// FindDeviceScreen - Stateless "find this device": blocked, connecting, and the NotFound sheet.
package com.asylo.nexa.feature.identity.finddevice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

@Composable
fun FindDeviceScreen(
    state: FindDeviceUiState,
    onAction: (FindDeviceAction) -> Unit,
    onOpenNearby: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = NexaTheme.colors
    val deviceLabel = stringResource(R.string.identity_find_device_label, state.deviceIdPrefix)
    Scaffold(
        modifier = modifier,
        topBar = {
            NexaTopBar(
                title = stringResource(R.string.identity_find_title),
                subtitle = deviceLabel,
                subtitleMono = true,
                onNavigate = { onAction(FindDeviceAction.Cancel) },
            )
        },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DeviceHeader(state.deviceIdPrefix, deviceLabel)
            when (state.phase) {
                FindPhase.Checking, FindPhase.Connecting -> Searching(onCancel = { onAction(FindDeviceAction.Cancel) })
                FindPhase.Blocked -> Blocked(state.busy, onAction)
                FindPhase.NotFound -> NotFound(onAction)
            }
        }
    }
    if (state.phase == FindPhase.NotFound && state.sheetVisible) {
        NotFoundSheet(state, onAction, onOpenNearby)
    }
}

@Composable
private fun DeviceHeader(prefix: String, label: String) {
    val colors = NexaTheme.colors
    PeerAvatar(seed = null, size = NexaTheme.dimens.avatarLarge, initials = prefix.take(2))
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = NexaTheme.textStyles.mono, color = colors.onSurface)
        Text(
            text = stringResource(R.string.identity_find_device_note),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Searching(onCancel: () -> Unit) {
    val colors = NexaTheme.colors
    if (!NexaTheme.motion.reduced) {
        LinearWavyProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = colors.primary,
            trackColor = colors.outlineVariant,
        )
    }
    Text(
        text = stringResource(R.string.identity_find_searching),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onSurface,
        textAlign = TextAlign.Center,
    )
    NexaButton(
        text = stringResource(R.string.common_cancel),
        onClick = onCancel,
        variant = NexaButtonVariant.Secondary,
    )
}

@Composable
private fun Blocked(busy: Boolean, onAction: (FindDeviceAction) -> Unit) {
    EmptyState(
        icon = NexaIcons.Block,
        title = stringResource(R.string.identity_find_blocked_title),
        body = stringResource(R.string.identity_find_blocked_body),
        action = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NexaButton(
                    text = stringResource(R.string.identity_find_unblock),
                    onClick = { onAction(FindDeviceAction.Unblock) },
                    loading = busy,
                )
                NexaButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = { onAction(FindDeviceAction.Cancel) },
                    variant = NexaButtonVariant.Text,
                )
            }
        },
    )
}

@Composable
private fun NotFound(onAction: (FindDeviceAction) -> Unit) {
    EmptyState(
        icon = NexaIcons.Radar,
        title = stringResource(R.string.identity_find_not_found_title),
        body = stringResource(R.string.identity_find_not_found_short),
        action = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NexaButton(
                    text = stringResource(R.string.identity_find_try_again),
                    onClick = { onAction(FindDeviceAction.Retry) },
                )
                NexaButton(
                    text = stringResource(R.string.identity_find_options),
                    onClick = { onAction(FindDeviceAction.ShowOptions) },
                    variant = NexaButtonVariant.Text,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotFoundSheet(state: FindDeviceUiState, onAction: (FindDeviceAction) -> Unit, onOpenNearby: () -> Unit) {
    val colors = NexaTheme.colors
    NexaModalBottomSheet(onDismissRequest = { onAction(FindDeviceAction.DismissSheet) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.identity_find_not_found_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.identity_find_not_found_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            NexaButton(
                text = stringResource(R.string.identity_find_open_nearby),
                onClick = onOpenNearby,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = NexaIcons.Radar,
            )
            MessageAnyway(state, onAction)
        }
    }
}

@Composable
private fun MessageAnyway(state: FindDeviceUiState, onAction: (FindDeviceAction) -> Unit) {
    val colors = NexaTheme.colors
    NexaButton(
        text = stringResource(
            if (state.knownPeer) R.string.identity_find_message_anyway else R.string.identity_find_save_anyway,
        ),
        onClick = { onAction(FindDeviceAction.MessageAnyway) },
        modifier = Modifier.fillMaxWidth(),
        variant = NexaButtonVariant.Secondary,
        enabled = state.canMessageAnyway,
        loading = state.busy,
    )
    // Open mode sends unencrypted to whoever claims this ID, known peer or not, so the warning
    // always shows there. Trusted-only explains why a new device can't be saved; a known peer's
    // chat applies the Trusted-only rules itself.
    val note = when {
        !state.trustedOnly -> R.string.identity_find_save_warning
        !state.canMessageAnyway -> R.string.identity_find_save_disabled_trusted
        else -> null
    }
    if (note != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NexaIcon(
                icon = if (!state.trustedOnly) NexaIcons.Warning else NexaIcons.Info,
                contentDescription = null,
                tint = colors.onSurfaceMuted,
                size = 20.dp,
            )
            Text(
                text = stringResource(note),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
        }
    }
}

@NexaPreviews
@Composable
private fun FindDeviceConnectingPreview() {
    NexaTheme(reducedMotion = true) {
        FindDeviceScreen(
            state = FindDeviceUiState(deviceIdPrefix = "3F2A 91C0", phase = FindPhase.Connecting),
            onAction = {},
            onOpenNearby = {},
        )
    }
}

@NexaPreviews
@Composable
private fun FindDeviceBlockedPreview() {
    NexaTheme(reducedMotion = true) {
        FindDeviceScreen(
            state = FindDeviceUiState(deviceIdPrefix = "3F2A 91C0", phase = FindPhase.Blocked, knownPeer = true),
            onAction = {},
            onOpenNearby = {},
        )
    }
}
