// VerifyPeerRoute - Entry point of the in-person fingerprint comparison.
package com.asylo.nexa.feature.peers

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.LocalFeatureDependencies
import kotlinx.coroutines.launch

/**
 * Verify [peerId] by comparing codes (blueprint 5.8; [VerifyPeerScreen]).
 *
 * - Their code (Verify form, 20sp mono, "Show full" for all 64 hex) next to your own code;
 *   each group is read on its own ("group 1 of 8").
 * - [Codes match: trust] -> `setPeerVisibility(TRUSTED)` (clears keyChanged), then [onVerified];
 *   the contact screen below announces "<name> is trusted". If their key changes while the
 *   screen is open, a banner says so and [Codes match] stays off until it is acknowledged.
 * - [Codes don't match] -> a trusted peer loses trust at once (`setPeerVisibility(OPEN)`); then a
 *   dialog offers Block (then [onBack]).
 * - "Check device ID with QR" -> [onScanQr]. When [scannedDeviceId] arrives it is shown as
 *   "Device ID matches. This doesn't check their code." (neutral) or "Different device", then
 *   [onScannedDeviceIdConsumed] is called. A QR only proves the device ID.
 * - No key -> both compare buttons disabled.
 *
 * TODO(P5-merge): when Verify is opened from Chat (composer "Verify & trust") nothing announces
 *  "<name> is trusted" after the pop: only PeerDetail observes the change. Needs a shell-owned
 *  snackbar host (or a Navigator result like ScanResult) that [VerifyPeerEvent.Verified] can post
 *  to before calling [onVerified].
 *
 * @param scannedDeviceId device ID returned by a Verify scan for this peer, or null.
 * @param onScannedDeviceIdConsumed tell the shell the scan result was read.
 * @param onVerified pops back after a successful match.
 */
@Composable
fun VerifyPeerRoute(
    peerId: String,
    scannedDeviceId: String?,
    onScannedDeviceIdConsumed: () -> Unit,
    onBack: () -> Unit,
    onVerified: () -> Unit,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val viewModel: VerifyPeerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                VerifyPeerViewModel(
                    peerId = peerId,
                    networking = features.networkingRepository,
                    peers = features.peerRepository,
                    identity = features.identityRepository,
                    session = features.sessionRepository,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val consumed by rememberUpdatedState(onScannedDeviceIdConsumed)
    LaunchedEffect(scannedDeviceId) {
        if (scannedDeviceId != null) {
            viewModel.onAction(VerifyPeerAction.QrScanned(scannedDeviceId))
            consumed()
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            VerifyPeerEvent.Verified -> onVerified()
            VerifyPeerEvent.Blocked -> onBack()
            is VerifyPeerEvent.ShowMessage ->
                scope.launch { snackbarHostState.showSnackbar(event.text.asString(context)) }
        }
    }

    VerifyPeerScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onBack = onBack,
        onScanQr = onScanQr,
        modifier = modifier,
    )
}
