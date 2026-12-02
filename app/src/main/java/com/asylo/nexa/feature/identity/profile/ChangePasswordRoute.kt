// ChangePasswordRoute - Entry point of Change password (Standard accounts only).
package com.asylo.nexa.feature.identity.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.asylo.nexa.R
import com.asylo.nexa.feature.stub.RouteStub

/**
 * Change password (blueprint 5.18; `ChangePasswordScreen.kt`).
 *
 * P5 builds:
 * - Three NexaSecureTextFields (current, new, confirm), never trimmed, never saved.
 * - Errors: IncorrectPassword -> current field; TooShort -> new field; mismatch -> confirm.
 * - Copy: "Passwords can't be recovered; there is no server."
 * - Data: `changeCurrentUserPassword`; on success [onDone] (the shell pops back to ProfileEdit).
 */
@Composable
fun ChangePasswordRoute(
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RouteStub(title = stringResource(R.string.stub_title_change_password), onBack = onBack, modifier = modifier)
}
