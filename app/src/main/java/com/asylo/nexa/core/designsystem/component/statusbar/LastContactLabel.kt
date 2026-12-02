// LastContactLabel - "now / 3m / 2h / —" since the last contact with any peer (never "sync").
package com.asylo.nexa.core.designsystem.component.statusbar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.ui.RelativeTime
import com.asylo.nexa.core.ui.label
import com.asylo.nexa.core.ui.spokenLabel

/**
 * Time since the last contact. A currently connected peer counts as contact "now"; no contact
 * ever is [RelativeTime.None] ("—"). Pure; tested.
 */
fun lastContactTime(lastContactAt: Long?, connectedCount: Int, nowMillis: Long): RelativeTime =
    if (connectedCount > 0) RelativeTime.Now else RelativeTime.of(lastContactAt, nowMillis)

/** Spoken form: "Last contact 3 minutes ago" or "No contact yet". */
@Composable
fun lastContactDescription(lastContactAt: Long?, connectedCount: Int, nowMillis: Long): String {
    val time = lastContactTime(lastContactAt, connectedCount, nowMillis)
    return if (time == RelativeTime.None) {
        stringResource(R.string.status_last_contact_none)
    } else {
        stringResource(R.string.status_last_contact, time.spokenLabel())
    }
}

/**
 * `history` glyph plus a compact "now" / "3m" / "2h" / "—" label. The wording is always "last
 * contact", never "sync": NEXA cannot know whether anything was exchanged.
 *
 * @param now current wall-clock millis, typically from `rememberNow()` (minute ticks).
 * @param showLabel false hides the text visually (font scale >= 1.5); the description remains.
 */
@Composable
fun LastContactLabel(
    lastContactAt: Long?,
    connectedCount: Int,
    now: Long,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val colors = NexaTheme.colors
    val time = lastContactTime(lastContactAt, connectedCount, now)
    val description = lastContactDescription(lastContactAt, connectedCount, now)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NexaIcon(NexaIcons.History, contentDescription = null, tint = colors.onSurfaceMuted, size = 16.dp)
        if (showLabel) {
            Text(
                text = time.label(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val PREVIEW_NOW = 1_700_000_000_000L

@NexaPreviews
@Composable
private fun LastContactLabelPreview() {
    NexaPreviewMatrix {
        LastContactLabel(lastContactAt = null, connectedCount = 1, now = PREVIEW_NOW)
        LastContactLabel(lastContactAt = PREVIEW_NOW - 3 * 60_000L, connectedCount = 0, now = PREVIEW_NOW)
        LastContactLabel(lastContactAt = PREVIEW_NOW - 2 * 3_600_000L, connectedCount = 0, now = PREVIEW_NOW)
        LastContactLabel(lastContactAt = null, connectedCount = 0, now = PREVIEW_NOW)
    }
}
