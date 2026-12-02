// WelcomeRoute - Entry point of the Welcome screen (signed-out graph root).
package com.asylo.nexa.feature.onboarding.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Welcome: choose Standard or Ghost (blueprint 5.1). Back exits the app (no Up affordance).
 *
 * P5 builds (WelcomeScreen.kt + ViewModel):
 * - NEXA vector mark (`NexaIcons.NexaMark`, replaces the invisible-on-black logo) and the tagline
 *   "Messages that travel without the internet."
 * - Standard card (NeonBlue border): "Pick a name and password. People nearby see your name."
 *   -> [onStandard]. Ghost card (Violet border): "No name or password. A random identity on this
 *   phone." -> [onGhost]. Each card is one merged role=Button node; mode is conveyed by icon and
 *   text, never colour alone.
 * - "I already have an account" (Secondary) -> [onSignIn]; "About NEXA" (Text) -> [onAbout].
 * - Snackbar "Your previous Ghost identity is no longer available" when the vault is orphaned.
 *
 * @param onStandard opens StandardAuth in Create mode.
 * @param onGhost opens GhostSetup.
 * @param onSignIn opens StandardAuth in SignIn mode.
 * @param onAbout opens About.
 */
@Composable
fun WelcomeRoute(
    onStandard: () -> Unit,
    onGhost: () -> Unit,
    onSignIn: () -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(
        title = stringResource(R.string.stub_title_welcome),
        onBack = null,
        modifier = modifier,
        actions = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NexaButton(text = stringResource(R.string.stub_welcome_standard), onClick = onStandard)
                NexaButton(
                    text = stringResource(R.string.stub_welcome_ghost),
                    onClick = onGhost,
                    variant = NexaButtonVariant.Secondary,
                )
                NexaButton(
                    text = stringResource(R.string.stub_welcome_sign_in),
                    onClick = onSignIn,
                    variant = NexaButtonVariant.Secondary,
                )
                NexaButton(
                    text = stringResource(R.string.stub_welcome_about),
                    onClick = onAbout,
                    variant = NexaButtonVariant.Text,
                )
            }
        },
    )
}
