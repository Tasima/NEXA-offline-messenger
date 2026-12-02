// GroupsScreen - Groups placeholder: why group messaging stays off, and a disabled Create.
package com.asylo.nexa.feature.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NotAvailableBanner
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme

/**
 * Groups placeholder (blueprint 5.19). "Create group" is disabled; the reason is shown under it
 * and is its state description, so TalkBack reads it with the button.
 */
@Composable
fun GroupsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    val reason = stringResource(R.string.groups_create_unavailable)
    Scaffold(
        modifier = modifier,
        topBar = { NexaTopBar(title = stringResource(R.string.groups_title), onNavigate = onBack) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceL),
        ) {
            NotAvailableBanner(
                title = stringResource(R.string.groups_banner_title),
                body = stringResource(R.string.groups_banner_body),
                icon = NexaIcons.Group,
            )
            NexaButton(
                text = stringResource(R.string.groups_create),
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { stateDescription = reason },
                enabled = false,
                leadingIcon = NexaIcons.Add,
            )
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
            Text(
                text = stringResource(R.string.groups_meanwhile),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
        }
    }
}

@NexaPreviews
@Composable
private fun GroupsScreenPreview() {
    NexaTheme(reducedMotion = true) {
        GroupsScreen(onBack = {})
    }
}
