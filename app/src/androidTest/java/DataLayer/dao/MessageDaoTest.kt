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
