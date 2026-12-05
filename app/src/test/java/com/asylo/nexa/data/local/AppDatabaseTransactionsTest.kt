package com.asylo.nexa.data.local

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.UserEntity
import com.asylo.nexa.data.local.entity.PendingBundleEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The AppDatabase writes that run inside one SQLite transaction: switching the current user and
 * the schema migrations of an upgrade. Plain Application: NexaApp would load libsodium, which is
 * not available on the JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AppDatabaseTransactionsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: AppDatabase? = null

    @Before
    fun setUp() = resetSingleton()

    @After
    fun tearDown() {
        db?.close()
        resetSingleton()
    }

    private fun open(): AppDatabase = AppDatabase.getDatabase(context).also { db = it }

    /** AppDatabase is a process-wide singleton; reopening the file needs a fresh instance. */
    private fun resetSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    @Test
    fun markCurrentUser_leavesExactlyThatUserCurrent() {
        val database = open()
        database.insertUser(UserEntity(id = USER_A, username = "user-a", passwordHash = "h"))
        database.insertUser(UserEntity(id = USER_B, username = "user-b", passwordHash = "h"))

        database.markCurrentUser(USER_A)
        database.markCurrentUser(USER_B)

        assertEquals(USER_B, database.getCurrentUser()?.id)
        assertFalse(database.findUserById(USER_A)!!.isCurrentUser)
    }

    @Test
    fun upgradeFromVersion5_runsEveryMigrationAndCommitsIt() {
        // Create the file at the current version, then turn it back into the shape older installs
        // left: user_version 5, a `trusted` column, no dtn_pending table and rows with no owner.
        open().insertUser(UserEntity(id = USER_A, username = "user-a", passwordHash = "h", isCurrentUser = true))
        db?.close()
        db = null
        resetSingleton()
        val path = context.getDatabasePath(DATABASE_NAME).path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("ALTER TABLE peers ADD COLUMN trusted INTEGER NOT NULL DEFAULT 0")
            raw.execSQL("DROP TABLE dtn_pending")
            raw.execSQL(
                "INSERT INTO peers (device_id, last_seen, visibility, trusted, owner_user_id) " +
                    "VALUES ('$PEER', 10, '', 1, '')"
            )
            raw.execSQL(legacyMessage(id = "kept", sender = USER_A, receiver = PEER, timestamp = 20))
            raw.execSQL(legacyMessage(id = "orphan", sender = PEER, receiver = USER_A, timestamp = 30))
            raw.version = 5
        }

        val upgraded = open()

        // Version 6: the peer and the user's own message get an owner; the ownerless one is gone.
        // Version 7: a legacy trusted flag becomes TRUSTED. Version 8: dtn_pending exists again.
        assertEquals(PeerVisibility.TRUSTED, upgraded.getPeer(PEER, USER_A)?.visibility)
        assertEquals(listOf("kept"), upgraded.getConversationMessages(USER_A, PEER, USER_A, null).map { it.messageId })
        val storedIds = upgraded.readableDatabase.rawQuery("SELECT message_id FROM messages", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        assertEquals(listOf("kept"), storedIds)
        assertEquals(8, upgraded.readableDatabase.version)
        upgraded.upsertPendingBundle(
            PendingBundleEntity("bundle-1", byteArrayOf(1), PEER, "DTN_P2P", 99L, 0, 0L, "", 1L)
        )
        assertEquals(listOf("bundle-1"), upgraded.getPendingBundles().map { it.bundleId })
    }

    private fun legacyMessage(id: String, sender: String, receiver: String, timestamp: Long) =
        "INSERT INTO messages (message_id, sender_id, receiver_id, payload_type, content, timestamp, " +
            "is_local, owner_user_id) VALUES ('$id', '$sender', '$receiver', 1, x'00', $timestamp, 0, '')"

    private companion object {
        const val DATABASE_NAME = "nexa_local.db"
        const val USER_A = "user-a-id"
        const val USER_B = "user-b-id"
        const val PEER = "peer-1"
    }
}
