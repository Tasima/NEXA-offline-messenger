package com.asylo.nexa.data.network.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun theHandshakeReadsDecidesAndWritesThePeerRowInOneTransaction() {
        val handshake = body("private fun handleHandshake(")
        val record = handshake.indexOf("databaseRepository.recordHandshake(")
        assertTrue(record >= 0)
        // The decision is made inside recordHandshake's transaction, from the row it read.
        assertTrue(handshake.indexOf("HandshakeVisibilityRule.decide(") > record)
        assertFalse(handshake.contains("upsertPeerProfile("))
        // The flag follows the stored row.
        assertTrue(handshake.indexOf("state.markKeyChanged(remoteDeviceId)") > record)
    }

    @Test
    fun theHandshakeLeavesTheCatalogToThePeerWriteSync() {
        // A direct apply of the row read back could land after a Block saved meanwhile and show
        // the peer as OPEN again; recordHandshake announces the write instead (HandshakeRecordTest)
        // and PeerCatalogSync re-reads the row after each write, in order (PeerCatalogSyncTest).
        assertFalse(body("private fun handleHandshake(").contains("upsertPeerCatalog("))
        val sync = source.substringAfter("private val catalogSync = PeerCatalogSync(").substringBefore("\n    )")
        assertTrue(sync.contains("writes = databaseRepository.peerWrites"))
        assertTrue(sync.contains("apply = ::upsertPeerCatalog"))
        assertTrue(source.substringAfter("\n    init {").substringBefore("\n    }").contains("catalogSync.start(scope)"))
    }

    @Test
    fun visibilityAndTrustShowTheirWriteThroughTheSyncLock() {
        // Both show their write before returning, but as the row stored now and under the sync's
        // lock (PeerCatalogSyncTest): their own result could land after a later handshake's sync.
        assertTrue(body("override suspend fun setPeerVisibility(").contains("catalogSync.applyWritten(updated)"))
        assertTrue(body("override suspend fun trustPeerKey(").contains("catalogSync.applyWritten(trusted)"))
        // The sync is the only way into the catalog: nothing calls upsertPeerCatalog directly.
        assertEquals(0, Regex("""(?<!fun )upsertPeerCatalog\(""").findAll(source).count())
        assertEquals(1, Regex("""::upsertPeerCatalog\b""").findAll(source).count())
    }

    @Test
    fun everyCatalogLoadIsReconciledBeforeItIsPublished() {
        val load = body("private suspend fun loadPeersForOwner(")
        val read = load.indexOf("databaseRepository.getPeerProfiles(ownerId)")
        val reconcile = load.indexOf("accountKeys.reconcile(ownerId, persisted)")
        val ownerGuard = load.indexOf("if (cachedOwnerUserId != ownerId) return@reloadAll")
        val publish = load.indexOf("reconciled.rows.forEach")
        val flags = load.indexOf("reconciled.keyChanged.forEach(state::markKeyChanged)")
        assertTrue(read >= 0)
        assertTrue(reconcile > read)
        assertTrue(ownerGuard > reconcile)
        assertTrue(publish > ownerGuard)
        assertTrue(flags > publish)
        assertFalse(load.contains("persisted.filter"))
    }

    @Test
    fun aCatalogLoadReadsAndRefillsUnderTheSyncLock() {
        // Read outside the lock, a handshake synced between the read and the refill would be
        // overwritten by the older snapshot (PeerCatalogSyncTest).
        val load = body("private suspend fun loadPeersForOwner(")
        assertTrue(load.startsWith("ownerId: String) = catalogSync.reloadAll(ownerId) {"))
        assertTrue(load.indexOf("peerCatalog.clear()") > load.indexOf("databaseRepository.getPeerProfiles(ownerId)"))
    }

    @Test
    fun signInRestoreFallbackAndPreloadAllLoadThroughTheReconciledPath() {
        // State is reset first, so the flags the load raises are the new account's.
        val ownerChange = body("override suspend fun onActiveOwnerChanged(")
        assertTrue(ownerChange.indexOf("loadPeersForOwner(ownerId)") > ownerChange.indexOf("state.resetForOwnerChange()"))
        assertTrue(body("private suspend fun resolveOwnerUserId(").contains("loadPeersForOwner(it)"))
        assertTrue(body("private suspend fun preloadPersistedPeers(").contains("loadPeersForOwner(ownerId)"))
        // No other path fills the catalog from the database.
        assertEquals(1, Regex("getPeerProfiles\\(").findAll(source).count())
    }

    @Test
    fun trustReadsTheRowWithoutCachingTheOwner() {
        val wiring = source.substringAfter("private val accountKeys = AccountPeerKeys(").substringBefore("\n    )")
        assertTrue(wiring.contains("loadPeer = databaseRepository::findPeerProfile"))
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
