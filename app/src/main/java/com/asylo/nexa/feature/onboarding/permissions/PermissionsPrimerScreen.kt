// PermissionsPrimerScreen - Stateless primer: Nearby (needed), notifications (optional), radio gates.
package com.asylo.nexa.feature.onboarding.permissions

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaCard
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.NexaTopBarNavigation
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.permissions.PermissionStatus

/**
 * Permissions primer (blueprint 5.4). Each permission is asked in context from its own card;
 * camera is only mentioned (asked when scanning); storage, media and microphone are never asked.
 *
 * @param onRequestNearby / [onRequestNotifications] show the system dialog.
 * @param onOpenAppSettings the only way out of PermanentlyDenied.
 */
@Composable
fun PermissionsPrimerScreen(
    state: PermissionsPrimerUiState,
    onAction: (PermissionsPrimerAction) -> Unit,
    onRequestNearby: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexaTheme.colors
    val dimens = NexaTheme.dimens
    Scaffold(
        modifier = modifier,
        topBar = {
            NexaTopBar(
                title = stringResource(R.string.onboarding_primer_title),
                navigation = NexaTopBarNavigation.Back,
                onNavigate = { onAction(PermissionsPrimerAction.Back) },
            )
        },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.spaceL, vertical = dimens.spaceS),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceL),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_primer_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceMuted,
                )
                PermissionCard(
                    icon = NexaIcons.Radar,
                    title = stringResource(R.string.onboarding_primer_nearby_title),
                    tag = stringResource(R.string.onboarding_primer_needed),
                    body = stringResource(R.string.onboarding_primer_nearby_body),
                    deniedBody = stringResource(R.string.onboarding_primer_nearby_denied),
                    status = state.nearby,
                    onRequest = onRequestNearby,
                    onOpenSettings = onOpenAppSettings,
                )
                state.notifications?.let { status ->
                    PermissionCard(
                        icon = NexaIcons.Notifications,
                        title = stringResource(R.string.onboarding_primer_notifications_title),
                        tag = stringResource(R.string.onboarding_primer_optional),
                        body = stringResource(R.string.onboarding_primer_notifications_body),
                        deniedBody = stringResource(R.string.onboarding_primer_notifications_denied),
                        status = status,
                        onRequest = onRequestNotifications,
                        onOpenSettings = onOpenAppSettings,
                    )
                }
                if (state.showBluetoothOff) {
                    GateCard(
                        icon = NexaIcons.BluetoothDisabled,
                        title = stringResource(R.string.onboarding_primer_bluetooth_off_title),
                        body = stringResource(R.string.onboarding_primer_bluetooth_off_body),
                        action = stringResource(R.string.onboarding_primer_bluetooth_turn_on),
                        onAction = onOpenBluetoothSettings,
                    )
                }
                if (state.showLocationOff) {
                    GateCard(
                        icon = NexaIcons.LocationOff,
                        title = stringResource(R.string.onboarding_primer_location_off_title),
                        body = stringResource(R.string.onboarding_primer_location_off_body),
                        action = stringResource(R.string.onboarding_primer_location_settings),
                        onAction = onOpenLocationSettings,
                    )
                }
                InfoRow(
                    icon = NexaIcons.PhotoCamera,
                    title = stringResource(R.string.onboarding_primer_camera_title),
                    body = stringResource(R.string.onboarding_primer_camera_body),
                )
                NexaButton(
                    text = stringResource(R.string.onboarding_primer_continue),
                    onClick = { onAction(PermissionsPrimerAction.Continue) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.nearbyGranted,
                )
                if (!state.nearbyGranted) {
                    NexaButton(
                        text = stringResource(R.string.onboarding_primer_continue_without),
                        onClick = { onAction(PermissionsPrimerAction.ContinueWithoutNearby) },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        variant = NexaButtonVariant.Text,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    @DrawableRes icon: Int,
    title: String,
    tag: String,
    body: String,
    deniedBody: String,
    status: PermissionStatus,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = NexaTheme.colors
    NexaCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NexaIcon(icon = icon, contentDescription = null, tint = colors.onSurface)
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            PillLabel(tag)
        }
        Text(
            text = body,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
        Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (status) {
                PermissionStatus.Granted -> Row(
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NexaIcon(icon = NexaIcons.Check, contentDescription = null, tint = colors.success, size = 20.dp)
                    Text(
                        text = stringResource(R.string.onboarding_primer_allowed),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                }
                PermissionStatus.NotRequested -> NexaButton(
                    text = stringResource(R.string.onboarding_primer_allow),
                    onClick = onRequest,
                    modifier = Modifier.fillMaxWidth(),
                )
                PermissionStatus.Denied -> {
                    StatusNote(stringResource(R.string.onboarding_primer_not_allowed), deniedBody)
                    NexaButton(
                        text = stringResource(R.string.onboarding_primer_try_again),
                        onClick = onRequest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PermissionStatus.PermanentlyDenied -> {
                    StatusNote(
                        stringResource(R.string.onboarding_primer_not_allowed),
                        stringResource(R.string.onboarding_primer_permanently_denied),
                    )
                    NexaButton(
                        text = stringResource(R.string.onboarding_primer_open_settings),
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth(),
                        variant = NexaButtonVariant.Secondary,
                    )
                }
            }
        }
    }
}

/** "Not allowed" + why, with a neutral glyph (state is never colour alone). */
@Composable
private fun StatusNote(label: String, detail: String) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexaIcon(icon = NexaIcons.Warning, contentDescription = null, tint = colors.warning, size = 20.dp)
        Column {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
            Text(text = detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        }
    }
}

@Composable
private fun GateCard(@DrawableRes icon: Int, title: String, body: String, action: String, onAction: () -> Unit) {
    val colors = NexaTheme.colors
    NexaCard(modifier = Modifier.fillMaxWidth(), critical = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NexaIcon(icon = icon, contentDescription = null, tint = colors.warning)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
            }
        }
        NexaButton(
            text = action,
            onClick = onAction,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth(),
            variant = NexaButtonVariant.Secondary,
        )
    }
}

@Composable
private fun InfoRow(@DrawableRes icon: Int, title: String, body: String) {
    val colors = NexaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexaIcon(icon = icon, contentDescription = null, tint = colors.onSurfaceMuted)
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceMuted)
        }
    }
}

@Composable
private fun PillLabel(text: String) {
    val colors = NexaTheme.colors
    Text(
        text = text,
        modifier = Modifier
            .border(1.dp, colors.outline, RoundedCornerShape(percent = 50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceMuted,
    )
}

@NexaPreviews
@Composable
private fun PermissionsPrimerScreenPreview() {
    NexaTheme(reducedMotion = true) {
        PermissionsPrimerScreen(
            state = PermissionsPrimerUiState(
                firstRun = true,
                nearby = PermissionStatus.Denied,
                notifications = PermissionStatus.NotRequested,
                bluetoothOn = false,
            ),
            onAction = {},
            onRequestNearby = {},
            onRequestNotifications = {},
            onOpenAppSettings = {},
            onOpenBluetoothSettings = {},
            onOpenLocationSettings = {},
        )
    }
}
