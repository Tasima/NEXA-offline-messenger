// RelayWindowSheet - Explains the fixed 1h relay window; custom timers are shown but not supported.
package com.asylo.nexa.feature.chat.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaModalBottomSheet
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Test tag on the sheet content. */
const val RELAY_WINDOW_SHEET_TAG = "relay_window_sheet"

/**
 * The composer's "1h" chip opens this; it never cycles a TTL. NEXA retries unsent messages for one
 * hour and messages never self-destruct, so 5m / 15m / 24h are listed disabled ("Not supported
 * yet") and 1 hour is shown as the only, fixed choice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelayWindowSheet(onDismiss: () -> Unit) {
    val colors = NexaTheme.colors
    NexaModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
                .testTag(RELAY_WINDOW_SHEET_TAG),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.chat_relay_title),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.chat_relay_body),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Column(modifier = Modifier.selectableGroup()) {
                UnsupportedOption(R.string.chat_relay_option_5m)
                UnsupportedOption(R.string.chat_relay_option_15m)
                SettingsRow(
                    title = stringResource(R.string.chat_relay_option_1h),
                    subtitle = stringResource(R.string.chat_relay_current),
                    trailing = SettingsTrailing.Radio(selected = true),
                    onClick = {},
                )
                UnsupportedOption(R.string.chat_relay_option_24h)
            }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.End) {
                NexaButton(stringResource(R.string.common_close), onClick = onDismiss, variant = NexaButtonVariant.Text)
            }
        }
    }
}

@Composable
private fun UnsupportedOption(title: Int) {
    SettingsRow(
        title = stringResource(title),
        subtitle = stringResource(R.string.chat_relay_not_supported),
        trailing = SettingsTrailing.Radio(selected = false),
        onClick = {},
        notAvailable = true,
    )
}
