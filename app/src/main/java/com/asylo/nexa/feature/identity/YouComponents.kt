// YouComponents - Identity-mode chip and the own QR code box used by the You tab.
package com.asylo.nexa.feature.identity

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaPalette
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Visual size of the own QR code (blueprint 5.10). */
private val QR_SIZE = 240.dp

/** The QR quiet zone colour (OnSurface), matching the rendered light modules. */
private val QrBackground = Color(IdentityImages.QR_LIGHT)

/**
 * "Standard" (NeonBlue) or "Ghost" (violet) pill. The text names the mode, so the accent colour
 * is never the only signal.
 */
@Composable
fun IdentityModeChip(isGhost: Boolean, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(colors.accentContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        NexaIcon(
            icon = if (isGhost) NexaIcons.VisibilityOff else NexaIcons.Person,
            contentDescription = null,
            tint = colors.accent,
            size = 16.dp,
        )
        Text(
            text = stringResource(if (isGhost) R.string.identity_you_chip_ghost else R.string.identity_you_chip_standard),
            style = MaterialTheme.typography.labelMedium,
            color = colors.accent,
        )
    }
}

/** 240dp own QR code on its light quiet zone; loading and error states keep the same footprint. */
@Composable
fun OwnQrCode(qr: QrUi, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(QR_SIZE)
            .clip(RoundedCornerShape(12.dp))
            .background(QrBackground),
        contentAlignment = Alignment.Center,
    ) {
        when (qr) {
            is QrUi.Ready -> Image(
                bitmap = qr.bitmap,
                contentDescription = stringResource(R.string.identity_you_qr_description),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(YOU_QR_TAG),
                contentScale = ContentScale.Fit,
                // Nearest-neighbour keeps the module edges sharp for scanners.
                filterQuality = FilterQuality.None,
            )
            QrUi.Loading -> QrStatus(text = stringResource(R.string.identity_you_qr_loading), loading = true)
            QrUi.Error -> QrStatus(text = stringResource(R.string.identity_you_qr_error), loading = false)
        }
    }
}

@Composable
private fun QrStatus(text: String, loading: Boolean) {
    Column(
        modifier = Modifier
            .padding(24.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loading && !NexaTheme.motion.reduced) {
            CircularProgressIndicator(color = NexaPalette.Black)
        } else if (!loading) {
            NexaIcon(NexaIcons.QrCode2, contentDescription = null, tint = NexaPalette.Black, size = 48.dp)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = NexaPalette.Black,
            textAlign = TextAlign.Center,
        )
    }
}
