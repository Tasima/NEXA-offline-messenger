package com.asylo.nexa.data.network.nearby

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * NearbyService needs Play services, so it can't run on the JVM (see NearbyServiceLoggingTest).
 * The trust logic lives in HandshakeVisibilityRule / PeerKeyRules / AccountPeerKeys and is tested
 * there; this guards that NearbyService actually routes through it.
 */
class NearbyServiceTrustWiringTest {

    private val source: String by lazy {
        val relative = "src/main/java/com/asylo/nexa/data/network/nearby/NearbyService.kt"
        listOf(File(relative), File("app/$relative")).first { it.isFile }.readText().replace("\r\n", "\n")
    }

    private fun body(signature: String): String = source.substringAfter(signature).substringBefore("\n    }")

    @Test
    fun theHandshakeComparesTheAccountKeyAndTheStoreKeySeparately() {
        val handshake = body("private fun handleHandshake(")
        assertTrue(handshake.contains("accountKey = existing?.publicKey"))
        assertTrue(handshake.contains("deviceStoreKey = storedKey"))
        assertTrue(handshake.contains("HandshakeVisibilityRule.revokesDeviceKey(storedKey, publicKey)"))
    }

    @Test
    fun anAccountBecomingActiveIsReconciledAfterItsPeersLoad() {
        val ownerChange = body("override suspend fun onActiveOwnerChanged(")
        val load = ownerChange.indexOf("loadPeersForOwner(ownerId)")
        val reconcile = ownerChange.indexOf("reconcilePeerKeys(ownerId)")
        assertTrue(load >= 0)
        assertTrue(reconcile > load)
        val reconcileBody = body("private suspend fun reconcilePeerKeys(")
        assertTrue(reconcileBody.contains("accountKeys.reconcile(ownerId"))
        assertTrue(reconcileBody.contains("state::markKeyChanged"))
    }

    @Test
    fun trustIsOnlySetThroughTheKeyPinningPath() {
        val setVisibility = body("override suspend fun setPeerVisibility(")
        assertTrue(setVisibility.contains("if (visibility == PeerVisibility.TRUSTED) return null"))
        val trust = body("override suspend fun trustPeerKey(")
        assertTrue(trust.contains("accountKeys.trust(deviceId, ownerId, comparedKey)"))
        assertTrue(trust.contains("state.clearKeyChanged(deviceId)"))
    }
}
