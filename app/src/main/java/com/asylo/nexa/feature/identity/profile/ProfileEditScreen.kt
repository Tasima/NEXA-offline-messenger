// ProfileEditScreen - Stateless Edit profile: photo, username with availability, names, security link.
package com.asylo.nexa.feature.identity.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.asylo.nexa.R
import com.asylo.nexa.core.designsystem.component.NexaButton
import com.asylo.nexa.core.designsystem.component.NexaButtonVariant
import com.asylo.nexa.core.designsystem.component.NexaConfirmDialog
import com.asylo.nexa.core.designsystem.component.NexaSnackbarHost
import com.asylo.nexa.core.designsystem.component.NexaTextField
import com.asylo.nexa.core.designsystem.component.NexaTopBar
import com.asylo.nexa.core.designsystem.component.PeerAvatar
import com.asylo.nexa.core.designsystem.component.SectionHeader
import com.asylo.nexa.core.designsystem.component.SettingsRow
import com.asylo.nexa.core.designsystem.component.SettingsTrailing
import com.asylo.nexa.core.designsystem.icon.NexaIcon
import com.asylo.nexa.core.designsystem.icon.NexaIcons
import com.asylo.nexa.core.designsystem.preview.NexaPreviews
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.domain.util.UsernamePolicy
import com.asylo.nexa.core.ui.rememberIdenticon

/** The three ViewModel-owned text fields of the form. */
class ProfileEditFields(val username: TextFieldState, val firstName: TextFieldState, val lastName: TextFieldState)

private val PhotoSize = 96.dp

@Composable
fun ProfileEditScreen(
    state: ProfileEditUiState,
    fields: ProfileEditFields,
    onAction: (ProfileEditAction) -> Unit,
    onPickPhoto: () -> Unit,
    onChangePassword: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = stringResource(R.string.identity_profile_title)
    if (state.isGhost) {
        GhostNotApplicableScreen(
            title = title,
            body = stringResource(R.string.identity_profile_ghost_body),
            onBack = { onAction(ProfileEditAction.Back) },
            modifier = modifier,
        )
        return
    }
    val colors = NexaTheme.colors
    Scaffold(
        modifier = modifier,
        topBar = {
            NexaTopBar(
                title = title,
                onNavigate = { onAction(ProfileEditAction.Back) },
                actions = {
                    NexaButton(
                        text = stringResource(R.string.identity_profile_save),
                        onClick = { onAction(ProfileEditAction.Save) },
                        variant = NexaButtonVariant.Text,
                        enabled = state.canSave,
                        loading = state.saving,
                    )
                },
            )
        },
        snackbarHost = { NexaSnackbarHost(snackbarHostState) },
        containerColor = colors.background,
        contentColor = colors.onSurface,
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.common_loading), color = colors.onSurfaceMuted)
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PhotoSection(state, onPickPhoto)
                    ProfileFields(state, fields)
                }
                SectionHeader(stringResource(R.string.identity_profile_security))
                SettingsRow(
                    title = stringResource(R.string.identity_profile_change_password),
                    icon = NexaIcons.Key,
                    trailing = SettingsTrailing.Chevron,
                    onClick = onChangePassword,
                    enabled = state.editable,
                )
            }
        }
    }
    if (state.showDiscardDialog) {
        NexaConfirmDialog(
            title = stringResource(R.string.identity_profile_discard_title),
            body = stringResource(R.string.identity_profile_discard_body),
            confirmLabel = stringResource(R.string.identity_profile_discard_confirm),
            dismissLabel = stringResource(R.string.identity_profile_keep_editing),
            onConfirm = { onAction(ProfileEditAction.ConfirmDiscard) },
            onDismiss = { onAction(ProfileEditAction.DismissDiscard) },
            destructive = true,
        )
    }
}

@Composable
private fun PhotoSection(state: ProfileEditUiState, onPickPhoto: () -> Unit) {
    val colors = NexaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // No photo: the account's identicon, seeded as on the You tab (IdenticonSeed.kt).
        val identicon = rememberIdenticon(state.avatarKeyHex.takeIf { state.photo == null })
        PeerAvatar(seed = identicon.seed, photo = state.photo, size = PhotoSize, modifier = identicon.modifier)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NexaButton(
                text = stringResource(R.string.identity_profile_change_photo),
                onClick = onPickPhoto,
                variant = NexaButtonVariant.Secondary,
                enabled = state.editable,
                loading = state.photoProcessing,
                leadingIcon = NexaIcons.PhotoCamera,
            )
            Text(
                text = stringResource(R.string.identity_profile_photo_note),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted,
            )
        }
    }
}

@Composable
private fun ProfileFields(state: ProfileEditUiState, fields: ProfileEditFields) {
    val colors = NexaTheme.colors
    NexaTextField(
        state = fields.username,
        label = stringResource(R.string.identity_profile_username),
        modifier = Modifier.fillMaxWidth(),
        supportingText = usernameSupportingText(state.usernameStatus),
        isError = state.usernameStatus.isError,
        enabled = state.editable,
        trailing = usernameTrailing(state.usernameStatus),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
    )
    NexaTextField(
        state = fields.firstName,
        label = stringResource(R.string.identity_profile_first_name),
        modifier = Modifier.fillMaxWidth(),
        supportingText = if (state.nameReserved) stringResource(R.string.identity_profile_name_reserved) else null,
        isError = state.nameReserved,
        enabled = state.editable,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
    NexaTextField(
        state = fields.lastName,
        label = stringResource(R.string.identity_profile_last_name),
        modifier = Modifier.fillMaxWidth(),
        enabled = state.editable,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NexaIcon(NexaIcons.Info, contentDescription = null, tint = colors.onSurfaceMuted, size = 20.dp)
        Text(
            text = stringResource(R.string.identity_profile_name_note),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceMuted,
        )
    }
}

@Composable
private fun usernameSupportingText(status: UsernameStatus): String? = when (status) {
    UsernameStatus.Unchanged -> null
    UsernameStatus.Checking -> stringResource(R.string.identity_profile_username_checking)
    UsernameStatus.Available -> stringResource(R.string.identity_profile_username_available)
    UsernameStatus.Taken -> stringResource(R.string.identity_profile_username_taken)
    UsernameStatus.Blank -> stringResource(R.string.identity_profile_username_blank)
    UsernameStatus.TooLong -> pluralStringResource(
        R.plurals.identity_profile_username_too_long,
        UsernamePolicy.MAX_LENGTH,
        UsernamePolicy.MAX_LENGTH,
    )
    UsernameStatus.Reserved -> stringResource(R.string.identity_profile_username_reserved)
    UsernameStatus.CheckFailed -> stringResource(R.string.identity_profile_username_check_failed)
}

/** Decorative: the supporting text always says the same thing in words. */
private fun usernameTrailing(status: UsernameStatus): (@Composable () -> Unit)? = when (status) {
    UsernameStatus.Checking -> {
        {
            if (!NexaTheme.motion.reduced) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = NexaTheme.colors.primary)
            }
        }
    }
    UsernameStatus.Available -> {
        { NexaIcon(NexaIcons.Check, contentDescription = null, tint = NexaTheme.colors.onSurfaceMuted) }
    }
    else -> null
}

@NexaPreviews
@Composable
private fun ProfileEditScreenPreview() {
    NexaTheme(reducedMotion = true) {
        ProfileEditScreen(
            state = ProfileEditUiState(loading = false, dirty = true, usernameStatus = UsernameStatus.Available),
            fields = ProfileEditFields(TextFieldState("amara2"), TextFieldState("Amara"), TextFieldState("Okafor")),
            onAction = {},
            onPickPhoto = {},
            onChangePassword = {},
        )
    }
}

@NexaPreviews
@Composable
private fun ProfileEditTakenPreview() {
    NexaTheme(reducedMotion = true) {
        ProfileEditScreen(
            state = ProfileEditUiState(loading = false, dirty = true, usernameStatus = UsernameStatus.Taken, nameReserved = true),
            fields = ProfileEditFields(TextFieldState("ben"), TextFieldState("ghost-1"), TextFieldState("")),
            onAction = {},
            onPickPhoto = {},
            onChangePassword = {},
        )
    }
}
