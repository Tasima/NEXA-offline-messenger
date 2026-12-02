// ScannerRoute - Entry point of the in-app QR scanner (no GlobalStatusBar).
package com.asylo.nexa.feature.identity.scanner

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.core.permissions.PermissionGate
import com.asylo.nexa.core.permissions.PermissionGroup
import com.asylo.nexa.core.permissions.PermissionStatus
import com.asylo.nexa.core.permissions.rememberPermissionState
import com.asylo.nexa.core.ui.ObserveAsEvents
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * QR scanner (blueprint 5.11; [ScannerScreen]). Full-bleed: the shell hides the status bar.
 *
 * - [X] "Scan a NEXA code" [torch] on a top scrim; Primary viewfinder brackets; outside Black
 *   60%; "Point at the QR code on their phone" (polite live region).
 * - [QrCameraPreview]: zxing `DecoratedBarcodeView`, QR only, single decode, resume/pause with the
 *   lifecycle, no beep, haptic tick on a hit, no frames persisted, result never logged; torch only
 *   with FEATURE_CAMERA_FLASH.
 * - Camera gate: Allow / Open settings / NoCamera ("Ask them to scan your code" [Show my code]).
 *   The preview itself also sits inside [PermissionGate], so the camera never opens without access.
 * - Results: not a NEXA code -> message, re-armed after 2s; own ID -> "That's your own code";
 *   otherwise [onDeviceScanned] (the shell replaces the scanner with FindDevice for Connect, or
 *   returns the result to VerifyPeer).
 *
 * @param forVerification true when scanning to check a peer's device ID (Verify purpose). Only the
 *   hint changes; the shell routes the result.
 * @param onBack closes the scanner (the camera is released on dispose).
 */
@Composable
fun ScannerRoute(
    forVerification: Boolean,
    onDeviceScanned: (deviceId: String) -> Unit,
    onBack: () -> Unit,
    onShowMyCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val viewModel: ScannerViewModel = viewModel(
        factory = viewModelFactory { initializer { ScannerViewModel(features.deviceIdProvider) } },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permission = rememberPermissionState(PermissionGroup.Camera, features.uiPreferencesRepository)
    val packageManager = context.packageManager
    val hasCamera = remember(packageManager) { packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val hasFlash = remember(packageManager) { packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
    val access = cameraAccessOf(hasCamera, permission.status)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ScannerEvent.DeviceScanned -> {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onDeviceScanned(event.deviceId)
            }
        }
    }

    ScannerScreen(
        state = state,
        access = access,
        torchAvailable = hasFlash,
        onAction = viewModel::onAction,
        onClose = onBack,
        onAllowCamera = permission::request,
        onOpenSettings = permission::openAppSettings,
        onShowMyCode = onShowMyCode,
        modifier = modifier,
        forVerification = forVerification,
        cameraPreview = {
            PermissionGate(state = permission, denied = {}) {
                QrCameraPreview(
                    armed = state.armed,
                    torchOn = state.torchOn,
                    onDecoded = { raw -> viewModel.onAction(ScannerAction.Decoded(raw)) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
    )
}

/** Hardware first: no camera means no permission prompt at all. Pure. */
internal fun cameraAccessOf(hasCamera: Boolean, status: PermissionStatus): CameraAccess = when {
    !hasCamera -> CameraAccess.NoCamera
    status == PermissionStatus.Granted -> CameraAccess.Granted
    status == PermissionStatus.NotRequested -> CameraAccess.NotRequested
    status == PermissionStatus.Denied -> CameraAccess.Denied
    else -> CameraAccess.PermanentlyDenied
}
