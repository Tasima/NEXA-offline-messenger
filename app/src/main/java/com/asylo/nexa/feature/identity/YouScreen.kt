// YouScreen - Stateless You tab: identity card, device fingerprint, own QR code and identity rows.
package com.asylo.nexa.feature.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.FingerprintLayout
import com.asylo.nexa.core.designsystem.component.FingerprintText
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.rememberIdenticonSeed

/** Navigation out of the You tab; the shell decides where each one goes. */
class YouNavigation(
    val onOpenSettings: () -> Unit,
    val onOpenScanner: () -> Unit,
    val onOpenProfileEdit: () -> Unit,
    val onOpenControlPanel: () -> Unit,
    val onOpenSafety: () -> Unit,
    val onOpenGroups: () -> Unit,
    val onOpenAbout: () -> Unit,
)

/** Test tag on the QR image. */
const val YOU_QR_TAG = "you_qr"

@Composable
fun YouScreen(
    state: YouUiState,
    onAction: (YouAction) -> Unit,
    navigation: YouNavigation,
    onFingerprintCopied: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = NexaTheme.colors
    Scaffold(
        modifier = modifier,
        topBar = {
            NexaTopBar(
                title = stringResource(R.string.identity_you_title),
                navigation = NexaTopBarNavigation.None,
                actions = {
                    IconButton(onClick = navigation.onOpenSettings) {
                        NexaIcon(NexaIcons.Settings, stringResource(R.string.identity_you_settings))
                    }
                },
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
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                IdentityCard(state, onAction, onFingerprintCopied)
                QrCard(state, onAction, onScan = navigation.onOpenScanner)
            }
            IdentityRows(showEditProfile = state.isStandard, navigation = navigation)
        }
    }
}

@Composable
private fun IdentityCard(state: YouUiState, onAction: (YouAction) -> Unit, onFingerprintCopied: () -> Unit) {
    val colors = NexaTheme.colors
    val title = if (state.isGhost) stringResource(R.string.identity_you_ghost_title) else state.displayName.orEmpty()
    NexaCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val seed = rememberIdenticonSeed(state.fingerprint?.hex)
            PeerAvatar(
                seed = seed,
                photo = state.avatar,
                size = NexaTheme.dimens.avatarLarge,
                ghost = state.isGhost,
                initials = title.take(1),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
                state.username?.let {
                    Text(
                        text = stringResource(R.string.identity_you_username, it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceMuted,
                    )
                }
                // No chip until an account is known: never a default "Standard".
                if (state.signedIn) IdentityModeChip(isGhost = state.isGhost)
            }
        }
        Text(
            text = stringResource(R.string.identity_you_fp_heading),
            modifier = Modifier
                .padding(top = 16.dp, bottom = 8.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
        )
        DeviceFingerprint(state, onAction, onFingerprintCopied)
    }
}

@Composable
private fun DeviceFingerprint(state: YouUiState, onAction: (YouAction) -> Unit, onFingerprintCopied: () -> Unit) {
    val colors = NexaTheme.colors
    when {
        state.fingerprint != null -> {
            FingerprintText(
                fp = state.fingerprint,
                form = FingerprintForm.Full,
                layout = FingerprintLayout.Grid,
                onCopy = onFingerprintCopied,
            )
            Text(
                text = stringResource(R.string.identity_you_fp_shared),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceMuted,
            )
        }
        state.keyMissing -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.identity_you_key_missing_title),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.identity_you_key_missing_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            NexaButton(
                text = stringResource(R.string.identity_you_set_up_keys),
                onClick = { onAction(YouAction.SetUpKeys) },
                loading = state.settingUpKeys,
                leadingIcon = NexaIcons.Key,
            )
        }
        else -> Text(
            text = stringResource(R.string.common_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
    }
}

@Composable
private fun QrCard(state: YouUiState, onAction: (YouAction) -> Unit, onScan: () -> Unit) {
    val colors = NexaTheme.colors
    NexaCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.identity_you_qr_heading),
            modifier = Modifier
                .padding(bottom = 12.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
        )
        OwnQrCode(qr = state.qr, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (state.qr is QrUi.Error) {
            NexaButton(
                text = stringResource(R.string.identity_you_qr_retry),
                onClick = { onAction(YouAction.RetryQr) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
                variant = NexaButtonVariant.Text,
            )
        }
        Text(
            text = stringResource(R.string.identity_you_qr_body),
            modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
        QrActions(state, onAction, onScan)
    }
}

@Composable
private fun QrActions(state: YouUiState, onAction: (YouAction) -> Unit, onScan: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NexaButton(
            text = stringResource(R.string.identity_you_scan),
            onClick = onScan,
            modifier = Modifier.weight(1f),
            variant = NexaButtonVariant.Secondary,
            leadingIcon = NexaIcons.QrCodeScanner,
        )
        // Ghost never shares its code as a file (nothing is written to the cache).
        if (state.isStandard) {
            NexaButton(
                text = stringResource(R.string.identity_you_share),
                onClick = { onAction(YouAction.Share) },
                modifier = Modifier.weight(1f),
                variant = NexaButtonVariant.Secondary,
                enabled = state.canShare,
                loading = state.isSharing,
                leadingIcon = NexaIcons.Share,
            )
        }
    }
}

@Composable
private fun IdentityRows(showEditProfile: Boolean, navigation: YouNavigation) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        if (showEditProfile) {
            SettingsRow(
                title = stringResource(R.string.identity_you_row_edit_profile),
                icon = NexaIcons.Edit,
                trailing = SettingsTrailing.Chevron,
                onClick = navigation.onOpenProfileEdit,
            )
        }
        SettingsRow(
            title = stringResource(R.string.identity_you_row_control_panel),
            icon = NexaIcons.Hub,
            trailing = SettingsTrailing.Chevron,
            onClick = navigation.onOpenControlPanel,
        )
        SettingsRow(
            title = stringResource(R.string.identity_you_row_safety),
            icon = NexaIcons.Lock,
            trailing = SettingsTrailing.Chevron,
            onClick = navigation.onOpenSafety,
        )
        SettingsRow(
            title = stringResource(R.string.identity_you_row_groups),
            icon = NexaIcons.Group,
            trailing = SettingsTrailing.Chevron,
            onClick = navigation.onOpenGroups,
        )
        SettingsRow(
            title = stringResource(R.string.identity_you_row_about),
            icon = NexaIcons.Info,
            trailing = SettingsTrailing.Chevron,
            onClick = navigation.onOpenAbout,
        )
    }
}

private val PreviewNavigation = YouNavigation({}, {}, {}, {}, {}, {}, {})
private val PreviewFingerprint = FingerprintUi("7F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F4417C2D0E9A6B3F158")

@NexaPreviews
@Composable
private fun YouScreenStandardPreview() {
    NexaTheme(reducedMotion = true) {
        YouScreen(
            state = YouUiState(
                loading = false,
                signedIn = true,
                displayName = "Amara Okafor",
                username = "amara",
                fingerprint = PreviewFingerprint,
                qr = QrUi.Loading,
            ),
            onAction = {},
            navigation = PreviewNavigation,
            onFingerprintCopied = {},
        )
    }
}

@NexaPreviews
@Composable
private fun YouScreenGhostKeyMissingPreview() {
    NexaTheme(identityMode = NexaIdentityMode.Ghost, reducedMotion = true) {
        YouScreen(
            state = YouUiState(loading = false, signedIn = true, isGhost = true, keyMissing = true, qr = QrUi.Error),
            onAction = {},
            navigation = PreviewNavigation,
            onFingerprintCopied = {},
        )
    }
}

