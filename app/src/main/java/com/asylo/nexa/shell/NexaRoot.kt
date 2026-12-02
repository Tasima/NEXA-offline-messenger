// NexaRoot - Top-level composable: picks the graph and theme from the session state.
package com.asylo.nexa.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.asylo.nexa.core.designsystem.theme.NexaIdentityMode
import com.asylo.nexa.core.designsystem.theme.NexaTheme
import com.asylo.nexa.core.designsystem.theme.ReducedMotionPreference
import com.asylo.nexa.core.designsystem.theme.rememberReducedMotion
import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.ReduceMotion
import com.asylo.nexa.core.domain.model.SessionState

/**
 * - Loading: a plain black screen (the splash screen stays on top meanwhile).
 * - SignedOut: `NexaTheme(Standard) { OnboardingGraph }`.
 * - SignedIn: `NexaTheme(Ghost if the account is Ghost) { key(userId) { MainGraph } }`, with screen
 *   security on for Ghost or when the user asked for it.
 */
@Composable
fun NexaRoot(
    authGate: AuthGateViewModel,
    modifier: Modifier = Modifier,
    deps: ShellDependencies = remember { ShellDependencies.fromAppModule() },
) {
    val session by authGate.session.collectAsStateWithLifecycle()
    val holdOnboarding by authGate.holdOnboarding.collectAsStateWithLifecycle()
    val reduceMotionPref by deps.uiPreferences.reduceMotion.collectAsStateWithLifecycle()
    val reducedMotion = rememberReducedMotion(reduceMotionPref.toDesignPreference())

    when (val current = session) {
        SessionState.Loading -> NexaTheme(reducedMotion = reducedMotion) {
            Box(modifier = modifier.fillMaxSize().background(NexaTheme.colors.background))
        }
        SessionState.SignedOut -> NexaTheme(NexaIdentityMode.Standard, reducedMotion) {
            OnboardingGraph(authGate = authGate, modifier = modifier)
        }
        // GhostSetup holds onboarding open across sign-in to show its Ready step.
        is SessionState.SignedIn -> if (holdOnboarding) {
            NexaTheme(NexaIdentityMode.Standard, reducedMotion) {
                OnboardingGraph(authGate = authGate, modifier = modifier)
            }
        } else {
            val account = current.account
            val ghost = account.type == AccountType.GHOST
            val screenSecurity by deps.uiPreferences.screenSecurity.collectAsStateWithLifecycle()
            ScreenSecurityEffect(enabled = ghost || screenSecurity)
            val mode = if (ghost) NexaIdentityMode.Ghost else NexaIdentityMode.Standard
            NexaTheme(mode, reducedMotion) {
                key(account.userId) {
                    MainGraph(account = account, authGate = authGate, deps = deps, modifier = modifier)
                }
            }
        }
    }
}

private fun ReduceMotion.toDesignPreference(): ReducedMotionPreference = when (this) {
    ReduceMotion.System -> ReducedMotionPreference.System
    ReduceMotion.On -> ReducedMotionPreference.On
    ReduceMotion.Off -> ReducedMotionPreference.Off
}
