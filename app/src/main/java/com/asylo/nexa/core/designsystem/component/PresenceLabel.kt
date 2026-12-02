// PresenceLabel - 8dp dot plus text describing whether a peer is reachable.
package com.asylo.nexa.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/** Reachability of a peer as the UI shows it. [Away.lastSeen] is a pre-formatted label. */
@Immutable
sealed interface PresenceState {
    data object Connected : PresenceState
    data object InRange : PresenceState
    data object Connecting : PresenceState
    data class Away(val lastSeen: String) : PresenceState
}

/**
 * Dot plus text, never colour alone. Connected: filled Success dot. In range: hollow Success
 * ring. Connecting: hollow Primary ring. Away: hollow Outline ring with "Last seen ...".
 */
@Composable
fun PresenceLabel(state: PresenceState, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val (dotColor, filled) = when (state) {
        PresenceState.Connected -> colors.success to true
        PresenceState.InRange -> colors.success to false
        PresenceState.Connecting -> colors.primary to false
        is PresenceState.Away -> colors.outline to false
    }
    val text = when (state) {
        PresenceState.Connected -> stringResource(R.string.peer_presence_connected)
        PresenceState.InRange -> stringResource(R.string.peer_presence_in_range)
        PresenceState.Connecting -> stringResource(R.string.peer_presence_connecting)
        is PresenceState.Away -> stringResource(R.string.peer_presence_away, state.lastSeen)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .then(
                    if (filled) {
                        Modifier.background(dotColor, CircleShape)
                    } else {
                        Modifier.border(1.5.dp, dotColor, CircleShape)
                    },
                ),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@NexaPreviews
@Composable
private fun PresenceLabelPreview() {
    NexaPreviewMatrix {
        PresenceLabel(PresenceState.Connected)
        PresenceLabel(PresenceState.InRange)
        PresenceLabel(PresenceState.Connecting)
        PresenceLabel(PresenceState.Away("2h"))
    }
}
