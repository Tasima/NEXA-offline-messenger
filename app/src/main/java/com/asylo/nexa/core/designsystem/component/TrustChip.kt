// TrustChip - Icon + text pill for a peer's trust level (never colour alone).
package com.asylo.nexa.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Trust as the UI shows it. */
enum class TrustLevel { Trusted, Unverified, Blocked }

@DrawableRes
internal fun TrustLevel.icon(): Int = when (this) {
    TrustLevel.Trusted -> NexaIcons.VerifiedUser
    TrustLevel.Unverified -> NexaIcons.GppMaybe
    TrustLevel.Blocked -> NexaIcons.Block
}

@StringRes
internal fun TrustLevel.label(): Int = when (this) {
    TrustLevel.Trusted -> R.string.trust_trusted
    TrustLevel.Unverified -> R.string.trust_unverified
    TrustLevel.Blocked -> R.string.trust_blocked
}

internal fun TrustLevel.tint(colors: NexaColors): Color = when (this) {
    TrustLevel.Trusted -> colors.success
    TrustLevel.Unverified -> colors.onSurfaceMuted
    TrustLevel.Blocked -> colors.errorText
}

/**
 * Trusted: `verified_user` + "Trusted by you" (Success). Unverified: `gpp_maybe` +
 * "Unverified" (muted). Blocked: `block` + "Blocked" (ErrorText). A 24dp pill with a 48dp
 * touch target when [onClick] is set.
 */
@Composable
fun TrustChip(level: TrustLevel, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = NexaTheme.colors
    val tint = level.tint(colors)
    val shape = RoundedCornerShape(percent = 50)
    val interactive = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .nexaFocusRing(shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .then(interactive)
            .heightIn(min = 24.dp)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NexaIcon(level.icon(), contentDescription = null, tint = tint, size = 16.dp)
        Text(stringResource(level.label()), style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@NexaPreviews
@Composable
private fun TrustChipPreview() {
    NexaPreviewMatrix {
        TrustLevel.entries.forEach { TrustChip(it, onClick = {}) }
    }
}
