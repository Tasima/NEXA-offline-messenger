// NexaButton - Primary / Secondary / Danger / Text buttons with a width-stable loading state.
package com.asylo.nexa.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Button variants. [Text] is the spec's "Ghost button", renamed so it never clashes with
 * Ghost identity mode.
 */
enum class NexaButtonVariant { Primary, Secondary, Danger, Text }

/**
 * NEXA button.
 *
 * - Primary: filled, 12dp corners, 52dp tall. Secondary: 1dp Outline border. Danger: Error fill
 *   with a white label. Text: 8dp corners, 44dp visual height inside a 48dp touch target.
 * - [loading] shows a 20dp spinner, keeps the width, ignores clicks and reports the state
 *   description "Loading".
 * - [containerColorOverride] exists for the NeonBlue / GhostViolet onboarding CTAs (Primary
 *   fill, or Text label colour). The label on an override fill is always Black.
 */
@Composable
fun NexaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: NexaButtonVariant = NexaButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes leadingIcon: Int? = null,
    containerColorOverride: Color? = null,
) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    val loadingLabel = stringResource(R.string.common_loading)
    val guardedClick = { if (!loading) onClick() }
    val semanticsModifier = if (loading) {
        Modifier.semantics { stateDescription = loadingLabel }
    } else {
        Modifier
    }
    val content: @Composable RowScope.() -> Unit = {
        ButtonContent(text = text, loading = loading, leadingIcon = leadingIcon)
    }
    when (variant) {
        NexaButtonVariant.Primary, NexaButtonVariant.Danger -> {
            val danger = variant == NexaButtonVariant.Danger
            val container = when {
                danger -> colors.error
                containerColorOverride != null -> containerColorOverride
                else -> colors.primary
            }
            val label = when {
                danger -> colors.onError
                containerColorOverride != null -> colors.onAccent
                else -> colors.onPrimary
            }
            Button(
                onClick = guardedClick,
                modifier = modifier.heightIn(min = dimens.buttonHeight).then(semanticsModifier),
                enabled = enabled,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = label),
                content = content,
            )
        }
        NexaButtonVariant.Secondary -> OutlinedButton(
            onClick = guardedClick,
            modifier = modifier.heightIn(min = dimens.buttonHeight).then(semanticsModifier),
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (enabled) colors.outline else colors.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
            content = content,
        )
        NexaButtonVariant.Text -> TextButton(
            onClick = guardedClick,
            modifier = modifier.heightIn(min = dimens.textButtonHeight).then(semanticsModifier),
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.textButtonColors(
                contentColor = containerColorOverride ?: colors.primary,
            ),
            content = content,
        )
    }
}

@Composable
private fun ButtonContent(text: String, loading: Boolean, @DrawableRes leadingIcon: Int?) {
    Box(contentAlignment = Alignment.Center) {
        // The label stays laid out (invisible) while loading so the width never jumps.
        Row(
            modifier = Modifier.alpha(if (loading) 0f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                NexaIcon(icon = leadingIcon, contentDescription = null, size = 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (loading) {
            // matchParentSize: the spinner never contributes to the measured width.
            Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                NexaSpinner(size = 20.dp, color = LocalContentColor.current)
            }
        }
    }
}

/**
 * Indeterminate spinner that becomes a static arc when Reduce motion is on.
 */
@Composable
internal fun NexaSpinner(size: Dp, color: Color, modifier: Modifier = Modifier) {
    if (NexaTheme.motion.reduced) {
        CircularProgressIndicator(
            progress = { 0.75f },
            modifier = modifier.size(size),
            color = color,
            strokeWidth = 2.dp,
            trackColor = Color.Transparent,
        )
    } else {
        CircularProgressIndicator(modifier = modifier.size(size), color = color, strokeWidth = 2.dp)
    }
}

@NexaPreviews
@Composable
private fun NexaButtonPreview() {
    NexaPreviewMatrix {
        NexaButton("Continue", onClick = {}, modifier = Modifier.fillMaxWidth())
        NexaButton(
            "Go Ghost",
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            containerColorOverride = NexaTheme.colors.accent,
            leadingIcon = NexaIcons.VisibilityOff,
        )
        NexaButton("Scan QR", onClick = {}, variant = NexaButtonVariant.Secondary)
        NexaButton("Delete", onClick = {}, variant = NexaButtonVariant.Danger)
        NexaButton("Not now", onClick = {}, variant = NexaButtonVariant.Text)
        NexaButton("Signing in", onClick = {}, loading = true)
        NexaButton("Disabled", onClick = {}, enabled = false)
    }
}
