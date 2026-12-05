package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.data.repository.PeerWrite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PeerCatalogSyncTest {

    private val writes = MutableSharedFlow<PeerWrite>(extraBufferCapacity = 8)
    private var owner: String? = OWNER
    private val stored = mutableMapOf<Pair<String, String>, PeerProfile>()
    private val loads = mutableListOf<String>()
    private val failing = mutableSetOf<String>()
    private val applied = mutableListOf<PeerProfile>()
    /** When set, the next load reads the row, then waits for this before returning it. */
    private var slowNextLoad: CompletableDeferred<Unit>? = null

    private fun TestScope.startSync(): PeerCatalogSync = PeerCatalogSync(
        writes = writes,
        activeOwner = { owner },
        load = { deviceId, ownerId ->
            loads += deviceId
            if (deviceId in failing) error("database closed")
            val row = stored[deviceId to ownerId]
            slowNextLoad?.let { gate ->
                slowNextLoad = null
                gate.await()
            }
            row
        },
        apply = { applied += it },
    ).also { it.start(backgroundScope) }

    private fun store(deviceId: String, ownerId: String = OWNER) =
        profile(deviceId, ownerId).also { stored[deviceId to ownerId] = it }

    @Test
    fun aDeviceSavedForTheActiveOwnerReachesTheCatalog() = runTest(UnconfinedTestDispatcher()) {
        startSync()
        val saved = store("dev-1")

        writes.emit(PeerWrite("dev-1", OWNER))

        assertEquals(listOf(saved), applied)
    }

    @Test
    fun writesForAnotherOwnerAreIgnoredWithoutReading() = runTest(UnconfinedTestDispatcher()) {
        startSync()
        store("dev-1", ownerId = "someone-else")

        writes.emit(PeerWrite("dev-1", "someone-else"))
        owner = null
        store("dev-2")
        writes.emit(PeerWrite("dev-2", OWNER))

        assertTrue(loads.isEmpty())
        assertTrue(applied.isEmpty())
    }

    @Test
    fun aRowThatIsGoneOrFailsToLoadIsSkippedAndLaterWritesStillApply() = runTest(UnconfinedTestDispatcher()) {
        startSync()
        failing += "dev-2"
        val later = store("dev-3")

        writes.emit(PeerWrite("dev-1", OWNER))
        writes.emit(PeerWrite("dev-2", OWNER))
        writes.emit(PeerWrite("dev-3", OWNER))

        assertEquals(listOf("dev-1", "dev-2", "dev-3"), loads)
        assertEquals(listOf(later), applied)
    }

    @Test
    fun theCatalogEndsWithTheRowAsLastWritten() = runTest(UnconfinedTestDispatcher()) {
        startSync()
        // A handshake stores the peer OPEN, then the person blocks it.
        store("dev-1")
        writes.emit(PeerWrite("dev-1", OWNER))
        stored["dev-1" to OWNER] = profile("dev-1", OWNER).copy(visibility = PeerVisibility.BLOCKED)
        writes.emit(PeerWrite("dev-1", OWNER))

        assertEquals(listOf(PeerVisibility.OPEN, PeerVisibility.BLOCKED), applied.map { it.visibility })
    }

    @Test
    fun aRowReadAfterTheOwnerChangedIsDropped() = runTest(UnconfinedTestDispatcher()) {
        PeerCatalogSync(
            writes = writes,
            activeOwner = { owner },
            load = { deviceId, ownerId -> profile(deviceId, ownerId).also { owner = "next-owner" } },
            apply = { applied += it },
        ).start(backgroundScope)

        writes.emit(PeerWrite("dev-1", OWNER))

        assertTrue(applied.isEmpty())
    }

    @Test
    fun aDirectApplyShowsTheWriteBeforeItReturns() = runTest(UnconfinedTestDispatcher()) {
        // Verify pops right after trustPeerKey returns; the chat's trust announcement needs
        // TRUSTED in the catalog by then, before the write's own sync turn.
        val sync = startSync()
        val trusted = storeAs(PeerVisibility.TRUSTED)

        sync.applyWritten(trusted)

        assertEquals(listOf(trusted), applied)
    }

    @Test
    fun aLateDirectApplyDoesNotUndoAHandshakeSyncedBeforeIt() = runTest(UnconfinedTestDispatcher()) {
        val sync = startSync()
        // Trust is saved (and synced), then a key-change handshake drops it before the trust
        // call applies its own result.
        val trusted = storeAs(PeerVisibility.TRUSTED)
        writes.emit(PeerWrite(PEER, OWNER))
        storeAs(PeerVisibility.OPEN)
        writes.emit(PeerWrite(PEER, OWNER))

        sync.applyWritten(trusted)

        assertEquals(PeerVisibility.OPEN, applied.last().visibility)
    }

    @Test
    fun aHandshakeSyncedWhileADirectReadIsInFlightIsAppliedLast() = runTest(UnconfinedTestDispatcher()) {
        val sync = startSync()
        val trusted = storeAs(PeerVisibility.TRUSTED)
        // The trust call reads TRUSTED back, and is slow to return it...
        val gate = CompletableDeferred<Unit>()
        slowNextLoad = gate
        val direct = launch { sync.applyWritten(trusted) }
        // ...while a key-change handshake stores OPEN and announces it.
        storeAs(PeerVisibility.OPEN)
        writes.emit(PeerWrite(PEER, OWNER))
        gate.complete(Unit)
        direct.join()

        assertEquals(listOf(PeerVisibility.TRUSTED, PeerVisibility.OPEN), applied.map { it.visibility })
    }

    @Test
    fun aDirectApplyForAnotherOwnerOrWhileSignedOutIsDropped() = runTest(UnconfinedTestDispatcher()) {
        val sync = startSync()
        val trusted = storeAs(PeerVisibility.TRUSTED)
        owner = "next-owner"
        sync.applyWritten(trusted)
        owner = null
        sync.applyWritten(trusted)

        assertTrue(loads.isEmpty())
        assertTrue(applied.isEmpty())
    }

    @Test
    fun aHandshakeSyncedWhileAFullReloadReadsIsAppliedAfterTheReload() = runTest(UnconfinedTestDispatcher()) {
        val sync = startSync()
        val trusted = storeAs(PeerVisibility.TRUSTED)
        // Sign-in reads the account's rows (TRUSTED) and is slow to refill the catalog...
        val gate = CompletableDeferred<Unit>()
        val reload = launch {
            sync.reloadAll(OWNER) {
                val snapshot = stored.getValue(PEER to OWNER)
                gate.await()
                applied += snapshot
            }
        }
        // ...while a key-change handshake stores OPEN and announces it.
        storeAs(PeerVisibility.OPEN)
        writes.emit(PeerWrite(PEER, OWNER))
        gate.complete(Unit)
        reload.join()

        assertEquals(listOf(trusted.visibility, PeerVisibility.OPEN), applied.map { it.visibility })
    }

    @Test
    fun aReloadForAnOwnerNoLongerActiveDoesNothing() = runTest(UnconfinedTestDispatcher()) {
        val sync = startSync()
        var ran = false
        owner = "next-owner"

        sync.reloadAll(OWNER) { ran = true }

        assertFalse(ran)
    }

    private fun storeAs(visibility: PeerVisibility) =
        profile(PEER, OWNER).copy(visibility = visibility).also { stored[PEER to OWNER] = it }

    private fun profile(deviceId: String, ownerId: String) = PeerProfile(
        deviceId = deviceId,
        displayName = null,
        lastEndpointId = null,
        lastSeen = 1L,
        visibility = PeerVisibility.OPEN,
        handshakeTimestamp = null,
        publicKey = null,
        serviceId = null,
        identityHash = null,
        ownerUserId = ownerId,
        lastInteraction = 1L,
        lastRelayAttempt = 0L,
    )

    private companion object {
        const val OWNER = "owner-1"
        const val PEER = "dev-1"
    }
}
