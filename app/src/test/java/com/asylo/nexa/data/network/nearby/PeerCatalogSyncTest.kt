package com.asylo.nexa.data.network.nearby

import com.asylo.nexa.core.domain.model.PeerProfile
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.data.repository.PeerWrite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

    private fun TestScope.startSync() {
        PeerCatalogSync(
            writes = writes,
            activeOwner = { owner },
            load = { deviceId, ownerId ->
                loads += deviceId
                if (deviceId in failing) error("database closed")
                stored[deviceId to ownerId]
            },
            apply = { applied += it },
        ).start(backgroundScope)
    }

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
    }
}
