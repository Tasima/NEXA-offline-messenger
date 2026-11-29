package DataLayer

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Uses an in-memory database and a private [OwnerSession], so the app's own startup state
 * (Nexa.onCreate runs in the instrumentation process) can't leak into these tests.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseRepositoryTest {

    private lateinit var db: NexaDatabase
    private lateinit var owners: OwnerSession
    private lateinit var repo: DatabaseRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            NexaDatabase::class.java
        ).build()
        owners = OwnerSession()
        repo = DatabaseRepository(db, owners)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun register(name: String): UserEntity =
        (repo.registerUser(name, "secret1") as DatabaseRepository.RegistrationResult.Success).user

    @Test
    fun instancesShareTheOwnerCacheAndLogoutClearsItForAll() = runBlocking {
        val other = DatabaseRepository(db, owners)
        val alice = register("alice")

        assertEquals(alice.id, other.getActiveOwnerUserId())

        repo.logoutCurrentUser()

        assertNull(owners.get())
        assertNull(other.getActiveOwnerUserId())
    }

    @Test
    fun ownerFallsBackToTheCurrentUserRow() = runBlocking {
        val alice = register("alice")
        owners.set(null)

        assertEquals(alice.id, repo.getActiveOwnerUserId())
        assertEquals(alice.id, owners.get())
    }

    @Test
    fun ownerScopedCallsDoNotWriteTheCache() = runBlocking {
        val alice = register("alice")
        repo.logoutCurrentUser()

        // A long-lived service still holding alice's id keeps writing data...
        repo.getPeerProfiles(alice.id)
        repo.cleanupConversationCache(alice.id, "local")

        // ...but that must not log alice back in.
        assertNull(owners.get())
    }

    @Test
    fun displayNameComesFromProfileJsonWithoutTheFullRow() = runBlocking {
        register("ada")
        val result = repo.updateCurrentUserProfile("ada", "Ada", "Lovelace", ByteArray(3_000_000))
        assertTrue(result is DatabaseRepository.ProfileUpdateResult.Success)

        assertEquals("Ada Lovelace", repo.getCurrentUserDisplayName())
        assertTrue(repo.getCurrentUserId() != null)
    }

    @Test
    fun authenticationAndRegistrationResultsAreUnchanged() = runBlocking {
        register("alice")
        assertTrue(repo.registerUser("alice", "x") is DatabaseRepository.RegistrationResult.UsernameTaken)
        assertTrue(repo.registerUser("  ", "x") is DatabaseRepository.RegistrationResult.InvalidInput)
        assertTrue(repo.authenticateUser("nobody", "x") is DatabaseRepository.AuthenticationResult.UserNotFound)
        assertTrue(repo.authenticateUser("alice", "wrong") is DatabaseRepository.AuthenticationResult.InvalidCredentials)
        assertTrue(repo.authenticateUser("alice", "secret1") is DatabaseRepository.AuthenticationResult.Success)
        assertTrue(repo.changeCurrentUserPassword("secret1", "abc") is DatabaseRepository.PasswordChangeResult.TooShort)
        assertTrue(repo.changeCurrentUserPassword("nope", "abcdef") is DatabaseRepository.PasswordChangeResult.IncorrectPassword)
        assertTrue(repo.changeCurrentUserPassword("secret1", "abcdef") is DatabaseRepository.PasswordChangeResult.Success)
        assertTrue(repo.authenticateUser("alice", "abcdef") is DatabaseRepository.AuthenticationResult.Success)
    }

    @Test
    fun handshakeUpsertDoesNotDowngradeTrustedPeer() = runBlocking {
        val alice = register("alice")
        repo.markPeerTrusted("dev", "Phone", "ep-1", byteArrayOf(1), "svc", alice.id)

        // NearbyService handshake write: no visibility argument.
        repo.upsertPeerProfile(
            deviceId = "dev", displayName = "Phone", lastEndpointId = "ep-2",
            publicKey = byteArrayOf(1), handshakeTimestamp = 500, serviceId = "svc", ownerUserId = alice.id
        )

        assertEquals(DataLayer.models.PeerVisibility.TRUSTED, repo.getPeerProfile("dev", alice.id)!!.visibility)
    }

    @Test
    fun homeScreenUpsertDoesNotWipeThePublicKey() = runBlocking {
        val alice = register("alice")
        repo.upsertPeerProfile(
            deviceId = "dev", displayName = "Phone", lastEndpointId = "ep-1",
            publicKey = byteArrayOf(7, 7), handshakeTimestamp = 500, serviceId = "svc", ownerUserId = alice.id
        )

        val saved = repo.upsertPeerProfile(deviceId = "dev", displayName = "Phone", lastEndpointId = "ep-9", ownerUserId = alice.id)

        org.junit.Assert.assertArrayEquals(byteArrayOf(7, 7), saved.publicKey)
        assertEquals(500L, saved.handshakeTimestamp)
        assertEquals("svc", saved.serviceId)
        assertEquals("ep-9", saved.lastEndpointId)
    }

    @Test
    fun conversationWithNullLimitReturnsEverything() = runBlocking {
        val alice = register("alice")
        (1..3).forEach {
            repo.saveMessage(
                DataLayer.models.StoredMessageEntity("m$it", "local", "peer", 0, "x".toByteArray(), it.toLong(), true, alice.id),
                alice.id
            )
        }
        assertEquals(3, repo.getConversationMessages("local", "peer", alice.id, limit = null).size)
        assertEquals(listOf("m1"), repo.getConversationMessages("local", "peer", alice.id, limit = 1).map { it.messageId })
    }
}
