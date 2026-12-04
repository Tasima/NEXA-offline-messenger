package com.asylo.nexa.data.local

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.StoredMessageEntity
import com.asylo.nexa.data.repository.DatabaseRepository
import com.asylo.nexa.data.repository.PeerWrite
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Plain Application: NexaApp would load libsodium, which is not available on the JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AppDatabaseQueriesTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        resetSingleton()
        db = AppDatabase.getDatabase(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() {
        db.close()
        resetSingleton()
    }

    /** AppDatabase is a process-wide singleton; each Robolectric test gets a fresh context. */
    private fun resetSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun message(
        id: String,
        sender: String,
        receiver: String,
        timestamp: Long,
        payloadType: Int = 1,
        owner: String = OWNER,
    ) = StoredMessageEntity(id, sender, receiver, payloadType, id.toByteArray(), timestamp, sender == LOCAL, owner)

    @Test
    fun conversation_withLimit_returnsNewestNAscending() {
        (1..10).forEach { i ->
            val outgoing = i % 2 == 0
            db.insertMessage(message("m$i", if (outgoing) LOCAL else PEER_A, if (outgoing) PEER_A else LOCAL, i * 100L))
        }
        db.insertMessage(message("other", PEER_B, LOCAL, 5_000))

        val limited = db.getConversationMessages(LOCAL, PEER_A, OWNER, 3)
        assertEquals(listOf("m8", "m9", "m10"), limited.map { it.messageId })

        val all = db.getConversationMessages(LOCAL, PEER_A, OWNER, null)
        assertEquals((1..10).map { "m$it" }, all.map { it.messageId })
    }

    @Test
    fun latestPerPeer_oneRowPerPeerNewestFirst_textOnly_ownerScoped() {
        db.insertMessage(message("a1", PEER_A, LOCAL, 100))
        db.insertMessage(message("a2", LOCAL, PEER_A, 300, payloadType = 0))
        db.insertMessage(message("b1", PEER_B, LOCAL, 200))
        db.insertMessage(message("b-bin", PEER_B, LOCAL, 900, payloadType = 4))
        db.insertMessage(message("c1", "peer-c", LOCAL, 999, owner = "someone-else"))

        val latest = db.getLatestMessagePerPeer(OWNER, LOCAL)

        assertEquals(listOf("a2", "b1"), latest.map { it.messageId })
    }

    @Test
    fun latestPerPeer_timestampTie_yieldsExactlyOneRow() {
        db.insertMessage(message("t1", PEER_A, LOCAL, 500))
        db.insertMessage(message("t2", LOCAL, PEER_A, 500, payloadType = 0))
        db.insertMessage(message("t0", PEER_A, LOCAL, 100))

        val latest = db.getLatestMessagePerPeer(OWNER, LOCAL)

        assertEquals(1, latest.size)
        // The most recently inserted of the tied rows wins.
        assertEquals("t2", latest.single().messageId)
    }

    @Test
    fun outgoingMessageTimes_onlyThisOwnersSentMessagesSinceTheCutoff() {
        db.insertMessage(message("sent-new", LOCAL, PEER_A, 5_000, payloadType = 0))
        db.insertMessage(message("sent-edge", LOCAL, PEER_B, 4_000, payloadType = 0))
        db.insertMessage(message("sent-old", LOCAL, PEER_A, 3_999, payloadType = 0))
        db.insertMessage(message("received", PEER_A, LOCAL, 6_000))
        db.insertMessage(message("other-account", LOCAL, PEER_A, 7_000, payloadType = 0, owner = "someone-else"))

        val times = db.getOutgoingMessageTimes(OWNER, LOCAL, sinceMillis = 4_000)

        assertEquals(mapOf("sent-new" to 5_000L, "sent-edge" to 4_000L), times)
    }

    @Test
    fun updatePeerVisibility_preservesEveryOtherField() {
        val key = byteArrayOf(1, 2, 3)
        db.upsertPeer(
            deviceId = PEER_A,
            displayName = "Alice",
            lastEndpoint = "ep-1",
            lastSeen = 1_111,
            visibility = PeerVisibility.OPEN,
            handshakeTimestamp = 2_222,
            publicKey = key,
            serviceId = "svc",
            identityHash = "hash",
            ownerUserId = OWNER,
            lastInteraction = 3_333,
            lastRelayAttempt = 4_444,
        )

        val updated = runBlocking {
            DatabaseRepository(ApplicationProvider.getApplicationContext())
                .updatePeerVisibility(PEER_A, OWNER, PeerVisibility.TRUSTED)
        }!!

        assertEquals(PeerVisibility.TRUSTED, updated.visibility)
        assertEquals("Alice", updated.displayName)
        assertEquals("ep-1", updated.lastEndpointId)
        assertEquals(1_111, updated.lastSeen)
        assertEquals(2_222L, updated.handshakeTimestamp)
        assertArrayEquals(key, updated.publicKey)
        assertEquals("svc", updated.serviceId)
        assertEquals("hash", updated.identityHash)
        assertEquals(3_333, updated.lastInteraction)
        assertEquals(4_444, updated.lastRelayAttempt)
    }

    @Test
    fun updatePeerVisibility_unknownPeerOrOtherOwner_isNull() {
        db.upsertPeer(PEER_A, "A", null, 1, PeerVisibility.OPEN, null, null, null, null, OWNER, 1, 0)
        assertNull(db.updatePeerVisibility(PEER_B, OWNER, PeerVisibility.BLOCKED))
        assertNull(db.updatePeerVisibility(PEER_A, "someone-else", PeerVisibility.BLOCKED))
        assertEquals(PeerVisibility.OPEN, db.getPeer(PEER_A, OWNER)!!.visibility)
    }

    @Test
    fun trustPeerKey_pinsTheComparedKeyAndRecomputesTheHash_keepingEveryOtherField() {
        val old = byteArrayOf(1, 2, 3)
        val compared = byteArrayOf(4, 5, 6)
        db.upsertPeer(PEER_A, "Alice", "ep-1", 1_111, PeerVisibility.OPEN, 2_222, old, "svc", "old-hash", OWNER, 3_333, 4_444)
        val repo = DatabaseRepository(ApplicationProvider.getApplicationContext())

        val trusted = runBlocking { repo.trustPeerKey(PEER_A, OWNER, compared) }!!

        assertEquals(PeerVisibility.TRUSTED, trusted.visibility)
        assertArrayEquals(compared, trusted.publicKey)
        assertEquals(PeerProfile.computeIdentityFingerprint("Alice", "svc", compared), trusted.identityHash)
        assertEquals("Alice", trusted.displayName)
        assertEquals("ep-1", trusted.lastEndpointId)
        assertEquals(1_111, trusted.lastSeen)
        assertEquals(2_222L, trusted.handshakeTimestamp)
        assertEquals("svc", trusted.serviceId)
        assertEquals(3_333, trusted.lastInteraction)
        assertEquals(4_444, trusted.lastRelayAttempt)
        assertArrayEquals(compared, db.getPeer(PEER_A, OWNER)!!.publicKey)
    }

    @Test
    fun trustPeerKey_withTheStoredKey_keepsTheStoredHash() {
        val key = byteArrayOf(1, 2, 3)
        db.upsertPeer(PEER_A, "Alice", null, 1, PeerVisibility.OPEN, null, key, null, "kept-hash", OWNER, 1, 0)

        val trusted = db.trustPeerKey(PEER_A, OWNER, key.copyOf())!!

        assertEquals(PeerVisibility.TRUSTED, trusted.visibility)
        assertEquals("kept-hash", trusted.identityHash)
    }

    @Test
    fun trustPeerKey_unknownPeerOrOtherOwner_isNullAndWritesNothing() = runBlocking {
        db.upsertPeer(PEER_A, "A", null, 1, PeerVisibility.OPEN, null, byteArrayOf(1), null, null, OWNER, 1, 0)
        val repo = DatabaseRepository(ApplicationProvider.getApplicationContext())
        val seen = async(start = CoroutineStart.UNDISPATCHED) { repo.peerWrites.take(1).toList() }

        assertNull(repo.trustPeerKey(PEER_B, OWNER, byteArrayOf(9)))
        assertNull(repo.trustPeerKey(PEER_A, "someone-else", byteArrayOf(9)))
        assertEquals(PeerVisibility.OPEN, db.getPeer(PEER_A, OWNER)!!.visibility)
        assertArrayEquals(byteArrayOf(1), db.getPeer(PEER_A, OWNER)!!.publicKey)

        // Only a real write is announced.
        repo.trustPeerKey(PEER_A, OWNER, byteArrayOf(9))
        assertEquals(listOf(PeerWrite(PEER_A, OWNER)), withTimeout(5_000) { seen.await() })
    }

    @Test
    fun findPeerProfile_readsTheOwnersRowWithoutCachingTheOwner() = runBlocking {
        db.upsertPeer(PEER_A, "A", null, 1, PeerVisibility.OPEN, null, byteArrayOf(1), null, null, OWNER, 1, 0)
        val repo = DatabaseRepository(ApplicationProvider.getApplicationContext())
        repo.setActiveOwnerUserId(null) // signed out while the read is in flight

        assertEquals(PEER_A, repo.findPeerProfile(PEER_A, " $OWNER ")!!.deviceId)
        assertNull(repo.findPeerProfile(PEER_A, "someone-else"))
        assertNull(repo.findPeerProfile(PEER_B, OWNER))

        // getPeerProfile would have made OWNER the active owner again (blueprint 6.4).
        assertNull(repo.getActiveOwnerUserId())
    }

    @Test
    fun ownerScopedReadsAndWrites_neverMakeASignedOutOwnerActiveAgain() = runBlocking {
        val repo = DatabaseRepository(ApplicationProvider.getApplicationContext())
        repo.setActiveOwnerUserId(null) // signed out while these are still in flight

        // A send in the app scope: save, then the history read.
        assertTrue(repo.saveMessage(message("m1", LOCAL, PEER_A, 100), " $OWNER "))
        assertEquals(listOf("m1"), repo.getConversationMessages(LOCAL, PEER_A, " $OWNER ").map { it.messageId })
        // A handshake, a catalog reload and the cache trims.
        repo.upsertPeerProfile(deviceId = PEER_A, displayName = null, lastEndpointId = null, ownerUserId = OWNER)
        assertEquals(PEER_A, repo.getPeerProfile(PEER_A, OWNER)!!.deviceId)
        assertEquals(1, repo.getPeerProfiles(OWNER).size)
        assertTrue(repo.getTrustedPeers(OWNER).isEmpty())
        repo.cleanupOldPeers(OWNER)
        repo.cleanupConversationCache(OWNER, LOCAL)

        assertNull(repo.getActiveOwnerUserId())
        // Signing in still sets it.
        repo.setActiveOwnerUserId(OWNER)
        assertEquals(OWNER, repo.getActiveOwnerUserId())
    }

    @Test
    fun peerWrites_announceEveryPeerRowWrittenWithItsTrimmedOwner() = runBlocking {
        val repo = DatabaseRepository(ApplicationProvider.getApplicationContext())
        val seen = async(start = CoroutineStart.UNDISPATCHED) { repo.peerWrites.take(3).toList() }

        // Find device's "Save & message anyway" path.
        repo.upsertPeerProfile(deviceId = PEER_A, displayName = null, lastEndpointId = null, ownerUserId = " $OWNER ")
        repo.markPeerTrusted(PEER_B, "B", null, null, null, OWNER)
        assertNull(repo.updatePeerVisibility("unknown", OWNER, PeerVisibility.BLOCKED))
        repo.updatePeerVisibility(PEER_A, OWNER, PeerVisibility.BLOCKED)

        assertEquals(
            listOf(PeerWrite(PEER_A, OWNER), PeerWrite(PEER_B, OWNER), PeerWrite(PEER_A, OWNER)),
            withTimeout(5_000) { seen.await() },
        )
        assertEquals(PeerVisibility.BLOCKED, db.getPeer(PEER_A, OWNER)!!.visibility)
    }

    @Test
    fun resetLegacyTrust_turnsOnlyTrustedIntoOpen() {
        db.upsertPeer(PEER_A, "A", null, 1, PeerVisibility.TRUSTED, null, null, null, null, OWNER, 1, 0)
        db.upsertPeer(PEER_B, "B", null, 1, PeerVisibility.BLOCKED, null, null, null, null, OWNER, 1, 0)
        db.upsertPeer("peer-c", "C", null, 1, PeerVisibility.TRUSTED, null, null, null, null, "other", 1, 0)

        assertEquals(2, db.resetLegacyTrust())

        assertEquals(PeerVisibility.OPEN, db.getPeer(PEER_A, OWNER)!!.visibility)
        assertEquals(PeerVisibility.BLOCKED, db.getPeer(PEER_B, OWNER)!!.visibility)
        assertEquals(PeerVisibility.OPEN, db.getPeer("peer-c", "other")!!.visibility)
        assertEquals(0, db.resetLegacyTrust())
    }

    @Test
    fun isUsernameAvailable_allowsTheExcludedOwner() = runBlocking {
        val repo = DatabaseRepository(ApplicationProvider.getApplicationContext())
        val user = com.asylo.nexa.core.domain.model.UserEntity(id = "u-1", username = "dana", passwordHash = "x")
        assertTrue(db.insertUser(user))
        assertEquals(false, repo.isUsernameAvailable("dana"))
        assertEquals(false, repo.isUsernameAvailable(" dana ", excludeUserId = "u-2"))
        assertEquals(true, repo.isUsernameAvailable("dana", excludeUserId = "u-1"))
        assertEquals(true, repo.isUsernameAvailable("erin"))
    }

    private companion object {
        const val OWNER = "owner-1"
        const val LOCAL = "local-dev"
        const val PEER_A = "peer-a"
        const val PEER_B = "peer-b"
    }
}
