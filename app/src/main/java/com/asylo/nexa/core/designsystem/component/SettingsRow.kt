// SettingsRow - List row with chevron / value / switch / radio trailing and whole-row semantics.
package com.asylo.nexa.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** What sits at the end of a [SettingsRow]. */
@Immutable
sealed interface SettingsTrailing {
    data object None : SettingsTrailing
    data object Chevron : SettingsTrailing
    data class Value(val text: String) : SettingsTrailing
    data class Switch(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) : SettingsTrailing
    data class Radio(val selected: Boolean) : SettingsTrailing
}

/**
 * Settings list row.
 *
 * - [SettingsTrailing.Switch]: the whole row is `toggleable(role = Switch)`; the switch itself
 *   is not separately focusable.
 * - [SettingsTrailing.Radio]: the whole row is `selectable(role = RadioButton)` calling
 *   [onClick]; wrap the rows in a container with `Modifier.selectableGroup()` (see
 *   [SettingsRadioGroup]).
 * - Otherwise the row is clickable when [onClick] is set.
 * - [notAvailable] shows the "Soon" badge and disables only the control; the text keeps its
 *   normal colours (S26).
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
    trailing: SettingsTrailing = SettingsTrailing.None,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    notAvailable: Boolean = false,
) {
    val colors = NexaTheme.colors
    val active = enabled && !notAvailable
    val interaction = when (trailing) {
        is SettingsTrailing.Switch -> Modifier.toggleable(
            value = trailing.checked,
            enabled = active,
            role = Role.Switch,
            onValueChange = trailing.onCheckedChange,
        )
        is SettingsTrailing.Radio -> Modifier.selectable(
            selected = trailing.selected,
            enabled = active,
            role = Role.RadioButton,
            onClick = { onClick?.invoke() },
        )
        else -> if (onClick != null) {
            Modifier.clickable(enabled = active, role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .nexaFocusRing(RectangleShape)
            .then(interaction)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) {
            NexaIcon(icon, contentDescription = null, tint = colors.onSurfaceMuted)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
            }
        }
        if (notAvailable) NotAvailableBadge()
        Trailing(trailing, active)
    }
}

@Composable
private fun Trailing(trailing: SettingsTrailing, enabled: Boolean) {
    val colors = NexaTheme.colors
    when (trailing) {
        SettingsTrailing.None -> Unit
        SettingsTrailing.Chevron -> NexaIcon(
            NexaIcons.ChevronRight,
            contentDescription = null,
            tint = colors.onSurfaceMuted,
        )
        is SettingsTrailing.Value -> Text(
            trailing.text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
        is SettingsTrailing.Switch -> Switch(
            checked = trailing.checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.primary,
                checkedThumbColor = colors.onPrimary,
                uncheckedTrackColor = colors.surfaceElevated,
                uncheckedThumbColor = colors.outline,
                uncheckedBorderColor = colors.outline,
            ),
        )
        is SettingsTrailing.Radio -> RadioButton(
            selected = trailing.selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.primary,
                unselectedColor = colors.outline,
            ),
        )
    }
}

/** Column with `selectableGroup()` semantics for a set of radio [SettingsRow]s. */
@Composable
fun SettingsRadioGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier.selectableGroup()) { content() }
}

@NexaPreviews
@Composable
private fun SettingsRowPreview() {
    NexaPreviewMatrix {
        SettingsRow("Connectivity & power", icon = NexaIcons.Hub, trailing = SettingsTrailing.Chevron, onClick = {})
        SettingsRow("Relay window", trailing = SettingsTrailing.Value("1 hour"))
        SettingsRow(
            "Block screenshots",
            subtitle = "Hides NEXA from screenshots and recents",
            trailing = SettingsTrailing.Switch(checked = true, onCheckedChange = {}),
        )
        SettingsRadioGroup {
            SettingsRow("System", trailing = SettingsTrailing.Radio(selected = true), onClick = {})
            SettingsRow("On", trailing = SettingsTrailing.Radio(selected = false), onClick = {})
        }
        SettingsRow("Tor routing", trailing = SettingsTrailing.Switch(false) {}, notAvailable = true)
    }
}
