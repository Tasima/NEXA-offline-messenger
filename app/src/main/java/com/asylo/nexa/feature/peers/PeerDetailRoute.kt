// PeerDetailRoute - Entry point of a contact's detail and trust screen.
package com.asylo.nexa.feature.peers

import android.os.Build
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
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.R
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.core.ui.rememberNow
import com.asylo.nexa.core.ui.rememberSensitiveClipboard
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.launch

/**
 * Contact details for [peerId] ([PeerDetailScreen]): identicon, name and Short
 * fingerprint, presence + trust, the key-changed banner, Message / Verify, the security card,
 * details, and Remove trust / Block / Unblock through `NetworkingRepository.setPeerVisibility`
 * (which refuses TRUSTED: only Verify trusts a key). [Verify] dispatches [PeerDetailAction.VerifyOpened] before
 * [onVerify], and every resume dispatches [PeerDetailAction.ScreenResumed], so "<name> is trusted"
 * shows here only for a Verify opened from here.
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
    val features = LocalFeatureDependencies.current
    val viewModel: PeerDetailViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                PeerDetailViewModel(
                    peerId = peerId,
                    networking = features.networkingRepository,
                    peers = features.peerRepository,
                    identity = features.identityRepository,
                    settings = features.settingsRepository,
                    session = features.sessionRepository,
                    mesh = features.meshController,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by rememberNow()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is PeerDetailEvent.ShowMessage ->
                scope.launch { snackbarHostState.showSnackbar(event.text.asString(context)) }
        }
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(PeerDetailAction.ScreenResumed)
        onPauseOrDispose { }
    }

    val clipboard = rememberSensitiveClipboard()
    val clipLabel = stringResource(R.string.peer_detail_device_id_clip_label)
    val copiedText = stringResource(R.string.peer_detail_copied)
    val confirmCopy: () -> Unit = {
        // Android 13+ confirms clipboard writes itself; avoid a duplicate message there.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            scope.launch { snackbarHostState.showSnackbar(copiedText) }
        }
    }

    PeerDetailScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        nowMillis = now,
        onAction = viewModel::onAction,
        onBack = onBack,
        onMessage = { onOpenChat(peerId) },
        onVerify = {
            viewModel.onAction(PeerDetailAction.VerifyOpened)
            onVerify()
        },
        onOpenSafety = onOpenSafety,
        onCopyDeviceId = {
            clipboard.copy(clipLabel, peerId)
            confirmCopy()
        },
        onCopied = confirmCopy,
        modifier = modifier,
    )
}
