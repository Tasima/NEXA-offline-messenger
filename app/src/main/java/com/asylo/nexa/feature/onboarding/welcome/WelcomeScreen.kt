// WelcomeScreen - Stateless Welcome: NEXA mark, Standard / Ghost mode cards, sign in, About.
package com.asylo.nexa.feature.onboarding.welcome

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.GhostNexaColors
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.designsystem.theme.StandardNexaColors

/** Test tag on the Welcome screen root. */
const val WELCOME_SCREEN_TAG = "welcome_screen"

/**
 * Welcome (blueprint 5.1). Each mode card is one merged role=Button node; the mode is carried by
 * its icon and text as well as its accent border (NeonBlue for Standard, violet for Ghost).
 */
@Composable
fun WelcomeScreen(
    onStandard: () -> Unit,
    onGhost: () -> Unit,
    onSignIn: () -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    Scaffold(
        modifier = modifier.testTag(WELCOME_SCREEN_TAG),
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.spaceXl, vertical = dimens.spaceXl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceL),
            ) {
                WelcomeHeader()
                Text(
                    text = stringResource(R.string.onboarding_welcome_choose),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurfaceMuted,
                )
                ModeCard(
                    title = stringResource(R.string.onboarding_welcome_standard_title),
                    body = stringResource(R.string.onboarding_welcome_standard_body),
                    icon = NexaIcons.Person,
                    accent = StandardNexaColors.accent,
                    onClick = onStandard,
                )
                ModeCard(
                    title = stringResource(R.string.onboarding_welcome_ghost_title),
                    body = stringResource(R.string.onboarding_welcome_ghost_body),
                    icon = NexaIcons.VisibilityOff,
                    accent = GhostNexaColors.accent,
                    onClick = onGhost,
                )
                Spacer(Modifier.height(dimens.spaceS))
                NexaButton(
                    text = stringResource(R.string.onboarding_welcome_sign_in),
                    onClick = onSignIn,
                    modifier = Modifier.fillMaxWidth(),
                    variant = NexaButtonVariant.Secondary,
                )
                NexaButton(
                    text = stringResource(R.string.onboarding_welcome_about),
                    onClick = onAbout,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    variant = NexaButtonVariant.Text,
                )
            }
        }
    }
}

@Composable
private fun WelcomeHeader() {
    val colors = NexaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NexaTheme.dimens.spaceXxl, bottom = NexaTheme.dimens.spaceS),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceM),
    ) {
        // Decorative: the app name follows as text.
        Image(
            painter = painterResource(NexaIcons.NexaMark),
            contentDescription = null,
            modifier = Modifier.size(88.dp),
        )
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall,
            color = colors.onSurface,
        )
        Text(
            text = stringResource(R.string.onboarding_welcome_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ModeCard(
    title: String,
    body: String,
    @DrawableRes icon: Int,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = NexaTheme.colors
    val shape = MaterialTheme.shapes.medium
    NexaCard(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, accent, shape)
            .semantics(mergeDescendants = true) { role = Role.Button },
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NexaTheme.dimens.spaceL),
        ) {
            NexaIcon(icon = icon, contentDescription = null, tint = accent, size = 28.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
            }
            NexaIcon(icon = NexaIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceMuted)
        }
    }
}

@NexaPreviews
@Composable
private fun WelcomeScreenPreview() {
    NexaTheme(reducedMotion = true) {
        WelcomeScreen(onStandard = {}, onGhost = {}, onSignIn = {}, onAbout = {})
    }
}
