package DataLayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnerSessionTest {

    @Test
    fun setTrimsAndBlankClears() {
        val session = OwnerSession()
        session.set("  alice ")
        assertEquals("alice", session.get())
        session.set("   ")
        assertNull(session.get())
    }

    @Test
    fun fillIfUnchangedFillsAnEmptyCache() {
        val session = OwnerSession()
        val generation = session.snapshotGeneration()
        session.fillIfUnchanged(generation, "alice")
        assertEquals("alice", session.get())
    }

    @Test
    fun fallbackThatRacesALogoutDoesNotRestoreTheOldOwner() {
        val session = OwnerSession()
        session.set("alice")
        session.set(null) // fallback starts after this...
        val generation = session.snapshotGeneration()
        session.set("bob") // ...a login lands while it reads...
        session.set(null) // ...followed by a logout
        session.fillIfUnchanged(generation, "alice")
        assertNull(session.get())
    }

    @Test
    fun fillNeverOverwritesAnExistingOwner() {
        val session = OwnerSession()
        session.set("bob")
        session.fillIfUnchanged(session.snapshotGeneration(), "alice")
        assertEquals("bob", session.get())
    }
}
