// GhostOnboardingScreen - Stateless Ghost setup: Intro, Creating, Ready and Error steps.
package com.asylo.nexa.feature.onboarding.ghost

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.FingerprintForm
import com.asylo.nexa.core.designsystem.component.FingerprintText
import com.asylo.nexa.core.designsystem.component.FingerprintUi
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Ghost setup (blueprint 5.3). Callers wrap it in `NexaTheme(NexaIdentityMode.Ghost)`, so the
 * accent is violet. The top bar's Back is hidden while Creating and on Ready. System Back is
 * ignored while Creating; on Ready the user is already signed in, so it calls [onEnter].
 */
@Composable
fun GhostOnboardingScreen(
    state: GhostSetupUiState,
    onAction: (GhostSetupAction) -> Unit,
    onUseStandard: () -> Unit,
    onEnter: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    val canGoBack = state !is GhostSetupUiState.Creating && state !is GhostSetupUiState.Ready
    BackHandler(enabled = !canGoBack) {
        if (state is GhostSetupUiState.Ready) onEnter()
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            NexaTopBar(
                title = stringResource(R.string.ghost_setup_title),
                navigation = if (canGoBack) NexaTopBarNavigation.Back else NexaTopBarNavigation.None,
                onNavigate = onBack,
            )
        },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.spaceXl, vertical = dimens.spaceS),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val content = Modifier.widthIn(max = 480.dp).fillMaxWidth()
            when (state) {
                GhostSetupUiState.Loading -> Unit
                is GhostSetupUiState.Intro -> GhostIntroContent(
                    state = state,
                    onAction = onAction,
                    onUseStandard = onUseStandard,
                    modifier = content,
                )
                GhostSetupUiState.Creating -> CreatingContent(modifier = content)
                is GhostSetupUiState.Ready -> ReadyContent(state = state, onEnter = onEnter, modifier = content)
                is GhostSetupUiState.Error -> ErrorContent(
                    reason = state.reason,
                    onTryAgain = { onAction(GhostSetupAction.TryAgain) },
                    onUseStandard = onUseStandard,
                    modifier = content,
                )
            }
        }
    }
    if (state is GhostSetupUiState.Intro && state.confirmStartNew) {
        NexaConfirmDialog(
            title = stringResource(R.string.ghost_setup_start_new_title),
            body = stringResource(R.string.ghost_setup_start_new_body),
            confirmLabel = stringResource(R.string.ghost_setup_start_new_confirm),
            dismissLabel = stringResource(R.string.common_cancel),
            onConfirm = { onAction(GhostSetupAction.ConfirmStartNew) },
            onDismiss = { onAction(GhostSetupAction.DismissStartNew) },
            destructive = true,
            icon = NexaIcons.Warning,
        )
    }
}

/** Static ring when Reduce motion is on (an infinite wave would also stall UI tests). */
@Composable
private fun CreatingContent(modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    Column(
        modifier = modifier.heightIn(min = 320.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceXl, Alignment.CenterVertically),
    ) {
        if (NexaTheme.motion.reduced) {
            // The static ring stands in for the animation: announce "busy", never a fake 75 %.
            Box(
                modifier = Modifier
                    .testTag(GHOST_CREATING_PROGRESS_TAG)
                    .clearAndSetSemantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
            ) {
                CircularWavyProgressIndicator(
                    progress = { STATIC_PROGRESS },
                    modifier = Modifier.size(72.dp),
                    color = colors.accent,
                    trackColor = colors.outlineVariant,
                    amplitude = { 0f },
                    waveSpeed = 0.dp,
                )
            }
        } else {
            CircularWavyProgressIndicator(
                modifier = Modifier.size(72.dp),
                color = colors.accent,
                trackColor = colors.outlineVariant,
            )
        }
        Text(
            text = stringResource(R.string.ghost_setup_creating),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReadyContent(state: GhostSetupUiState.Ready, onEnter: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceL)) {
        Box(modifier = Modifier.fillMaxWidth().padding(top = NexaTheme.dimens.spaceXl), contentAlignment = Alignment.Center) {
            NexaIcon(icon = NexaIcons.VisibilityOff, contentDescription = null, tint = colors.accent, size = 56.dp)
        }
        Text(
            text = stringResource(R.string.ghost_setup_ready_title),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        NexaCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.ghost_setup_ready_fingerprint),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceMuted,
            )
            val fingerprint = state.fingerprint
            if (fingerprint != null) {
                FingerprintText(fp = fingerprint, form = FingerprintForm.Short, modifier = Modifier.padding(top = 4.dp))
            } else {
                Text(
                    text = stringResource(R.string.ghost_setup_ready_no_key),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                )
                // Sign-in only logs a failed key set-up (blueprint 5.2 "key init failure"); here the
                // missing key is visible, so say what it means.
                Text(
                    text = stringResource(R.string.ghost_setup_ready_keys_failed),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                )
            }
            Text(
                text = stringResource(R.string.ghost_setup_ready_handle, state.handle),
                modifier = Modifier.padding(top = NexaTheme.dimens.spaceM),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
        }
        NexaButton(
            text = stringResource(R.string.ghost_setup_enter),
            onClick = onEnter,
            modifier = Modifier.fillMaxWidth(),
            containerColorOverride = colors.accent,
        )
    }
}

@Composable
private fun ErrorContent(
    reason: GhostSetupError,
    onTryAgain: () -> Unit,
    onUseStandard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceL)) {
        NexaCard(modifier = Modifier.fillMaxWidth().padding(top = NexaTheme.dimens.spaceL), critical = true) {
            NexaIcon(icon = NexaIcons.Error, contentDescription = null, tint = colors.errorText)
            Text(
                text = stringResource(R.string.ghost_setup_error_title),
                modifier = Modifier
                    .padding(top = NexaTheme.dimens.spaceS)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(
                    when (reason) {
                        GhostSetupError.SecureStorageUnavailable -> R.string.ghost_setup_error_storage
                        GhostSetupError.RegistrationFailed -> R.string.ghost_setup_error_failed
                    },
                ),
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
        }
        NexaButton(
            text = stringResource(R.string.ghost_setup_try_again),
            onClick = onTryAgain,
            modifier = Modifier.fillMaxWidth(),
            containerColorOverride = colors.accent,
        )
        NexaButton(
            text = stringResource(R.string.ghost_setup_error_use_standard),
            onClick = onUseStandard,
            modifier = Modifier.fillMaxWidth(),
            variant = NexaButtonVariant.Secondary,
        )
    }
}

private const val STATIC_PROGRESS = 0.75f

/** Test tag of the static (reduced-motion) progress ring on the Creating step. */
internal const val GHOST_CREATING_PROGRESS_TAG = "ghost_creating_progress"

@NexaPreviews
@Composable
private fun GhostOnboardingIntroPreview() {
    NexaTheme(NexaIdentityMode.Ghost, reducedMotion = true) {
        GhostOnboardingScreen(
            state = GhostSetupUiState.Intro(acknowledged = true),
            onAction = {},
            onUseStandard = {},
            onEnter = {},
            onBack = {},
        )
    }
}

@NexaPreviews
@Composable
private fun GhostOnboardingReadyPreview() {
    NexaTheme(NexaIdentityMode.Ghost, reducedMotion = true) {
        GhostOnboardingScreen(
            state = GhostSetupUiState.Ready(
                fingerprint = FingerprintUi("A1B2C3D4E5F607187F3A91C20BD4E8155A0C33D1B8E04F7A2C6D91E0B3A85F44"),
                handle = "ghost-7c2a9c0d1e",
            ),
            onAction = {},
            onUseStandard = {},
            onEnter = {},
            onBack = {},
        )
    }
}
