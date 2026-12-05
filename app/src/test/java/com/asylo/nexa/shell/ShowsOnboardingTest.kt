package com.asylo.nexa.shell

import com.asylo.nexa.core.domain.model.AccountType
import com.asylo.nexa.core.domain.model.SessionState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The single onboarding call site in NexaRoot: signed out, or signed in while GhostSetup holds it. */
class ShowsOnboardingTest {

    @Test
    fun signed_out_always_shows_onboarding() {
        assertTrue(showsOnboarding(SessionState.SignedOut, holdOnboarding = false))
        assertTrue(showsOnboarding(SessionState.SignedOut, holdOnboarding = true))
    }

    @Test
    fun signed_in_shows_onboarding_only_while_held() {
        val ghost = SessionState.SignedIn(account(type = AccountType.GHOST))
        assertTrue(showsOnboarding(ghost, holdOnboarding = true))
        assertFalse(showsOnboarding(ghost, holdOnboarding = false))
        assertFalse(showsOnboarding(SessionState.SignedIn(account()), holdOnboarding = false))
    }

    @Test
    fun loading_never_shows_onboarding() {
        assertFalse(showsOnboarding(SessionState.Loading, holdOnboarding = false))
        assertFalse(showsOnboarding(SessionState.Loading, holdOnboarding = true))
    }
}
