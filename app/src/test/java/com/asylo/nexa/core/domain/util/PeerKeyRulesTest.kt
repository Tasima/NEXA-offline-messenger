package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private val K1 = byteArrayOf(1, 2, 3)
private val K2 = byteArrayOf(9, 9, 9)
private val K3 = byteArrayOf(7, 7, 7)

class HandshakeVisibilityRuleTest {

    private fun decide(existing: PeerVisibility?, account: ByteArray?, store: ByteArray?, incoming: ByteArray?) =
        HandshakeVisibilityRule.decide(existing, accountKey = account, deviceStoreKey = store, incomingKey = incoming)

    @Test
    fun `new peer is open`() {
        val d = decide(null, null, null, K1)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertFalse(d.keyChanged)
        assertTrue(d.keyToPersist!!.contentEquals(K1))
    }

    @Test
    fun `a new peer for this account is open even when the store holds a different key`() {
        val d = decide(null, null, K1, K2)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
    }

    @Test
    fun `blocked stays blocked even on key change`() {
        val d = decide(PeerVisibility.BLOCKED, K1, K1, K2)
        assertEquals(PeerVisibility.BLOCKED, d.visibility)
        assertTrue(d.keyChanged)
        assertTrue(d.keyToPersist!!.contentEquals(K2))
    }

    @Test
    fun `trusted drops to open on key change`() {
        val d = decide(PeerVisibility.TRUSTED, K1, K1, K2)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
        assertTrue(d.keyToPersist!!.contentEquals(K2))
    }

    @Test
    fun `account row K1 and store K2 learnt while signed out - K2 arriving removes trust`() {
        // The store already holds K2, so store and incoming agree; the account only ever saw K1.
        val d = decide(PeerVisibility.TRUSTED, K1, K2, K2)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
        assertTrue(d.keyToPersist!!.contentEquals(K2))
    }

    @Test
    fun `account key matches but the store differs - still a key change for trust`() {
        val d = decide(PeerVisibility.TRUSTED, K1, K2, K1)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
    }

    @Test
    fun `an open row with a stale account key is flagged but stays open`() {
        val d = decide(PeerVisibility.OPEN, K1, K2, K2)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
    }

    @Test
    fun `trusted without any key drops when a key appears, reported as a key change`() {
        val d = decide(PeerVisibility.TRUSTED, null, null, K1)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
    }

    @Test
    fun `trusted without an account key drops even when the store already holds that key`() {
        // The reset is flagged, so the trust UI explains why the Trusted badge went away.
        val d = decide(PeerVisibility.TRUSTED, null, K1, K1)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
        assertTrue(d.keyToPersist!!.contentEquals(K1))
    }

    @Test
    fun `an open row receiving its first key is not a key change`() {
        val d = decide(PeerVisibility.OPEN, null, K1, K1.copyOf())
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertFalse(d.keyChanged)
    }

    @Test
    fun `a trusted row without a key and no incoming key keeps its state quietly`() {
        val d = decide(PeerVisibility.TRUSTED, null, K1, null)
        assertEquals(PeerVisibility.TRUSTED, d.visibility)
        assertFalse(d.keyChanged)
        assertNull(d.keyToPersist)
    }

    @Test
    fun `same key everywhere keeps trust`() {
        val d = decide(PeerVisibility.TRUSTED, K1, K1.copyOf(), K1.copyOf())
        assertEquals(PeerVisibility.TRUSTED, d.visibility)
        assertFalse(d.keyChanged)
    }

    @Test
    fun `account key matches and the store is empty - trust kept`() {
        val d = decide(PeerVisibility.TRUSTED, K1, null, K1.copyOf())
        assertEquals(PeerVisibility.TRUSTED, d.visibility)
        assertFalse(d.keyChanged)
    }

    @Test
    fun `a missing incoming key never erases the account key and keeps trust`() {
        val d = decide(PeerVisibility.TRUSTED, K1, K1, null)
        assertEquals(PeerVisibility.TRUSTED, d.visibility)
        assertSame(K1, d.keyToPersist)
        assertFalse(d.keyChanged)
    }

    @Test
    fun `a missing incoming key never copies the store key into the account row`() {
        val d = decide(PeerVisibility.OPEN, null, K2, null)
        assertNull(d.keyToPersist)
        assertFalse(d.keyChanged)
    }

    @Test
    fun `the store is revoked only when it held a different key`() {
        assertTrue(HandshakeVisibilityRule.revokesDeviceKey(K1, K2))
        assertFalse(HandshakeVisibilityRule.revokesDeviceKey(K1, K1.copyOf()))
        assertFalse(HandshakeVisibilityRule.revokesDeviceKey(null, K2))
        assertFalse(HandshakeVisibilityRule.revokesDeviceKey(K1, null))
    }
}

class PeerKeyRulesTest {

    private fun row(id: String, visibility: PeerVisibility, key: ByteArray?) = PeerProfile(
        deviceId = id,
        displayName = null,
        lastEndpointId = null,
        lastSeen = 0L,
        visibility = visibility,
        handshakeTimestamp = null,
        publicKey = key,
        serviceId = null,
        identityHash = null,
        ownerUserId = "owner",
        lastInteraction = 0L,
        lastRelayAttempt = 0L,
    )

    @Test
    fun `reconcile reports every row whose key differs from the store and drops only trust`() {
        val store = mapOf("t" to K2, "o" to K2, "b" to K2, "same" to K1, "no-row-key" to K1)
        val rows = listOf(
            row("t", PeerVisibility.TRUSTED, K1),
            row("o", PeerVisibility.OPEN, K1),
            row("b", PeerVisibility.BLOCKED, K1),
            row("same", PeerVisibility.TRUSTED, K1.copyOf()),
            row("no-row-key", PeerVisibility.TRUSTED, null),
            row("no-store-key", PeerVisibility.TRUSTED, K1),
        )

        val found = PeerKeyRules.reconcile(rows) { store[it] }

        assertEquals(
            listOf(
                PeerKeyRules.KeyMismatch("t", dropTrust = true),
                PeerKeyRules.KeyMismatch("o", dropTrust = false),
                PeerKeyRules.KeyMismatch("b", dropTrust = false),
            ),
            found,
        )
    }

    @Test
    fun `a row trusted for the store key needs no reconciliation`() {
        assertTrue(PeerKeyRules.reconcile(listOf(row("t", PeerVisibility.TRUSTED, K2))) { K2.copyOf() }.isEmpty())
    }

    @Test
    fun `trusted sends need the account key to be the store key`() {
        assertTrue(PeerKeyRules.isTrustedKeyCurrent(K1, K1.copyOf()))
        assertFalse(PeerKeyRules.isTrustedKeyCurrent(K1, K2))
        assertFalse(PeerKeyRules.isTrustedKeyCurrent(null, K2))
        assertFalse(PeerKeyRules.isTrustedKeyCurrent(K1, null))
        assertFalse(PeerKeyRules.isTrustedKeyCurrent(null, null))
    }

    @Test
    fun `the key to trust is the shown key while it still has the compared fingerprint`() {
        // Shown key = store first: the account row's older K1 is not what was compared.
        assertSame(K2, PeerKeyRules.keyToTrust(K1, K2, KeyFingerprint.of(K2)))
        // No store key: the account key is what the screen showed.
        assertSame(K1, PeerKeyRules.keyToTrust(K1, null, KeyFingerprint.of(K1)))
        // The store moved on after the comparison.
        assertNull(PeerKeyRules.keyToTrust(K1, K3, KeyFingerprint.of(K2)))
        // The account key alone never satisfies a comparison made against the store key.
        assertNull(PeerKeyRules.keyToTrust(K1, K2, KeyFingerprint.of(K1)))
        assertNull(PeerKeyRules.keyToTrust(null, null, KeyFingerprint.of(K1)))
        assertNull(PeerKeyRules.keyToTrust(null, ByteArray(0), KeyFingerprint.of(ByteArray(0))))
    }

    @Test
    fun `same key and differs treat absence explicitly`() {
        assertTrue(PeerKeyRules.sameKey(null, null))
        assertTrue(PeerKeyRules.sameKey(K1, K1.copyOf()))
        assertFalse(PeerKeyRules.sameKey(K1, null))
        assertFalse(PeerKeyRules.sameKey(null, K1))
        assertFalse(PeerKeyRules.sameKey(K1, K2))
        assertFalse(PeerKeyRules.differs(K1, null))
        assertTrue(PeerKeyRules.differs(K1, K2))
    }
}
