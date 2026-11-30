// NotAvailable - Honest placeholders: "Soon" badge, info banner and full placeholder screen.
package com.asylo.nexa.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviewMatrix
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/*
 * Copy rule for every NotAvailable surface: say what is missing plus what not to assume.
 * Only the control is disabled; the explanatory text stays OnSurface / muted (S26), never
 * greyed out, and never uses Warning or Error.
 */

/** Small neutral "Soon" badge for rows and controls that are not built yet. */
@Composable
fun NotAvailableBadge(modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    Text(
        text = stringResource(R.string.placeholder_soon),
        modifier = modifier
            .border(1.dp, colors.outline, RoundedCornerShape(percent = 50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceMuted,
    )
}

/** Inline banner explaining a missing capability. */
@Composable
fun NotAvailableBanner(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = NexaIcons.Info,
) {
    val colors = NexaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexaIcon(icon, contentDescription = null, tint = colors.onSurfaceMuted, size = 20.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        }
    }
}

/** Full-screen placeholder used by routes whose screen is not built yet. */
@Composable
fun NotAvailableScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        NexaTopBar(title = title, onNavigate = onBack)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = NexaIcons.HourglassBottom,
                title = stringResource(R.string.placeholder_not_available_title),
                body = body,
            )
        }
    }
}

@NexaPreviews
@Composable
private fun NotAvailablePreview() {
    NexaPreviewMatrix {
        NotAvailableBadge()
        NotAvailableBanner(
            title = "Tor not available in this build",
            body = "Messages only travel over Bluetooth and Wi-Fi nearby. Don't assume Tor protects you.",
            icon = NexaIcons.LayersClear,
        )
        NotAvailableScreen(
            title = "Groups",
            body = "Group chats aren't built yet. Nothing you do here is sent.",
            onBack = {},
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
