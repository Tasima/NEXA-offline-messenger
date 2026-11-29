package DataLayer.dao

import DataLayer.NexaDatabase
import DataLayer.PeerProfile
import DataLayer.models.PeerVisibility
import DataLayer.models.StoredMessageEntity
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before

abstract class DaoTestBase {
    protected lateinit var db: NexaDatabase

    @Before
    fun openDb() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            NexaDatabase::class.java
        ).build()
    }

    @After
    fun closeDb() = db.close()

    protected fun peer(
        owner: String,
        device: String,
        lastInteraction: Long = 0L,
        visibility: PeerVisibility = PeerVisibility.OPEN,
        publicKey: ByteArray? = null
    ) = PeerProfile(
        deviceId = device,
        displayName = "name-$device",
        lastEndpointId = "ep-$device",
        lastSeen = lastInteraction,
        visibility = visibility,
        handshakeTimestamp = null,
        publicKey = publicKey,
        serviceId = null,
        identityHash = null,
        ownerUserId = owner,
        lastInteraction = lastInteraction,
        lastRelayAttempt = 0L
    )

    protected fun message(
        id: String,
        sender: String,
        receiver: String,
        timestamp: Long,
        owner: String = "owner"
    ) = StoredMessageEntity(
        messageId = id,
        senderId = sender,
        receiverId = receiver,
        payloadType = 1,
        content = id.toByteArray(),
        timestamp = timestamp,
        isSentByLocalDevice = sender == "local",
        ownerUserId = owner
    )
}
