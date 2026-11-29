package DataLayer.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessageDaoTest : DaoTestBase() {

    private val dao get() = db.messageDao()

    @Test
    fun getConversation_returnsBothDirectionsOldestFirst() = runBlocking {
        dao.insert(message("m1", "local", "peer", 10))
        dao.insert(message("m2", "peer", "local", 20))
        dao.insert(message("m3", "local", "peer", 30))
        dao.insert(message("x", "local", "other-peer", 15))
        dao.insert(message("y", "local", "peer", 5, owner = "someone-else"))

        assertEquals(listOf("m1", "m2", "m3"), dao.getConversation("local", "peer", "owner", -1).map { it.messageId })
        assertEquals(listOf("m1"), dao.getConversation("local", "peer", "owner", 1).map { it.messageId })
    }

    @Test
    fun getLatestPerConversation_returnsNewestMessagePerPeer() = runBlocking {
        dao.insert(message("a-old", "local", "peer-a", 10))
        dao.insert(message("a-new", "peer-a", "local", 40)) // newest for A is incoming
        dao.insert(message("b-1", "local", "peer-b", 30))
        dao.insert(message("b-2", "peer-b", "local", 20))
        dao.insert(message("c-tie-1", "local", "peer-c", 50))
        dao.insert(message("c-tie-2", "peer-c", "local", 50)) // same timestamp: higher id wins
        dao.insert(message("other-owner", "local", "peer-a", 99, owner = "someone-else"))
        dao.insert(message("not-mine", "x", "y", 100)) // doesn't involve the local device

        val latest = dao.getLatestPerConversation("local", "owner")
            .associate { (if (it.senderId == "local") it.receiverId else it.senderId) to it.messageId }

        assertEquals(mapOf("peer-a" to "a-new", "peer-b" to "b-1", "peer-c" to "c-tie-2"), latest)
    }

    @Test
    fun getLatestPerConversation_handlesSelfConversation() = runBlocking {
        dao.insert(message("s1", "local", "local", 1))
        dao.insert(message("s2", "local", "local", 2))

        assertEquals(listOf("s2"), dao.getLatestPerConversation("local", "owner").map { it.messageId })
    }

    @Test
    fun insert_replacesSameMessageId() = runBlocking {
        dao.insert(message("m1", "local", "peer", 10))
        dao.insert(message("m1", "local", "peer", 99))

        assertEquals(listOf(99L), dao.getConversation("local", "peer", "owner", -1).map { it.timestamp })
    }

    @Test
    fun pruneForOwner_keepsNewestLocalMessagesAndDropsTheRestForThatOwner() = runBlocking {
        (1..5).forEach { dao.insert(message("m$it", "local", "peer", it.toLong())) }
        dao.insert(message("unrelated", "a", "b", 100)) // owner message not involving the local device
        dao.insert(message("other-owner", "local", "peer", 1, owner = "someone-else"))

        dao.pruneForOwner("owner", "local", 3)

        assertEquals(listOf("m3", "m4", "m5"), dao.getConversation("local", "peer", "owner", -1).map { it.messageId })
        assertEquals(0, dao.getConversation("a", "b", "owner", -1).size)
        assertEquals(1, dao.getConversation("local", "peer", "someone-else", -1).size)
    }
}
