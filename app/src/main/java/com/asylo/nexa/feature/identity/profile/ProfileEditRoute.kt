// ProfileEditRoute - Entry point of Edit profile (Standard accounts only).
package com.asylo.nexa.feature.identity.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Edit profile (blueprint 5.17; `EditProfileScreen.kt`). Standard only: a Ghost restoring a saved
 * back stack must see NotAvailable here.
 *
 * P5 builds:
 * - Top bar with [Save] (enabled when dirty and valid); Back with unsaved changes -> Discard
 *   dialog, then [onBack].
 * - Photo 96 + "Change photo" (PhotoPicker ImageOnly; decode off main, centre-crop 256², JPEG 80)
 *   "Your photo stays on this phone. Peers never receive it." No "Remove photo".
 * - Username with availability excluding own ID; First / Last name ("sent in plain text to any
 *   NEXA device in range"); UsernamePolicy rejects names forming a Ghost handle.
 * - SECURITY: Change password -> [onChangePassword].
 * - Save: `updateCurrentUserProfile`, `networking.refreshLocalDisplayName()`,
 *   `session.refreshAccount()`, success snackbar, then back.
 */
@Composable
fun ProfileEditRoute(
    onBack: () -> Unit,
    onChangePassword: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_profile_edit), onBack = onBack, modifier = modifier)
}
