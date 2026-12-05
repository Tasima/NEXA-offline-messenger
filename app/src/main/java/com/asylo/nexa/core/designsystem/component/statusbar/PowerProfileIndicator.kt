// PowerProfileIndicator - Left slot of the status bar: power profile glyph + short label.
package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Glyph for a power profile. Pure; tested. */
@DrawableRes
fun powerIcon(state: PowerUi): Int = when (state) {
    PowerUi.Charging -> NexaIcons.BatteryChargingFull
    PowerUi.Saver -> NexaIcons.EnergySavingsLeaf
    is PowerUi.Low, is PowerUi.Critical -> NexaIcons.BatteryAlert
    PowerUi.Normal -> NexaIcons.BatteryFull
}

/** Glyph tint. Charging is OnSurface, never Success; Critical uses the Error glyph colour. */
internal fun powerIconTint(state: PowerUi, colors: NexaColors): Color = when (state) {
    PowerUi.Charging -> colors.onSurface
    PowerUi.Saver, is PowerUi.Low -> colors.warning
    is PowerUi.Critical -> colors.error
    PowerUi.Normal -> colors.onSurfaceMuted
}

/** Label colour. Error (#A85C5C) is never used as text: Critical uses ErrorText. */
internal fun powerLabelColor(state: PowerUi, colors: NexaColors): Color = when (state) {
    PowerUi.Charging -> colors.onSurface
    PowerUi.Saver, is PowerUi.Low -> colors.warning
    is PowerUi.Critical -> colors.errorText
    PowerUi.Normal -> colors.onSurfaceMuted
}

/** Short visible label: "Charging", "Saver", "Low 14%", "Normal". */
@Composable
fun powerLabel(state: PowerUi): String = when (state) {
    PowerUi.Charging -> stringResource(R.string.status_power_charging)
    PowerUi.Saver -> stringResource(R.string.status_power_saver)
    is PowerUi.Low -> stringResource(R.string.status_power_low, state.percent)
    is PowerUi.Critical -> stringResource(R.string.status_power_low, state.percent)
    PowerUi.Normal -> stringResource(R.string.status_power_normal)
}

/** Spoken description, part of the status bar's one-sentence summary. */
@Composable
fun powerDescription(state: PowerUi, ghost: Boolean): String {
    val power = when (state) {
        PowerUi.Charging -> stringResource(R.string.status_power_charging)
        PowerUi.Saver -> stringResource(R.string.status_power_spoken_saver)
        is PowerUi.Low -> pluralStringResource(R.plurals.status_power_spoken_low, state.percent, state.percent)
        is PowerUi.Critical -> pluralStringResource(R.plurals.status_power_spoken_critical, state.percent, state.percent)
        PowerUi.Normal -> stringResource(R.string.status_power_spoken_normal)
    }
    return if (ghost) stringResource(R.string.status_ghost_marker) + ", " + power else power
}

/**
 * Charging: `battery_charging_full`, OnSurface. Saver: `energy_savings_leaf`, Warning.
 * Low (<= 20%): `battery_alert`, Warning. Critical (<= 10%): `battery_alert`, Error glyph and
 * ErrorText label. Normal: `battery_full`, muted. In Ghost mode a `visibility_off` glyph in the
 * accent colour comes first.
 *
 * Decorative for accessibility: the [GlobalStatusBar] speaks one merged sentence.
 */
@Composable
fun PowerProfileIndicator(
    state: PowerUi,
    modifier: Modifier = Modifier,
    ghost: Boolean = false,
    showLabel: Boolean = true,
) {
    val colors = NexaTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (ghost) {
            NexaIcon(NexaIcons.VisibilityOff, contentDescription = null, tint = colors.accent, size = 16.dp)
        }
        NexaIcon(powerIcon(state), contentDescription = null, tint = powerIconTint(state, colors), size = 16.dp)
        if (showLabel) {
            Text(
                text = powerLabel(state),
                style = MaterialTheme.typography.labelMedium,
                color = powerLabelColor(state, colors),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@NexaPreviews
@Composable
private fun PowerProfileIndicatorPreview() {
    NexaPreviewMatrix {
        PowerProfileIndicator(PowerUi.Charging)
        PowerProfileIndicator(PowerUi.Saver)
        PowerProfileIndicator(PowerUi.Low(14))
        PowerProfileIndicator(PowerUi.Critical(8))
        PowerProfileIndicator(PowerUi.Normal, ghost = NexaTheme.colors.isGhost)
    }
}
