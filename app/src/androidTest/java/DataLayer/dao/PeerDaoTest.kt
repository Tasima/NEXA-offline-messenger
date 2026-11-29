package DataLayer.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PeerDaoTest : DaoTestBase() {

    private val dao get() = db.peerDao()

    @Test
    fun rowsAreIsolatedPerOwner() = runBlocking {
        dao.upsert(peer("alice", "device-1", lastInteraction = 10))
        dao.upsert(peer("bob", "device-1", lastInteraction = 20))

        assertEquals(10L, dao.get("alice", "device-1")!!.lastInteraction)
        assertEquals(20L, dao.get("bob", "device-1")!!.lastInteraction)
        assertEquals(1, dao.getAllForOwner("alice").size)
        assertNull(dao.get("carol", "device-1"))
    }

    @Test
    fun getAllForOwner_ordersByLastInteractionDescending() = runBlocking {
        dao.upsert(peer("alice", "a", lastInteraction = 5))
        dao.upsert(peer("alice", "b", lastInteraction = 50))
        dao.upsert(peer("alice", "c", lastInteraction = 20))

        assertEquals(listOf("b", "c", "a"), dao.getAllForOwner("alice").map { it.deviceId })
    }

    private val handshake = DataLayer.PeerPatch(
        ownerUserId = "alice", deviceId = "dev", displayName = "Dev Phone", lastEndpointId = "ep-1",
        lastSeen = 100, publicKey = byteArrayOf(4, 2), handshakeTimestamp = 100, serviceId = "svc"
    )
    private val homeTap = DataLayer.PeerPatch(
        ownerUserId = "alice", deviceId = "dev", displayName = "Dev Phone", lastEndpointId = "ep-2", lastSeen = 101
    )

    private fun assertHandshakeSurvived(p: DataLayer.PeerProfile?) {
        assertNotNull(p)
        org.junit.Assert.assertArrayEquals(byteArrayOf(4, 2), p!!.publicKey)
        assertEquals(100L, p.handshakeTimestamp)
        assertEquals("svc", p.serviceId)
        assertEquals(DataLayer.models.PeerVisibility.TRUSTED, p.visibility)
    }

    @Test
    fun mergeUpsert_homeTapAfterHandshakeKeepsHandshakeData() = runBlocking {
        dao.mergeUpsert(handshake.copy(visibility = DataLayer.models.PeerVisibility.TRUSTED))
        dao.mergeUpsert(homeTap)
        assertHandshakeSurvived(dao.get("alice", "dev"))
        assertEquals("ep-2", dao.get("alice", "dev")!!.lastEndpointId)
    }

    @Test
    fun mergeUpsert_handshakeAfterHomeTapKeepsTrustAndData() = runBlocking {
        dao.upsert(peer("alice", "dev", visibility = DataLayer.models.PeerVisibility.TRUSTED))
        dao.mergeUpsert(homeTap)
        dao.mergeUpsert(handshake)
        assertHandshakeSurvived(dao.get("alice", "dev"))
    }

    @Test
    fun pruneForOwner_keepsNewestAndLeavesOtherOwnersAlone() = runBlocking {
        (1..5).forEach { dao.upsert(peer("alice", "d$it", lastInteraction = it.toLong())) }
        dao.upsert(peer("bob", "d1", lastInteraction = 1))

        assertEquals(3, dao.pruneForOwner("alice", 2))

        assertEquals(listOf("d5", "d4"), dao.getAllForOwner("alice").map { it.deviceId })
        assertNotNull(dao.get("bob", "d1"))
    }
}
