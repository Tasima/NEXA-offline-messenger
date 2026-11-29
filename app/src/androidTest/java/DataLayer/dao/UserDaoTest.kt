package DataLayer.dao

import DataLayer.UserEntity
import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserDaoTest : DaoTestBase() {

    private val dao get() = db.userDao()

    @Test
    fun insert_ignoresDuplicateIdAndUsername() = runBlocking {
        val alice = UserEntity(username = "alice", passwordHash = "h")
        assertNotEquals(-1L, dao.insert(alice))
        assertEquals(-1L, dao.insert(alice.copy(username = "other")))
        assertEquals(-1L, dao.insert(UserEntity(username = "alice", passwordHash = "h2")))
    }

    @Test
    fun update_throwsOnUsernameClash() = runBlocking {
        dao.insert(UserEntity(id = "a", username = "alice", passwordHash = "h"))
        val bob = UserEntity(id = "b", username = "bob", passwordHash = "h")
        dao.insert(bob)
        try {
            dao.update(bob.copy(username = "alice"))
            fail("expected a constraint failure")
        } catch (expected: SQLiteConstraintException) {
        }
        assertEquals(1, dao.update(bob.copy(email = "b@example.test")))
    }

    @Test
    fun markCurrent_leavesExactlyOneCurrentUserAndStampsLastSeen() = runBlocking {
        dao.insert(UserEntity(id = "a", username = "alice", passwordHash = "h", isCurrentUser = true, lastSeen = 1))
        dao.insert(UserEntity(id = "b", username = "bob", passwordHash = "h", lastSeen = 1))

        assertTrue(dao.markCurrent("b", 500L))

        assertEquals("b", dao.getCurrentUserId())
        assertFalse(dao.findById("a")!!.isCurrentUser)
        assertEquals(500L, dao.findById("b")!!.lastSeen)
        assertFalse(dao.markCurrent("missing", 1L))
    }

    @Test
    fun registerAndMarkCurrent_createsThenReportsUsernameTaken() = runBlocking {
        dao.insert(UserEntity(id = "old", username = "old", passwordHash = "h", isCurrentUser = true))

        val alice = UserEntity(username = "alice", passwordHash = "h", lastSeen = 42)
        assertEquals(RegisterOutcome.CREATED, dao.registerAndMarkCurrent(alice))
        assertEquals(alice.id, dao.getCurrentUserId())
        assertFalse(dao.findById("old")!!.isCurrentUser)

        assertEquals(RegisterOutcome.USERNAME_TAKEN, dao.registerAndMarkCurrent(UserEntity(username = "alice", passwordHash = "x")))
        assertEquals(alice.id, dao.getCurrentUserId())
    }

    @Test
    fun updatePassword_onlyTouchesHashAndLastSeen() = runBlocking {
        val picture = byteArrayOf(1, 2, 3)
        dao.insert(UserEntity(id = "a", username = "alice", passwordHash = "old", profilePicture = picture))

        assertEquals(1, dao.updatePassword("a", "new", 99L))

        val updated = dao.findById("a")!!
        assertEquals("new", updated.passwordHash)
        assertEquals(99L, updated.lastSeen)
        org.junit.Assert.assertArrayEquals(picture, updated.profilePicture)
    }

    @Test
    fun projections_workWhenFullRowIsTooLargeToRead() = runBlocking {
        val huge = ByteArray(3_000_000) { 1 }
        dao.insert(
            UserEntity(
                id = "a", username = "alice", passwordHash = "h", isCurrentUser = true,
                profilePicture = huge, deviceInfo = """{"firstName":"Al"}"""
            )
        )

        assertEquals("a", dao.getCurrentUserId())
        val row = dao.getCurrentUserDisplayRow()!!
        assertEquals("alice", row.username)
        assertEquals("""{"firstName":"Al"}""", row.deviceInfo)
        // The full row exceeds the CursorWindow; the exact exception type varies by API level.
        try {
            dao.getCurrent()
        } catch (expected: RuntimeException) {
        }
        Unit
    }
}
