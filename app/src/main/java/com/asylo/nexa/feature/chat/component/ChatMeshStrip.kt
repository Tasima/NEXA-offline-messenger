// ChatMeshStrip - "Mesh off" / "Bluetooth and Wi-Fi are off" note above the composer.
package com.asylo.nexa.feature.chat.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.messaging.MeshProblem

/** Test tag on the strip. */
const val CHAT_MESH_STRIP_TAG = "chat_mesh_strip"

/**
 * Shown while messages can't leave this phone. It sits above the composer because the shell
 * collapses the global status bar while the keyboard is up. No action: the chat has no route to
 * Nearby or the permission screens (the Chats tab banner and the status bar offer the fix).
 * Warning glyph, neutral text; the state is in the words, not only the colour.
 */
@Composable
internal fun ChatMeshStrip(problem: MeshProblem, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val (icon, text) = when (problem) {
        MeshProblem.RadiosOff -> NexaIcons.BluetoothDisabled to R.string.chat_radios_off
        MeshProblem.RelayPaused -> NexaIcons.Warning to R.string.mesh_relay_paused_chat
        MeshProblem.MeshOff -> NexaIcons.Hub to R.string.chat_mesh_off
    }
    Surface(modifier = modifier.fillMaxWidth().testTag(CHAT_MESH_STRIP_TAG), color = colors.surfaceElevated) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexaIcon(icon, contentDescription = null, tint = colors.warning, size = 18.dp)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
        }
    }
}
