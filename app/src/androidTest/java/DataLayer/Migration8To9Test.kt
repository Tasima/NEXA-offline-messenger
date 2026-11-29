package DataLayer

import DataLayer.migrations.MIGRATION_8_9
import DataLayer.models.PeerVisibility
import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration8To9Test {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val opened = mutableListOf<NexaDatabase>()
    private val names = mutableListOf<String>()

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), NexaDatabase::class.java)

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        names.forEach { context.deleteDatabase(it) }
    }

    private fun name(suffix: String) = "migration-test-$suffix.db".also { names += it }

    /** Opens the file through the production builder, so Room runs and validates the migration. */
    private fun openWithRoom(name: String): NexaDatabase =
        NexaDatabase.build(context, name).also { opened += it }

    private fun raw(db: NexaDatabase): SupportSQLiteDatabase = db.openHelper.writableDatabase

    @Test
    fun freshV8_migratesAndValidates() = verifyMigratedFixture(upgradedShape = false)

    @Test
    fun upgradedV8_migratesAndValidates() = verifyMigratedFixture(upgradedShape = true)

    private fun verifyMigratedFixture(upgradedShape: Boolean) = runBlocking {
        val dbName = name(if (upgradedShape) "upgraded" else "fresh")
        if (upgradedShape) V8Fixtures.createUpgradedV8(context, dbName) else V8Fixtures.createFreshV8(context, dbName)

        val db = openWithRoom(dbName)

        // DAO reads go through Room's schema validation on open.
        assertEquals(V8Fixtures.CURRENT_USER_ID, db.userDao().getCurrentUserId())
        val sql = raw(db)
        assertEquals(9, sql.version)

        // Row counts: everything except the NULL-key rows.
        assertEquals(V8Fixtures.EXPECTED_USERS.toLong(), count(sql, "SELECT COUNT(*) FROM users"))
        assertEquals(V8Fixtures.expectedPeerCount(upgradedShape).toLong(), count(sql, "SELECT COUNT(*) FROM peers"))
        assertEquals(V8Fixtures.EXPECTED_MESSAGES.toLong(), count(sql, "SELECT COUNT(*) FROM messages"))
        assertEquals(V8Fixtures.EXPECTED_BUNDLES.toLong(), count(sql, "SELECT COUNT(*) FROM dtn_pending"))

        // users: ids, current flag and the large picture survive (checked without loading the BLOB).
        assertEquals(1L, count(sql, "SELECT is_current FROM users WHERE id = '${V8Fixtures.CURRENT_USER_ID}'"))
        assertEquals(V8Fixtures.PICTURE_SIZE.toLong(), count(sql, "SELECT length(profile_picture) FROM users WHERE id = '${V8Fixtures.CURRENT_USER_ID}'"))
        val bob = db.userDao().findById(V8Fixtures.OTHER_USER_ID)
        assertNotNull(bob)
        assertEquals("bob", bob!!.username)
        assertEquals("""{"firstName":"Bob"}""", bob.deviceInfo)
        assertFalse(bob.isCurrentUser)

        // peers: visibility normalisation, last_interaction backfill, key round-trip, ordering.
        val dao = db.peerDao()
        val owner = V8Fixtures.CURRENT_USER_ID
        val trusted = dao.get(owner, "p-trusted")!!
        assertEquals(PeerVisibility.TRUSTED, trusted.visibility)
        assertArrayEquals(byteArrayOf(1, 2, 3), trusted.publicKey)
        assertEquals(150L, trusted.handshakeTimestamp)
        assertEquals("svc", trusted.serviceId)
        assertEquals("hash-p-trusted", trusted.identityHash)
        assertEquals("ep-p-trusted", trusted.lastEndpointId)
        assertEquals(5L, trusted.lastRelayAttempt)
        assertEquals(PeerVisibility.BLOCKED, dao.get(owner, "p-blocked")!!.visibility)
        assertEquals(PeerVisibility.OPEN, dao.get(owner, "p-weird")!!.visibility)
        assertEquals(400L, dao.get(owner, "p-backfill-hs")!!.lastInteraction)
        assertEquals(350L, dao.get(owner, "p-backfill-seen")!!.lastInteraction)
        if (upgradedShape) {
            // The legacy trusted flag is deliberately not folded into visibility.
            assertEquals(PeerVisibility.OPEN, dao.get(owner, "p-legacy-trusted")!!.visibility)
        }
        val ordered = dao.getAllForOwner(owner).map { it.lastInteraction }
        assertEquals(ordered.sortedDescending(), ordered)

        // peers schema: composite key, no legacy column, NOT NULL keys.
        val peerColumns = tableInfo(sql, "peers")
        assertFalse("legacy trusted column must be gone", peerColumns.containsKey("trusted"))
        assertEquals(1, peerColumns.getValue("owner_user_id").pk)
        assertEquals(2, peerColumns.getValue("device_id").pk)
        assertTrue(peerColumns.getValue("owner_user_id").notNull)
        assertTrue(peerColumns.getValue("device_id").notNull)
        listOf("users" to "id", "messages" to "message_id", "dtn_pending" to "bundle_id").forEach { (table, pk) ->
            assertTrue("$table.$pk must be NOT NULL", tableInfo(sql, table).getValue(pk).notNull)
        }

        // The same device can now be stored for a second owner.
        dao.insertReplace(trusted.copy(ownerUserId = V8Fixtures.OTHER_USER_ID))
        assertNotNull(dao.get(V8Fixtures.OTHER_USER_ID, "p-trusted"))
        assertNotNull(dao.get(owner, "p-trusted"))

        // users.username is backed by a unique index.
        // PRAGMA iteration rather than pragma_index_list(): table-valued pragmas need SQLite 3.16 (API 24 ships 3.9).
        val usernameIndexUnique = sql.query("PRAGMA index_list(`users`)").use { c ->
            var unique: Boolean? = null
            while (c.moveToNext()) {
                if (c.getString(c.getColumnIndexOrThrow("name")) == "idx_users_username") {
                    unique = c.getInt(c.getColumnIndexOrThrow("unique")) == 1
                }
            }
            unique
        }
        assertEquals(true, usernameIndexUnique)
        try {
            db.userDao().update(bob.copy(username = "alice"))
            fail("Duplicate username must be rejected")
        } catch (expected: android.database.sqlite.SQLiteConstraintException) {
        }

        // messages and pending bundles.
        val conversation = db.messageDao().getConversation(V8Fixtures.LOCAL_DEVICE, "p-trusted", owner, -1)
        assertEquals(listOf("m1", "m2", "m3"), conversation.map { it.messageId })
        assertArrayEquals("msg-m2".toByteArray(), conversation[1].content)
        assertFalse(conversation[1].isSentByLocalDevice)
        assertTrue(conversation[0].isSentByLocalDevice)
        val bundles = db.pendingBundleDao().getAll().associateBy { it.bundleId }
        assertEquals("", bundles.getValue("b-null").attemptedPeersCsv)
        assertEquals("a,b", bundles.getValue("b-csv").attemptedPeersCsv)
        assertEquals("p-trusted", bundles.getValue("b-csv").targetDeviceId)
        assertEquals(1, bundles.getValue("b-csv").hopCount)

        // No temporary tables left behind.
        assertEquals(0L, count(sql, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name LIKE '%\\_new' ESCAPE '\\'"))
    }

    @Test
    fun duplicateUsernames_keepCurrentAccountInsteadOfCrashing() = runBlocking {
        val dbName = name("dup")
        V8Fixtures.createDuplicateUsernameV8(context, dbName)

        val db = openWithRoom(dbName)

        assertEquals("dup-current", db.userDao().getCurrentUserId())
        assertEquals("dup-current", db.userDao().findByUsername("same")!!.id)
        assertNull(db.userDao().findById("dup-old"))
        assertNotNull(db.userDao().findById("dup-other"))
    }

    @Test
    fun migrationTestHelper_validatesAgainstExportedSchema() {
        val dbName = name("helper")
        V8Fixtures.createFreshV8(context, dbName)
        helper.runMigrationsAndValidate(dbName, NexaDatabase.VERSION, true, MIGRATION_8_9).close()
    }

    @Test
    fun freshInstall_createsVersion9() = runBlocking {
        val dbName = name("new")
        context.deleteDatabase(dbName)
        val db = openWithRoom(dbName)
        val user = UserEntity(username = "new", passwordHash = "h", isCurrentUser = true)
        assertTrue(db.userDao().insert(user) != -1L)
        assertEquals(user.id, db.userDao().getCurrentUserId())
        assertEquals(9, raw(db).version)
    }

    @Test
    fun preV8Databases_areRecreatedEmpty() = runBlocking {
        for (version in listOf(6, 7)) {
            val dbName = name("legacy-$version")
            V8Fixtures.createLegacy(context, dbName, version)
            val db = openWithRoom(dbName)
            assertNull(db.userDao().getCurrent())
            assertTrue(db.peerDao().getAllForOwner("legacy").isEmpty())
            assertFalse(tableInfo(raw(db), "peers").containsKey("trusted"))
            assertEquals(9, raw(db).version)
        }
    }

    private class Column(val pk: Int, val notNull: Boolean)

    private fun tableInfo(db: SupportSQLiteDatabase, table: String): Map<String, Column> =
        db.query("PRAGMA table_info(`$table`)").use { c ->
            val result = mutableMapOf<String, Column>()
            while (c.moveToNext()) {
                result[c.getString(c.getColumnIndexOrThrow("name"))] = Column(
                    pk = c.getInt(c.getColumnIndexOrThrow("pk")),
                    notNull = c.getInt(c.getColumnIndexOrThrow("notnull")) == 1
                )
            }
            result
        }

    private fun count(db: SupportSQLiteDatabase, sql: String): Long =
        db.query(sql).use { if (it.moveToFirst()) it.getLong(0) else -1L }
}
