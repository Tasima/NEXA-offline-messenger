// SafetyRoute - Entry point of Safety (message security, screen security, panic sign-out).
package com.asylo.nexa.feature.safety

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * Safety (blueprint 5.16; [SafetyScreen]).
 *
 * - MESSAGE SECURITY: Open / Trusted only radios in a selectableGroup with the three guard
 *   dialogs; "Verify someone" -> [onVerifySomeone]. Written with
 *   `settingsRepository.setMessagingSecurityMode` (the app applies it to DTN).
 * - SCREEN: Block screenshots (Standard default off; Ghost on and locked) ->
 *   `uiPreferences.setScreenSecurity` (the shell's ScreenSecurityEffect applies FLAG_SECURE).
 * - EMERGENCY: Panic sign-out with HoldToConfirmButton -> `SessionRepository.signOut(PANIC)`;
 *   "Doesn't erase messages; a full wipe isn't available yet." The shell switches to the
 *   signed-out graph by itself.
 * - COMING SOON rows with the Soon badge: Full wipe; App lock and duress PIN; Disappearing messages.
 */
@Composable
fun SafetyRoute(
    onBack: () -> Unit,
    onVerifySomeone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val features = LocalFeatureDependencies.current
    val viewModel: SafetyViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SafetyViewModel(
                    settings = features.settingsRepository,
                    networking = features.networkingRepository,
                    messaging = features.messagingRepository,
                    uiPreferences = features.uiPreferencesRepository,
                    session = features.sessionRepository,
                )
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    SafetyScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onVerifySomeone = onVerifySomeone,
        modifier = modifier,
    )
}
