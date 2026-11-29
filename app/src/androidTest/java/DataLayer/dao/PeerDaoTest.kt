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
        dao.insertReplace(peer("alice", "device-1", lastInteraction = 10))
        dao.insertReplace(peer("bob", "device-1", lastInteraction = 20))

        assertEquals(10L, dao.get("alice", "device-1")!!.lastInteraction)
        assertEquals(20L, dao.get("bob", "device-1")!!.lastInteraction)
        assertEquals(1, dao.getAllForOwner("alice").size)
        assertNull(dao.get("carol", "device-1"))
    }

    @Test
    fun getAllForOwner_ordersByLastInteractionDescending() = runBlocking {
        dao.insertReplace(peer("alice", "a", lastInteraction = 5))
        dao.insertReplace(peer("alice", "b", lastInteraction = 50))
        dao.insertReplace(peer("alice", "c", lastInteraction = 20))

        assertEquals(listOf("b", "c", "a"), dao.getAllForOwner("alice").map { it.deviceId })
    }

    @Test
    fun pruneForOwner_keepsNewestAndLeavesOtherOwnersAlone() = runBlocking {
        (1..5).forEach { dao.insertReplace(peer("alice", "d$it", lastInteraction = it.toLong())) }
        dao.insertReplace(peer("bob", "d1", lastInteraction = 1))

        assertEquals(3, dao.pruneForOwner("alice", 2))

        assertEquals(listOf("d5", "d4"), dao.getAllForOwner("alice").map { it.deviceId })
        assertNotNull(dao.get("bob", "d1"))
    }
}
