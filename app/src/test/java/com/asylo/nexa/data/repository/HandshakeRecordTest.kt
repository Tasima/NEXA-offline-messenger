package com.asylo.nexa.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.HandshakeVisibilityRule
import com.asylo.nexa.data.local.AppDatabase
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.concurrent.thread

/**
 * [DatabaseRepository.recordHandshake] against the real SQLite helper (Robolectric). Plain
 * Application: NexaApp would load libsodium.
 *
 * The race: a Block, Remove trust or trust saved on another thread while a handshake is between
 * reading the row and writing it. The test seam is the decide step, which runs between the two:
 * it starts that other write and gives it time to finish before returning.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class HandshakeRecordTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: DatabaseRepository

    @Before
    fun setUp() {
        resetSingleton()
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = AppDatabase.getDatabase(context)
        repo = DatabaseRepository(context)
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

    private fun row(visibility: PeerVisibility, key: ByteArray?, relay: Long = 7_000L) =
        db.upsertPeer(PEER, "Old name", "ep-0", 1_000, visibility, 1_500, key, "svc-0", "old-hash", OWNER, 1_200, relay)

    private fun stored(): PeerProfile = checkNotNull(db.getPeer(PEER, OWNER))

    /**
     * A handshake carrying [incoming]; [meanwhile] is written on another thread after the row was
     * read and before the handshake's own write.
     */
    private fun handshake(incoming: ByteArray?, storeKey: ByteArray? = incoming, meanwhile: (suspend () -> Unit)? = null) =
        runBlocking {
            var other: Thread? = null
            val record = repo.recordHandshake(PEER, OWNER, "Thandi", "ep-9", "svc-9", SEEN_AT) { existing ->
                val decision = HandshakeVisibilityRule.decide(existing?.visibility, existing?.publicKey, storeKey, incoming)
                if (meanwhile != null) {
                    other = thread { runBlocking { meanwhile() } }.also { it.join(RACE_WINDOW_MS) }
                }
                decision
            }
            other?.join(JOIN_TIMEOUT_MS)
            assertFalse("the other write finished", other?.isAlive ?: false)
            record
        }

    @Test
    fun a_block_saved_during_the_handshake_is_kept() {
        row(PeerVisibility.OPEN, K1)
        val record = handshake(K1) { repo.updatePeerVisibility(PEER, OWNER, PeerVisibility.BLOCKED) }

        assertEquals(PeerVisibility.OPEN, record.decision.visibility) // decided from the row before the block
        assertEquals(PeerVisibility.BLOCKED, stored().visibility)
        assertArrayEquals(K1, stored().publicKey)
        assertEquals("Thandi", stored().displayName) // the handshake's write is kept too
    }

    @Test
    fun trust_removed_during_the_handshake_stays_removed() {
        row(PeerVisibility.TRUSTED, K1)
        val record = handshake(K1) { repo.updatePeerVisibility(PEER, OWNER, PeerVisibility.OPEN) }

        assertEquals(PeerVisibility.TRUSTED, record.decision.visibility)
        assertEquals(PeerVisibility.OPEN, stored().visibility)
    }

    @Test
    fun trust_saved_during_the_handshake_keeps_the_trusted_key() {
        row(PeerVisibility.OPEN, K1)
        val record = handshake(K1) { repo.trustPeerKey(PEER, OWNER, K1) }

        assertEquals(PeerVisibility.OPEN, record.decision.visibility)
        assertEquals(PeerVisibility.TRUSTED, stored().visibility)
        assertArrayEquals(K1, stored().publicKey)
    }

    @Test
    fun a_new_peer_is_stored_open_with_the_handshake_fields() {
        val record = handshake(K1)

        assertEquals(PeerVisibility.OPEN, record.decision.visibility)
        val peer = stored()
        assertEquals(peer.visibility, record.peer?.visibility)
        assertEquals(PeerVisibility.OPEN, peer.visibility)
        assertEquals("Thandi", peer.displayName)
        assertEquals("ep-9", peer.lastEndpointId)
        assertEquals("svc-9", peer.serviceId)
        assertArrayEquals(K1, peer.publicKey)
        assertEquals(PeerProfile.computeIdentityFingerprint("Thandi", "svc-9", K1), peer.identityHash)
        assertEquals(SEEN_AT, peer.lastSeen)
        assertEquals(SEEN_AT, peer.handshakeTimestamp)
        assertEquals(SEEN_AT, peer.lastInteraction)
        assertEquals(0L, peer.lastRelayAttempt)
    }

    @Test
    fun an_existing_row_keeps_its_relay_attempt_and_trust_for_the_same_key() {
        row(PeerVisibility.TRUSTED, K1, relay = 4_242L)
        val record = handshake(K1)

        assertFalse(record.decision.keyChanged)
        assertEquals(PeerVisibility.TRUSTED, stored().visibility)
        assertEquals(4_242L, stored().lastRelayAttempt)
    }

    @Test
    fun a_new_key_drops_trust_and_a_missing_key_keeps_the_stored_one() {
        row(PeerVisibility.TRUSTED, K1)
        val changed = handshake(K2, storeKey = K1)
        assertTrue(changed.decision.keyChanged)
        assertEquals(PeerVisibility.OPEN, stored().visibility)
        assertArrayEquals(K2, stored().publicKey)

        handshake(incoming = null, storeKey = K2)
        assertArrayEquals(K2, stored().publicKey)
        assertEquals(PeerVisibility.OPEN, stored().visibility)
    }

    @Test
    fun blocked_stays_blocked_and_the_write_is_announced() = runBlocking {
        row(PeerVisibility.BLOCKED, K1)
        val seen = async(start = CoroutineStart.UNDISPATCHED) { repo.peerWrites.take(1).toList() }

        handshake(K2, storeKey = K1)

        assertEquals(PeerVisibility.BLOCKED, stored().visibility)
        assertEquals(listOf(PeerWrite(PEER, OWNER)), seen.await())
    }

    @Test
    fun another_owners_row_is_not_read_as_this_accounts() {
        db.upsertPeer(PEER, "B", null, 1, PeerVisibility.BLOCKED, null, K1, null, null, "owner-2", 1, 0)
        val record = handshake(K1)
        assertEquals(PeerVisibility.OPEN, record.decision.visibility)
        assertEquals(OWNER, stored().ownerUserId)
    }

    private companion object {
        const val OWNER = "owner-1"
        const val PEER = "peer-a"
        const val SEEN_AT = 9_000L
        /** How long the decide seam lets the other write run before the handshake writes. */
        const val RACE_WINDOW_MS = 500L
        const val JOIN_TIMEOUT_MS = 10_000L
        val K1 = ByteArray(32) { 1 }
        val K2 = ByteArray(32) { 2 }
    }
}
