package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.util.KeyFingerprint
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.Executors

/** In-memory peers table and key store; the writes behave like DatabaseRepository's. */
class AccountPeerKeysTest {

    private val k1 = ByteArray(32) { 1 }
    private val k2 = ByteArray(32) { 2 }
    private val k3 = ByteArray(32) { 3 }

    private val store = mutableMapOf<String, ByteArray>()
    private val rows = mutableMapOf<String, PeerProfile>()
    private val trustWrites = mutableListOf<Pair<String, ByteArray>>()
    private val visibilityWrites = mutableListOf<Pair<String, PeerVisibility>>()

    /** Runs inside the trust write, e.g. a handshake storing a new key meanwhile. */
    private var duringTrustWrite: () -> Unit = {}

    private val keys = AccountPeerKeys(
        deviceStoreKey = { store[it]?.copyOf() },
        loadPeer = { id, owner -> rows[id]?.takeIf { it.ownerUserId == owner } },
        writeVisibility = { id, owner, visibility ->
            visibilityWrites += id to visibility
            rows[id]?.takeIf { it.ownerUserId == owner }?.copy(visibility = visibility)?.also { rows[id] = it }
        },
        writeTrust = { id, owner, key ->
            trustWrites += id to key
            duringTrustWrite()
            rows[id]?.takeIf { it.ownerUserId == owner }
                ?.copy(visibility = PeerVisibility.TRUSTED, publicKey = key)
                ?.also { rows[id] = it }
        },
    )

    private fun row(id: String, visibility: PeerVisibility, key: ByteArray?, owner: String = OWNER) =
        PeerProfile(id, "Name", null, 1L, visibility, 2L, key, null, "hash", owner, 3L, 0L).also { rows[id] = it }

    @Test
    fun trusting_stores_the_compared_key_when_the_row_held_another() = runTest {
        row(PEER, PeerVisibility.OPEN, k1)
        store[PEER] = k2 // learnt while this account was signed out; the screen showed K2

        val trusted = keys.trust(PEER, OWNER, KeyFingerprint.of(k2))!!

        assertEquals(PeerVisibility.TRUSTED, trusted.visibility)
        assertArrayEquals(k2, trusted.publicKey)
        assertArrayEquals(k2, rows[PEER]!!.publicKey)
        assertEquals(PeerVisibility.TRUSTED, rows[PEER]!!.visibility)
    }

    @Test
    fun the_trusted_row_survives_the_next_sign_in_reconciliation() = runTest {
        row(PEER, PeerVisibility.OPEN, k1)
        store[PEER] = k2
        keys.trust(PEER, OWNER, KeyFingerprint.of(k2))!!

        val result = keys.reconcile(OWNER, rows.values.toList())

        assertTrue(result.keyChanged.isEmpty())
        assertTrue(result.untrusted.isEmpty())
        assertEquals(PeerVisibility.TRUSTED, rows[PEER]!!.visibility)
        assertTrue(visibilityWrites.isEmpty())
    }

    @Test
    fun trusting_fails_when_the_key_store_changed_after_the_comparison() = runTest {
        row(PEER, PeerVisibility.OPEN, k1)
        store[PEER] = k3 // the person compared K2, a handshake has since stored K3

        assertNull(keys.trust(PEER, OWNER, KeyFingerprint.of(k2)))

        assertTrue(trustWrites.isEmpty())
        assertEquals(PeerVisibility.OPEN, rows[PEER]!!.visibility)
    }

    @Test
    fun a_key_stored_while_saving_withdraws_the_trust() = runTest {
        row(PEER, PeerVisibility.OPEN, k1)
        store[PEER] = k2
        duringTrustWrite = { store[PEER] = k3 }

        assertNull(keys.trust(PEER, OWNER, KeyFingerprint.of(k2)))

        assertEquals(listOf(PEER to PeerVisibility.OPEN), visibilityWrites)
        assertEquals(PeerVisibility.OPEN, rows[PEER]!!.visibility)
    }

    @Test
    fun a_blocked_peer_whose_key_moves_while_saving_stays_blocked() = runTest {
        row(PEER, PeerVisibility.BLOCKED, k2)
        store[PEER] = k2
        duringTrustWrite = { store.remove(PEER) } // revoked mid-handshake

        assertNull(keys.trust(PEER, OWNER, KeyFingerprint.of(k2)))

        assertEquals(PeerVisibility.BLOCKED, rows[PEER]!!.visibility)
    }

    @Test
    fun without_a_store_key_the_row_key_shown_can_be_trusted() = runTest {
        row(PEER, PeerVisibility.OPEN, k1)

        val trusted = keys.trust(PEER, OWNER, KeyFingerprint.of(k1))!!

        assertArrayEquals(k1, trusted.publicKey)
        assertEquals(PeerVisibility.TRUSTED, trusted.visibility)
    }

    @Test
    fun trusting_needs_this_accounts_row() = runTest {
        row(PEER, PeerVisibility.OPEN, k1, owner = "someone-else")
        store[PEER] = k1

        assertNull(keys.trust(PEER, OWNER, KeyFingerprint.of(k1)))
        assertTrue(trustWrites.isEmpty())
    }

    @Test
    fun sign_in_reconciliation_flags_stale_rows_and_drops_only_trust() = runTest {
        row("trusted", PeerVisibility.TRUSTED, k1)
        row("open", PeerVisibility.OPEN, k1)
        row("blocked", PeerVisibility.BLOCKED, k1)
        row("current", PeerVisibility.TRUSTED, k2)
        row("no-store-key", PeerVisibility.TRUSTED, k1)
        row("no-row-key", PeerVisibility.TRUSTED, null)
        listOf("trusted", "open", "blocked", "current", "no-row-key").forEach { store[it] = k2 }

        val result = keys.reconcile(OWNER, rows.values.toList())

        assertEquals(setOf("trusted", "open", "blocked"), result.keyChanged.toSet())
        assertEquals(listOf("trusted" to PeerVisibility.OPEN), visibilityWrites)
        assertEquals(listOf("trusted"), result.untrusted.map { it.deviceId })
        assertEquals(PeerVisibility.OPEN, rows["trusted"]!!.visibility)
        assertEquals(PeerVisibility.BLOCKED, rows["blocked"]!!.visibility)
        assertEquals(PeerVisibility.TRUSTED, rows["current"]!!.visibility)
        // The row keeps its own key: only a handshake or a new comparison replaces it.
        assertArrayEquals(k1, rows["trusted"]!!.publicKey)
    }

    @Test
    fun reconciliation_returns_the_rows_to_publish_as_stored_afterwards() = runTest {
        row("trusted", PeerVisibility.TRUSTED, k1)
        row("current", PeerVisibility.TRUSTED, k2)
        row("open", PeerVisibility.OPEN, k1)
        row("other-owner", PeerVisibility.TRUSTED, k1, owner = "someone-else")
        listOf("trusted", "current", "open", "other-owner").forEach { store[it] = k2 }

        val result = keys.reconcile(OWNER, rows.values.toList())

        // The catalog gets the untrusted row as written, never the stale TRUSTED copy it was read as.
        val published = result.rows.associate { it.deviceId to it.visibility }
        assertEquals(
            mapOf("trusted" to PeerVisibility.OPEN, "current" to PeerVisibility.TRUSTED, "open" to PeerVisibility.OPEN),
            published,
        )
    }

    @Test
    fun reconciliation_ignores_other_owners_rows() = runTest {
        row(PEER, PeerVisibility.TRUSTED, k1, owner = "someone-else")
        store[PEER] = k2

        val result = keys.reconcile(OWNER, rows.values.toList())

        assertTrue(result.keyChanged.isEmpty())
        assertTrue(visibilityWrites.isEmpty())
        assertTrue(result.rows.isEmpty())
    }

    @Test
    fun an_unreadable_store_key_skips_only_that_row() = runTest {
        val partial = AccountPeerKeys(
            deviceStoreKey = { id -> if (id == "broken") error("keystore unavailable") else k2 },
            loadPeer = { _, _ -> null },
            writeVisibility = { id, _, visibility -> rows[id]!!.copy(visibility = visibility).also { rows[id] = it } },
            writeTrust = { _, _, _ -> null },
        )
        row("broken", PeerVisibility.TRUSTED, k1)
        row("stale", PeerVisibility.TRUSTED, k1)

        val result = partial.reconcile(OWNER, rows.values.toList())

        assertEquals(listOf("stale"), result.keyChanged)
        assertEquals(PeerVisibility.TRUSTED, rows["broken"]!!.visibility)
        assertEquals(2, result.rows.size)
    }

    @Test
    fun key_store_reads_and_writes_run_on_the_io_dispatcher_not_the_callers_thread() {
        val io = Executors.newSingleThreadExecutor { Thread(it, IO_THREAD) }
        val threads = Collections.synchronizedList(mutableListOf<String>())
        fun here(): String = Thread.currentThread().name.also { threads += it }
        val onIo = AccountPeerKeys(
            deviceStoreKey = { here(); store[it]?.copyOf() },
            loadPeer = { id, _ -> here(); rows[id] },
            writeVisibility = { id, _, visibility -> here(); rows[id]?.copy(visibility = visibility) },
            writeTrust = { id, _, key -> here(); rows[id]?.copy(visibility = PeerVisibility.TRUSTED, publicKey = key) },
            ioDispatcher = io.asCoroutineDispatcher(),
        )
        row(PEER, PeerVisibility.OPEN, k1)
        row("stale", PeerVisibility.TRUSTED, k1)
        store[PEER] = k1
        store["stale"] = k2
        try {
            runBlocking {
                assertNotNull(onIo.trust(PEER, OWNER, KeyFingerprint.of(k1)))
                onIo.reconcile(OWNER, rows.values.toList())
            }
        } finally {
            io.shutdown()
        }

        assertTrue(threads.isNotEmpty())
        // Coroutine debug mode appends " @coroutine#N" to the thread name.
        assertEquals(setOf(IO_THREAD), threads.map { it.substringBefore(" @") }.toSet())
    }

    @Test
    fun a_failed_untrust_write_still_reports_the_key_change() = runTest {
        val failing = AccountPeerKeys(
            deviceStoreKey = { k2 },
            loadPeer = { _, _ -> null },
            writeVisibility = { _, _, _ -> error("database closed") },
            writeTrust = { _, _, _ -> null },
        )
        val stale = row(PEER, PeerVisibility.TRUSTED, k1)

        val result = failing.reconcile(OWNER, listOf(stale))

        assertEquals(listOf(PEER), result.keyChanged)
        assertTrue(result.untrusted.isEmpty())
    }

    private companion object {
        const val OWNER = "owner-1"
        const val PEER = "peer-a"
        const val IO_THREAD = "account-peer-keys-io"
    }
}
