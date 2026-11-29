package DataLayer

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase

/**
 * Builds database files in the shapes the old SQLiteOpenHelper (schema v8) left on devices.
 * The DDL is frozen from the deleted AppDatabase.kt and must not change.
 */
object V8Fixtures {

    const val CURRENT_USER_ID = "user-current"
    const val OTHER_USER_ID = "user-other"
    const val LOCAL_DEVICE = "local-device"
    const val PICTURE_SIZE = 1_500_000

    /** Schema exactly as AppDatabase.onCreate created it at v8. */
    fun createFreshV8(context: Context, name: String) = create(context, name, version = 8) { db ->
        db.execSQL(
            """
            CREATE TABLE users (
                id TEXT PRIMARY KEY,
                username TEXT NOT NULL UNIQUE,
                email TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                profile_picture BLOB,
                created_at INTEGER NOT NULL,
                last_seen INTEGER NOT NULL,
                is_current INTEGER NOT NULL DEFAULT 0,
                device_info TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_users_username ON users(username)")
        db.execSQL(
            """
            CREATE TABLE peers (
                device_id TEXT PRIMARY KEY,
                display_name TEXT,
                last_endpoint TEXT,
                last_seen INTEGER NOT NULL,
                visibility TEXT NOT NULL DEFAULT 'OPEN',
                handshake_ts INTEGER,
                public_key BLOB,
                service_id TEXT,
                identity_hash TEXT,
                owner_user_id TEXT NOT NULL,
                last_interaction INTEGER NOT NULL DEFAULT 0,
                last_relay_attempt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        createPeerIndexes(db)
        createMessagesV8(db, ownerColumn = "owner_user_id TEXT NOT NULL")
        createDtnPending(db)
        seed(db, legacyTrusted = false)
    }

    /**
     * Shape of an install that came up through the old upgrade path: peers still carries the
     * legacy `trusted` column, and appended columns have different defaults than a fresh install.
     */
    fun createUpgradedV8(context: Context, name: String) = create(context, name, version = 8) { db ->
        db.execSQL(
            """
            CREATE TABLE users (
                id TEXT PRIMARY KEY,
                username TEXT NOT NULL UNIQUE,
                email TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                profile_picture BLOB,
                created_at INTEGER NOT NULL,
                last_seen INTEGER NOT NULL,
                is_current INTEGER NOT NULL DEFAULT 0,
                device_info TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_users_username ON users(username)")
        db.execSQL(
            """
            CREATE TABLE peers (
                device_id TEXT PRIMARY KEY,
                display_name TEXT,
                last_endpoint TEXT,
                last_seen INTEGER NOT NULL,
                trusted INTEGER NOT NULL DEFAULT 0,
                handshake_ts INTEGER,
                public_key BLOB,
                service_id TEXT,
                identity_hash TEXT
            )
            """.trimIndent()
        )
        db.execSQL("ALTER TABLE peers ADD COLUMN owner_user_id TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE peers ADD COLUMN last_interaction INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE peers ADD COLUMN visibility TEXT NOT NULL DEFAULT 'OPEN'")
        db.execSQL("ALTER TABLE peers ADD COLUMN last_relay_attempt INTEGER NOT NULL DEFAULT 0")
        createPeerIndexes(db)
        createMessagesV8(db, ownerColumn = null)
        db.execSQL("ALTER TABLE messages ADD COLUMN owner_user_id TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_owner_scope ON messages(owner_user_id, sender_id, receiver_id, timestamp)")
        createDtnPending(db)
        seed(db, legacyTrusted = true)
    }

    /** users table without a UNIQUE constraint, holding two accounts with the same username. */
    fun createDuplicateUsernameV8(context: Context, name: String) = create(context, name, version = 8) { db ->
        db.execSQL(
            """
            CREATE TABLE users (
                id TEXT PRIMARY KEY,
                username TEXT NOT NULL,
                email TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                profile_picture BLOB,
                created_at INTEGER NOT NULL,
                last_seen INTEGER NOT NULL,
                is_current INTEGER NOT NULL DEFAULT 0,
                device_info TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_users_username ON users(username)")
        insertUser(db, id = "dup-old", username = "same", isCurrent = false, lastSeen = 100L)
        insertUser(db, id = "dup-current", username = "same", isCurrent = true, lastSeen = 50L)
        insertUser(db, id = "dup-other", username = "unique", isCurrent = false, lastSeen = 10L)
    }

    /** Any pre-v8 file; Room must drop and recreate it. */
    fun createLegacy(context: Context, name: String, version: Int) = create(context, name, version) { db ->
        db.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE)")
        db.execSQL("INSERT INTO users (id, username) VALUES ('legacy', 'legacy')")
        db.execSQL("CREATE TABLE peers (device_id TEXT PRIMARY KEY, trusted INTEGER NOT NULL DEFAULT 0)")
    }

    private fun create(context: Context, name: String, version: Int, block: (SQLiteDatabase) -> Unit) {
        context.deleteDatabase(name)
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        try {
            block(db)
            db.version = version
        } finally {
            db.close()
        }
    }

    private fun createPeerIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_peers_owner_lookup ON peers(owner_user_id, last_seen)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_peers_owner_interaction ON peers(owner_user_id, last_interaction)")
    }

    private fun createMessagesV8(db: SQLiteDatabase, ownerColumn: String?) {
        val owner = ownerColumn?.let { ",\n    $it" } ?: ""
        db.execSQL(
            """
            CREATE TABLE messages (
                message_id TEXT PRIMARY KEY,
                sender_id TEXT NOT NULL,
                receiver_id TEXT NOT NULL,
                payload_type INTEGER NOT NULL,
                content BLOB NOT NULL,
                timestamp INTEGER NOT NULL,
                is_local INTEGER NOT NULL$owner
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_conversation ON messages(sender_id, receiver_id, timestamp)")
        if (ownerColumn != null) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_owner_scope ON messages(owner_user_id, sender_id, receiver_id, timestamp)")
        }
    }

    private fun createDtnPending(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE dtn_pending (
                bundle_id TEXT PRIMARY KEY,
                serialized_bundle BLOB NOT NULL,
                target_device_id TEXT,
                mode TEXT NOT NULL,
                expiry_at INTEGER NOT NULL,
                hop_count INTEGER NOT NULL DEFAULT 0,
                last_attempt_at INTEGER NOT NULL DEFAULT 0,
                attempted_peers TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dtn_pending_expiry ON dtn_pending(expiry_at)")
    }

    private fun insertUser(
        db: SQLiteDatabase,
        id: String,
        username: String,
        isCurrent: Boolean,
        lastSeen: Long,
        picture: ByteArray? = null,
        deviceInfo: String? = null
    ) {
        db.insertOrThrow("users", null, ContentValues().apply {
            put("id", id)
            put("username", username)
            put("email", "")
            put("password_hash", "hash-$id")
            put("profile_picture", picture)
            put("created_at", 1L)
            put("last_seen", lastSeen)
            put("is_current", if (isCurrent) 1 else 0)
            put("device_info", deviceInfo)
        })
    }

    private fun seed(db: SQLiteDatabase, legacyTrusted: Boolean) {
        insertUser(db, CURRENT_USER_ID, "alice", isCurrent = true, lastSeen = 2_000L, picture = ByteArray(PICTURE_SIZE) { 7 })
        insertUser(db, OTHER_USER_ID, "bob", isCurrent = false, lastSeen = 1_000L, deviceInfo = """{"firstName":"Bob"}""")

        fun peer(
            deviceId: String?,
            visibility: String,
            lastSeen: Long,
            handshake: Long?,
            lastInteraction: Long,
            key: ByteArray? = null,
            trusted: Int = 0
        ) = ContentValues().apply {
            put("device_id", deviceId)
            put("display_name", "name-$deviceId")
            put("last_endpoint", "ep-$deviceId")
            put("last_seen", lastSeen)
            put("visibility", visibility)
            put("handshake_ts", handshake)
            put("public_key", key)
            put("service_id", "svc")
            put("identity_hash", "hash-$deviceId")
            put("owner_user_id", CURRENT_USER_ID)
            put("last_interaction", lastInteraction)
            put("last_relay_attempt", 5L)
            if (legacyTrusted) put("trusted", trusted)
        }
        db.insertOrThrow("peers", null, peer("p-trusted", "TRUSTED", 100, 150, 900, key = byteArrayOf(1, 2, 3)))
        db.insertOrThrow("peers", null, peer("p-blocked", "blocked", 100, null, 800))
        db.insertOrThrow("peers", null, peer("p-weird", "weird", 100, null, 700))
        db.insertOrThrow("peers", null, peer("p-backfill-hs", "OPEN", 300, 400, 0))
        db.insertOrThrow("peers", null, peer("p-backfill-seen", "OPEN", 350, null, 0))
        if (legacyTrusted) {
            db.insertOrThrow("peers", null, peer("p-legacy-trusted", "OPEN", 100, null, 600, trusted = 1))
        }
        db.insertOrThrow("peers", null, peer(null, "OPEN", 100, null, 500))

        fun message(id: String?, sender: String, receiver: String, ts: Long, local: Int) = ContentValues().apply {
            put("message_id", id)
            put("sender_id", sender)
            put("receiver_id", receiver)
            put("payload_type", 1)
            put("content", "msg-$id".toByteArray())
            put("timestamp", ts)
            put("is_local", local)
            put("owner_user_id", CURRENT_USER_ID)
        }
        db.insertOrThrow("messages", null, message("m1", LOCAL_DEVICE, "p-trusted", 10, 1))
        db.insertOrThrow("messages", null, message("m2", "p-trusted", LOCAL_DEVICE, 20, 0))
        db.insertOrThrow("messages", null, message("m3", LOCAL_DEVICE, "p-trusted", 30, 1))
        db.insertOrThrow("messages", null, message("m4", "p-blocked", LOCAL_DEVICE, 15, 0))
        db.insertOrThrow("messages", null, message(null, LOCAL_DEVICE, "p-trusted", 40, 1))

        fun bundle(id: String, attempted: String?) = ContentValues().apply {
            put("bundle_id", id)
            put("serialized_bundle", byteArrayOf(9, 9))
            put("target_device_id", "p-trusted")
            put("mode", "STORE_AND_FORWARD")
            put("expiry_at", 99_999L)
            put("hop_count", 1)
            put("last_attempt_at", 3L)
            put("attempted_peers", attempted)
            put("created_at", 1L)
        }
        db.insertOrThrow("dtn_pending", null, bundle("b-null", null))
        db.insertOrThrow("dtn_pending", null, bundle("b-csv", "a,b"))
    }

    /** Row counts the migration must preserve (seeded rows minus the NULL-key rows). */
    fun expectedPeerCount(upgradedShape: Boolean) = if (upgradedShape) 6 else 5
    const val EXPECTED_USERS = 2
    const val EXPECTED_MESSAGES = 4
    const val EXPECTED_BUNDLES = 2
}
