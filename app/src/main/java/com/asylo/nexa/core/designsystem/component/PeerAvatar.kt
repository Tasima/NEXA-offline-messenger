// PeerAvatar - Monochrome identicon / photo / initials avatar with optional Ghost ring.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaPalette
import com.asylo.nexa.core.designsystem.theme.NexaTheme

private const val GRID = 5
private const val HALF = 3 // columns 0..2 are generated, 3..4 mirror 1..0

/**
 * Cells of a 5x5 horizontally mirrored identicon, row-major, derived from [seed] bits.
 * Pure and deterministic; the same seed always yields the same pattern.
 */
fun identiconCells(seed: ByteArray): BooleanArray {
    val cells = BooleanArray(GRID * GRID)
    if (seed.isEmpty()) return cells
    for (row in 0 until GRID) {
        for (col in 0 until HALF) {
            val bit = row * HALF + col
            val byte = seed[(bit / 8) % seed.size].toInt()
            val on = (byte shr (bit % 8)) and 1 == 1
            cells[row * GRID + col] = on
            cells[row * GRID + (GRID - 1 - col)] = on
        }
    }
    return cells
}

/**
 * Peer avatar. A recognition aid, not a security check: only fingerprints verify identity.
 *
 * - [photo] is shown only for the local Standard user.
 * - Otherwise a 5x5 mirrored identicon from [seed] (the public key), monochrome Primary on
 *   SurfaceOverlay, never state hues (S33).
 * - [initials] when there is no key yet.
 * - [ghost] adds a GhostViolet ring; [presence] adds a small dot (always paired with text
 *   elsewhere, never colour alone).
 *
 * Decorative: the caller's row supplies the name for accessibility.
 */
@Composable
fun PeerAvatar(
    seed: ByteArray?,
    modifier: Modifier = Modifier,
    photo: ImageBitmap? = null,
    size: Dp = 40.dp,
    presence: Boolean? = null,
    ghost: Boolean = false,
    initials: String? = null,
) {
    val colors = NexaTheme.colors
    Box(modifier = modifier.size(size)) {
        val ringModifier = if (ghost) {
            Modifier.border(2.dp, NexaPalette.GhostViolet, CircleShape).padding(3.dp)
        } else {
            Modifier
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(ringModifier)
                .clip(CircleShape)
                .background(colors.surfaceOverlay),
            contentAlignment = Alignment.Center,
        ) {
            when {
                photo != null -> Image(
                    bitmap = photo,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                seed != null && seed.isNotEmpty() -> Identicon(seed)
                else -> Text(
                    text = initials?.take(2)?.uppercase().orEmpty(),
                    style = if (size >= 64.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
            }
        }
        if (presence != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size / 4)
                    .border(2.dp, colors.background, CircleShape)
                    .clip(CircleShape)
                    .background(if (presence) colors.success else colors.outline),
            )
        }
    }
}

@Composable
private fun Identicon(seed: ByteArray) {
    val cells = remember(seed.contentHashCode()) { identiconCells(seed) }
    val color = NexaTheme.colors.primary
    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        val cell = size.minDimension / GRID
        val originX = (size.width - cell * GRID) / 2
        val originY = (size.height - cell * GRID) / 2
        for (i in cells.indices) {
            if (!cells[i]) continue
            drawRect(
                color = color,
                topLeft = Offset(originX + (i % GRID) * cell, originY + (i / GRID) * cell),
                size = Size(cell, cell),
            )
        }
    }
}

@NexaPreviews
@Composable
private fun PeerAvatarPreview() {
    val seed = ByteArray(32) { (it * 37 + 11).toByte() }
    NexaPreviewMatrix {
        Row {
            PeerAvatar(seed = seed, presence = true)
            PeerAvatar(seed = seed, size = 64.dp, ghost = true)
            PeerAvatar(seed = null, initials = "am", presence = false)
        }
    }
}
