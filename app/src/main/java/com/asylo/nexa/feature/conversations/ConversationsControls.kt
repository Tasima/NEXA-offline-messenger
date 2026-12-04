// ConversationsControls - Search field, filter chips and the mesh banner of the Chats tab.
package com.asylo.nexa.feature.conversations

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Test tag on the search input. */
const val CONVERSATIONS_SEARCH_TAG = "conversations_search"

/**
 * Pill-shaped search input bound to a saveable [TextFieldState]. A plain outlined field rather
 * than the M3 SearchBar: the collapsed SearchBar expands itself on focus, and this screen filters
 * the list in place instead of opening a results overlay.
 */
@Composable
internal fun ConversationsSearchField(query: TextFieldState, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        state = query,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(CONVERSATIONS_SEARCH_TAG),
        placeholder = { Text(stringResource(R.string.conversations_search_hint)) },
        leadingIcon = { NexaIcon(NexaIcons.Search, contentDescription = null) },
        trailingIcon = if (query.text.isNotEmpty()) {
            {
                IconButton(onClick = { query.clearText() }) {
                    NexaIcon(NexaIcons.Close, stringResource(R.string.conversations_search_clear))
                }
            }
        } else {
            null
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focusManager.clearFocus() },
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceElevated,
            unfocusedContainerColor = colors.surfaceElevated,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.outlineVariant,
            focusedTextColor = colors.onSurface,
            unfocusedTextColor = colors.onSurface,
            cursorColor = colors.primary,
            focusedPlaceholderColor = colors.onSurfaceMuted,
            unfocusedPlaceholderColor = colors.onSurfaceMuted,
            focusedLeadingIconColor = colors.onSurfaceMuted,
            unfocusedLeadingIconColor = colors.onSurfaceMuted,
            focusedTrailingIconColor = colors.onSurfaceMuted,
            unfocusedTrailingIconColor = colors.onSurfaceMuted,
        ),
    )
}

/** All / Connected / Trusted / Blocked. Selected = check icon + Outline border, never colour alone. */
@Composable
internal fun ConversationFilterChips(
    selected: ConversationFilter,
    onSelect: (ConversationFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val groupLabel = stringResource(R.string.conversations_filters)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .selectableGroup()
            .semantics { contentDescription = groupLabel },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ConversationFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(filter) },
                label = { Text(stringResource(filter.labelRes())) },
                leadingIcon = if (isSelected) {
                    { NexaIcon(NexaIcons.Check, contentDescription = null, size = 18.dp) }
                } else {
                    null
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = colors.background,
                    labelColor = colors.onSurfaceMuted,
                    selectedContainerColor = colors.surfaceElevated,
                    selectedLabelColor = colors.onSurface,
                    selectedLeadingIconColor = colors.onSurface,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = colors.outlineVariant,
                    selectedBorderColor = colors.outline,
                    selectedBorderWidth = 1.dp,
                ),
            )
        }
    }
}

private fun ConversationFilter.labelRes(): Int = when (this) {
    ConversationFilter.All -> R.string.conversations_filter_all
    ConversationFilter.Connected -> R.string.conversations_filter_connected
    ConversationFilter.Trusted -> R.string.conversations_filter_trusted
    ConversationFilter.Blocked -> R.string.conversations_filter_blocked
}

/** Shown only when messaging is blocked; Warning glyph (connectivity state), neutral text. */
@Composable
internal fun MeshBannerCard(
    banner: MeshBanner,
    onAllow: () -> Unit,
    onTurnOn: () -> Unit,
    onOpenNearby: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val (icon, title, body) = when (banner) {
        MeshBanner.NoAccess -> Triple(
            NexaIcons.Warning,
            R.string.conversations_banner_no_access_title,
            R.string.conversations_banner_no_access_body,
        )
        MeshBanner.RadiosOff -> Triple(
            NexaIcons.BluetoothDisabled,
            R.string.conversations_banner_radios_off_title,
            R.string.conversations_banner_radios_off_body,
        )
        MeshBanner.RelayPaused -> Triple(
            NexaIcons.Warning,
            R.string.mesh_relay_paused,
            R.string.mesh_relay_paused_chats_body,
        )
        MeshBanner.MeshOff -> Triple(
            NexaIcons.Hub,
            R.string.conversations_banner_mesh_off_title,
            R.string.conversations_banner_mesh_off_body,
        )
    }
    val (actionLabel, action) = when (banner) {
        MeshBanner.NoAccess -> R.string.conversations_banner_allow to onAllow
        MeshBanner.RadiosOff -> R.string.conversations_banner_turn_on to onTurnOn
        MeshBanner.RelayPaused -> R.string.mesh_restart to onRestart
        MeshBanner.MeshOff -> R.string.conversations_banner_open_nearby to onOpenNearby
    }
    NexaCard(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            NexaIcon(icon, contentDescription = null, tint = colors.warning, size = 20.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            NexaButton(text = stringResource(actionLabel), onClick = action, variant = NexaButtonVariant.Text)
        }
    }
}
