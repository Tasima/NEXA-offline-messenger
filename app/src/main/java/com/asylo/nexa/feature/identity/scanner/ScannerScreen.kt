// ScannerScreen - Stateless full-bleed QR scanner: dark scrim, Primary brackets, torch, camera gate.
package com.asylo.nexa.feature.identity.scanner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaPalette
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Share of the shorter side used by the viewfinder; matches zxing's default 10% framing margin. */
private const val VIEWFINDER_FRACTION = 0.8f
private val BracketLength = 32.dp
private val BracketStroke = 4.dp

/**
 * @param forVerification the hint says the scan checks their device ID (VerifyPeer's QR check).
 * @param torchAvailable the device has a flash (FEATURE_CAMERA_FLASH); otherwise no torch button.
 * @param cameraPreview the live camera, drawn only when [access] is [CameraAccess.Granted].
 */
@Composable
fun ScannerScreen(
    state: ScannerUiState,
    access: CameraAccess,
    torchAvailable: Boolean,
    onAction: (ScannerAction) -> Unit,
    onClose: () -> Unit,
    onAllowCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowMyCode: () -> Unit,
    modifier: Modifier = Modifier,
    forVerification: Boolean = false,
    cameraPreview: @Composable () -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NexaTheme.colors.background),
    ) {
        if (access == CameraAccess.Granted) {
            cameraPreview()
            ViewfinderOverlay(Modifier.fillMaxSize())
            ScanHint(
                status = state.status,
                forVerification = forVerification,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 24.dp, end = 24.dp, bottom = 48.dp),
            )
        } else {
            CameraGate(
                access = access,
                onAllowCamera = onAllowCamera,
                onOpenSettings = onOpenSettings,
                onShowMyCode = onShowMyCode,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        ScannerTopBar(
            torchVisible = torchAvailable && access == CameraAccess.Granted,
            torchOn = state.torchOn,
            onClose = onClose,
            onToggleTorch = { onAction(ScannerAction.ToggleTorch) },
        )
    }
}

@Composable
private fun ScannerTopBar(
    torchVisible: Boolean,
    torchOn: Boolean,
    onClose: () -> Unit,
    onToggleTorch: () -> Unit,
) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(NexaPalette.Scrim.copy(alpha = 0.8f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            NexaIcon(NexaIcons.Close, stringResource(R.string.common_close), tint = colors.onSurface)
        }
        Text(
            text = stringResource(R.string.identity_scanner_title),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            maxLines = 2,
        )
        if (torchVisible) {
            IconButton(onClick = onToggleTorch) {
                NexaIcon(
                    icon = if (torchOn) NexaIcons.FlashlightOff else NexaIcons.FlashlightOn,
                    contentDescription = stringResource(
                        if (torchOn) R.string.identity_scanner_torch_off else R.string.identity_scanner_torch_on,
                    ),
                    tint = colors.onSurface,
                )
            }
        }
    }
}

/** Black 60% outside a centred square, with Primary corner brackets around it. Decorative. */
@Composable
private fun ViewfinderOverlay(modifier: Modifier = Modifier) {
    val scrim = NexaPalette.Scrim.copy(alpha = NexaPalette.SCRIM_ALPHA)
    val bracket = NexaTheme.colors.primary
    Canvas(modifier = modifier) {
        val side = minOf(size.width, size.height) * VIEWFINDER_FRACTION
        val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f)
        val window = Rect(topLeft, Size(side, side))
        val corner = 12.dp.toPx()
        val hole = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(window, CornerRadius(corner, corner)))
        }
        clipPath(hole, clipOp = ClipOp.Difference) { drawRect(scrim) }

        val length = BracketLength.toPx()
        val stroke = Stroke(width = BracketStroke.toPx(), cap = StrokeCap.Round)
        val corners = listOf(
            Triple(window.topLeft, 1f, 1f),
            Triple(window.topRight, -1f, 1f),
            Triple(window.bottomLeft, 1f, -1f),
            Triple(window.bottomRight, -1f, -1f),
        )
        corners.forEach { (point, dx, dy) ->
            val path = Path().apply {
                moveTo(point.x, point.y + dy * length)
                lineTo(point.x, point.y)
                lineTo(point.x + dx * length, point.y)
            }
            drawPath(path, bracket, style = stroke)
        }
    }
}

@Composable
private fun ScanHint(status: ScanStatus, forVerification: Boolean, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val text = stringResource(
        when (status) {
            ScanStatus.Aiming -> if (forVerification) R.string.identity_scanner_hint_verify else R.string.identity_scanner_hint
            ScanStatus.NotNexa -> R.string.identity_scanner_not_nexa
            ScanStatus.OwnCode -> R.string.identity_scanner_own_code
        },
    )
    Row(
        modifier = modifier
            .background(colors.surfaceOverlay, RoundedCornerShape(percent = 50))
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (status != ScanStatus.Aiming) {
            NexaIcon(NexaIcons.Info, contentDescription = null, tint = colors.onSurface, size = 20.dp)
        }
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CameraGate(
    access: CameraAccess,
    onAllowCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowMyCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val noCamera = access == CameraAccess.NoCamera
    val blocked = access == CameraAccess.PermanentlyDenied
    EmptyState(
        icon = NexaIcons.PhotoCamera,
        title = stringResource(
            if (noCamera) R.string.identity_scanner_no_camera_title else R.string.identity_scanner_permission_title,
        ),
        body = stringResource(
            when {
                noCamera -> R.string.identity_scanner_no_camera_body
                blocked -> R.string.identity_scanner_permission_blocked_body
                else -> R.string.identity_scanner_permission_body
            },
        ),
        modifier = modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 56.dp),
        action = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    noCamera -> Unit
                    blocked -> NexaButton(stringResource(R.string.identity_scanner_open_settings), onOpenSettings)
                    else -> NexaButton(stringResource(R.string.identity_scanner_allow), onAllowCamera)
                }
                NexaButton(
                    text = stringResource(R.string.identity_scanner_show_my_code),
                    onClick = onShowMyCode,
                    variant = if (noCamera) NexaButtonVariant.Primary else NexaButtonVariant.Text,
                )
            }
        },
    )
}

@NexaPreviews
@Composable
private fun ScannerScreenPreview() {
    NexaTheme(reducedMotion = true) {
        ScannerScreen(
            state = ScannerUiState(status = ScanStatus.NotNexa),
            access = CameraAccess.Granted,
            torchAvailable = true,
            onAction = {},
            onClose = {},
            onAllowCamera = {},
            onOpenSettings = {},
            onShowMyCode = {},
            cameraPreview = { Box(Modifier.fillMaxSize().background(NexaTheme.colors.surfaceElevated)) },
        )
    }
}

@NexaPreviews
@Composable
private fun ScannerGatePreview() {
    NexaTheme(reducedMotion = true) {
        ScannerScreen(
            state = ScannerUiState(),
            access = CameraAccess.PermanentlyDenied,
            torchAvailable = true,
            onAction = {},
            onClose = {},
            onAllowCamera = {},
            onOpenSettings = {},
            onShowMyCode = {},
        )
    }
}
