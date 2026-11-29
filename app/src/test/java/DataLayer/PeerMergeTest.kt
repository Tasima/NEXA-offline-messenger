package DataLayer

import DataLayer.models.PeerVisibility
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeerMergeTest {

    private val key = byteArrayOf(1, 2, 3)

    private val handshake = PeerPatch(
        ownerUserId = "owner", deviceId = "dev", displayName = "Phone", lastEndpointId = "ep-1",
        lastSeen = 100, publicKey = key, handshakeTimestamp = 150, serviceId = "svc"
    )

    private val homeTap = PeerPatch(
        ownerUserId = "owner", deviceId = "dev", displayName = "Phone", lastEndpointId = "ep-2", lastSeen = 120
    )

    @Test
    fun firstSightingMatchesWhatTheOldFullRowWriteProduced() {
        val merged = PeerMerge.merge(null, handshake)

        assertEquals(PeerVisibility.OPEN, merged.visibility)
        assertEquals(0L, merged.lastRelayAttempt)
        assertEquals(150L, merged.lastInteraction) // max(lastSeen, handshake)
        assertEquals(100L, merged.lastSeen)
        assertEquals(PeerProfile.computeIdentityFingerprint("Phone", "svc", key), merged.identityHash)
        assertEquals("ep-1", merged.lastEndpointId)
    }

    @Test
    fun firstSightingWithNothingToFingerprintHasNoHash() {
        assertNull(PeerMerge.merge(null, PeerPatch(ownerUserId = "o", deviceId = "d", lastSeen = 1)).identityHash)
    }

    @Test
    fun omittedFieldsKeepStoredValues() {
        val stored = PeerMerge.merge(null, handshake.copy(visibility = PeerVisibility.TRUSTED, lastRelayAttempt = 77))

        val merged = PeerMerge.merge(stored, homeTap)

        assertArrayEquals(key, merged.publicKey)
        assertEquals(150L, merged.handshakeTimestamp)
        assertEquals("svc", merged.serviceId)
        assertEquals(PeerVisibility.TRUSTED, merged.visibility)
        assertEquals(77L, merged.lastRelayAttempt)
        assertEquals("ep-2", merged.lastEndpointId)
    }

    @Test
    fun differentKeyDropsTrustButSameKeyKeepsIt() {
        val trusted = PeerMerge.merge(null, handshake.copy(visibility = PeerVisibility.TRUSTED))

        assertEquals(PeerVisibility.TRUSTED, PeerMerge.merge(trusted, handshake.copy(publicKey = key.copyOf())).visibility)
        assertEquals(PeerVisibility.OPEN, PeerMerge.merge(trusted, handshake.copy(publicKey = byteArrayOf(6, 6))).visibility)
    }

    @Test
    fun blockedStaysBlockedEvenWithANewKey() {
        val blocked = PeerMerge.merge(null, handshake.copy(visibility = PeerVisibility.BLOCKED))
        assertEquals(PeerVisibility.BLOCKED, PeerMerge.merge(blocked, handshake.copy(publicKey = byteArrayOf(6, 6))).visibility)
    }

    @Test
    fun explicitVisibilityOverrides() {
        val stored = PeerMerge.merge(null, handshake)
        assertEquals(PeerVisibility.BLOCKED, PeerMerge.merge(stored, homeTap.copy(visibility = PeerVisibility.BLOCKED)).visibility)
    }

    @Test
    fun timestampsNeverMoveBackwards() {
        val stored = PeerMerge.merge(null, handshake)
        val older = PeerMerge.merge(stored, homeTap.copy(lastSeen = 10))
        assertEquals(100L, older.lastSeen)
        assertEquals(150L, older.lastInteraction)
    }

    @Test
    fun blankNameAndServiceCountAsMissing() {
        val stored = PeerMerge.merge(null, handshake)
        val merged = PeerMerge.merge(stored, homeTap.copy(displayName = " ", serviceId = ""))
        assertEquals("Phone", merged.displayName)
        assertEquals("svc", merged.serviceId)
    }

    @Test
    fun nameOnlyUpdateKeepsTheHandshakeFingerprint() {
        val stored = PeerMerge.merge(null, handshake)
        val merged = PeerMerge.merge(stored, homeTap.copy(displayName = "Renamed"))
        assertEquals(stored.identityHash, merged.identityHash)
        assertEquals("Renamed", merged.displayName)
    }

    @Test
    fun updateCarryingAKeyRecomputesTheFingerprintFromMergedValues() {
        val stored = PeerMerge.merge(null, homeTap)
        val newKey = byteArrayOf(9)
        val merged = PeerMerge.merge(stored, PeerPatch(ownerUserId = "owner", deviceId = "dev", lastSeen = 200, publicKey = newKey))
        assertEquals(PeerProfile.computeIdentityFingerprint("Phone", null, newKey), merged.identityHash)
    }

    @Test
    fun bothWriteOrdersEndWithTheHandshakeData() {
        val handshakeThenTap = PeerMerge.merge(PeerMerge.merge(null, handshake), homeTap)
        val tapThenHandshake = PeerMerge.merge(PeerMerge.merge(null, homeTap), handshake)

        listOf(handshakeThenTap, tapThenHandshake).forEach {
            assertArrayEquals(key, it.publicKey)
            assertEquals(150L, it.handshakeTimestamp)
            assertEquals("svc", it.serviceId)
        }
    }
}
