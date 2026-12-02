// GhostNotApplicableScreen - What a Ghost sees on Edit profile and Change password (no form).
package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.EmptyState
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * A Ghost has no profile or password, and never will: unlike `NotAvailableScreen` ("Not available
 * yet", hourglass), this says the screen doesn't apply to Ghost mode at all.
 */
@Composable
internal fun GhostNotApplicableScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(NexaTheme.colors.background)) {
        NexaTopBar(title = title, onNavigate = onBack)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = NexaIcons.VisibilityOff,
                title = stringResource(R.string.identity_ghost_not_applicable_title),
                body = body,
            )
        }
    }
}

@NexaPreviews
@Composable
private fun GhostNotApplicablePreview() {
    NexaTheme(identityMode = NexaIdentityMode.Ghost, reducedMotion = true) {
        GhostNotApplicableScreen(
            title = "Edit profile",
            body = "A Ghost identity has no name, photo or password, so there's nothing to edit here.",
            onBack = {},
        )
    }
}
