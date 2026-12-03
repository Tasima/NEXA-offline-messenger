package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerVisibility
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustTransitionTest {

    @Test
    fun became_trusted_needs_a_known_non_trusted_previous_value() {
        assertTrue(TrustTransition.becameTrusted(PeerVisibility.OPEN, PeerVisibility.TRUSTED))
        assertTrue(TrustTransition.becameTrusted(PeerVisibility.BLOCKED, PeerVisibility.TRUSTED))
        assertFalse(TrustTransition.becameTrusted(null, PeerVisibility.TRUSTED))
        assertFalse(TrustTransition.becameTrusted(PeerVisibility.TRUSTED, PeerVisibility.TRUSTED))
        assertFalse(TrustTransition.becameTrusted(PeerVisibility.OPEN, PeerVisibility.BLOCKED))
    }
}
