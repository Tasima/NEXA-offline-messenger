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
import com.asylo.nexa.core.ui.SecureScreenEffect
import com.asylo.nexa.di.LocalFeatureDependencies

/**
 * - Loading: a plain black screen (the splash screen stays on top meanwhile).
 * - SignedOut, or SignedIn while GhostSetup holds onboarding open (its Ready step):
 *   `NexaTheme(Standard) { OnboardingGraph }`, from ONE call site so the graph (and its back
 *   stack, which is keyed by composition position) survives the sign-in.
 * - SignedIn: `NexaTheme(Ghost if the account is Ghost) { key(userId) { MainGraph } }`.
 *
 * Screen security is one shell request above both graphs: on for every Ghost session (held
 * onboarding included) and for a Standard user who turned on "Block screenshots". It is
 * reference-counted with GhostSetup's own request, so leaving GhostSetup never clears it.
 *
 * @param deps shell dependencies; built from [LocalFeatureDependencies] by default.
 */
@Composable
fun NexaRoot(
    authGate: AuthGateViewModel,
    modifier: Modifier = Modifier,
    deps: ShellDependencies = LocalFeatureDependencies.current.let { features ->
        remember(features) { ShellDependencies.from(features) }
    },
) {
    val session by authGate.session.collectAsStateWithLifecycle()
    val holdOnboarding by authGate.holdOnboarding.collectAsStateWithLifecycle()
    val reduceMotionPref by deps.uiPreferences.reduceMotion.collectAsStateWithLifecycle()
    val screenSecurity by deps.uiPreferences.screenSecurity.collectAsStateWithLifecycle()
    val reducedMotion = rememberReducedMotion(reduceMotionPref.toDesignPreference())

    val current = session
    val signedIn = current as? SessionState.SignedIn
    val ghost = signedIn?.account?.type == AccountType.GHOST
    SecureScreenEffect(enabled = signedIn != null && (ghost || screenSecurity))

    if (showsOnboarding(current, holdOnboarding)) {
        NexaTheme(NexaIdentityMode.Standard, reducedMotion) {
            OnboardingGraph(authGate = authGate, modifier = modifier)
        }
    } else if (signedIn != null) {
        val account = signedIn.account
        val mode = if (ghost) NexaIdentityMode.Ghost else NexaIdentityMode.Standard
        NexaTheme(mode, reducedMotion) {
            key(account.userId) {
                MainGraph(account = account, authGate = authGate, deps = deps, modifier = modifier)
            }
        }
    } else {
        NexaTheme(reducedMotion = reducedMotion) {
            Box(modifier = modifier.fillMaxSize().background(NexaTheme.colors.background))
        }
    }
}

/** Signed out, or signed in while GhostSetup keeps onboarding on screen for its Ready step (pure). */
internal fun showsOnboarding(session: SessionState, holdOnboarding: Boolean): Boolean =
    session is SessionState.SignedOut || (session is SessionState.SignedIn && holdOnboarding)

private fun ReduceMotion.toDesignPreference(): ReducedMotionPreference = when (this) {
    ReduceMotion.System -> ReducedMotionPreference.System
    ReduceMotion.On -> ReducedMotionPreference.On
    ReduceMotion.Off -> ReducedMotionPreference.Off
}
