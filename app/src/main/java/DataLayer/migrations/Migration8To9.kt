// Migration8To9 - Moves the hand-written SQLiteOpenHelper schema (v8) onto Room (v9).
package DataLayer.migrations

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Rebuilds every table so it matches Room's generated schema exactly, keeping all rows.
 *
 * The v8 schema can't be validated by Room as-is:
 *  - every primary key was a nullable `TEXT PRIMARY KEY`;
 *  - `users.username` uniqueness was an inline column constraint, not a named unique index;
 *  - installs that came up through the old upgrade path carry extra columns (`peers.trusted`)
 *    and different column defaults than fresh installs;
 *  - `peers` is re-keyed to (owner_user_id, device_id).
 *
 * For each table: drop the old index names, create `<t>_new` with Room's DDL and indexes, copy
 * rows with INSERT OR IGNORE (so a duplicate can never abort the migration), then drop the old
 * table and rename. Room already runs this inside a transaction.
 *
 * The DDL below is copied from app/schemas/DataLayer.NexaDatabase/9.json. If an entity changes,
 * that needs a new schema version and a new migration, not an edit here.
 */
val MIGRATION_8_9: Migration = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        rebuild(db, USERS)
        rebuild(db, PEERS)
        rebuild(db, MESSAGES)
        rebuild(db, DTN_PENDING)
    }
}

private const val TAG = "NexaMigration"

private class TableSpec(
    val name: String,
    /** Room's CREATE TABLE statement with the table name left as `{T}`. */
    val createSql: String,
    /** Room's CREATE INDEX statements with the table name left as `{T}`. */
    val indexSql: List<String>,
    val indexNames: List<String>,
    /** Rows that can be copied (non-null key columns). */
    val copyableWhere: String,
    /** INSERT ... SELECT copying rows from the old table into `{T}`. */
    val copySql: String
)

private fun String.forTable(table: String) = replace("{T}", table)

private fun rebuild(db: SupportSQLiteDatabase, spec: TableSpec) {
    val t = spec.name
    val tNew = "${t}_new"

    if (!tableExists(db, t)) {
        db.execSQL(spec.createSql.forTable(t))
        spec.indexSql.forEach { db.execSQL(it.forTable(t)) }
        return
    }

    val sourceCount = count(db, "SELECT COUNT(*) FROM `$t` WHERE ${spec.copyableWhere}")

    // Index names are global in SQLite, so free them before creating them on the new table.
    spec.indexNames.forEach { db.execSQL("DROP INDEX IF EXISTS `$it`") }
    db.execSQL("DROP TABLE IF EXISTS `$tNew`")
    db.execSQL(spec.createSql.forTable(tNew))
    spec.indexSql.forEach { db.execSQL(it.forTable(tNew)) }

    db.execSQL(spec.copySql.forTable(tNew))

    db.execSQL("DROP TABLE `$t`")
    db.execSQL("ALTER TABLE `$tNew` RENAME TO `$t`")

    val copied = count(db, "SELECT COUNT(*) FROM `$t`")
    if (copied != sourceCount) {
        Log.w(TAG, "Table $t: copied $copied of $sourceCount rows (duplicates dropped)")
    }
}

private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean =
    db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(table)).use {
        it.moveToFirst()
    }

private fun count(db: SupportSQLiteDatabase, sql: String): Long =
    db.query(sql).use { if (it.moveToFirst()) it.getLong(0) else 0L }

private val USERS = TableSpec(
    name = "users",
    createSql = "CREATE TABLE IF NOT EXISTS `{T}` (`id` TEXT NOT NULL, `username` TEXT NOT NULL, " +
        "`email` TEXT NOT NULL, `password_hash` TEXT NOT NULL, `profile_picture` BLOB, " +
        "`created_at` INTEGER NOT NULL, `last_seen` INTEGER NOT NULL, " +
        "`is_current` INTEGER NOT NULL DEFAULT 0, `device_info` TEXT, PRIMARY KEY(`id`))",
    indexSql = listOf(
        "CREATE UNIQUE INDEX IF NOT EXISTS `idx_users_username` ON `{T}` (`username`)"
    ),
    indexNames = listOf("idx_users_username"),
    copyableWhere = "id IS NOT NULL AND username IS NOT NULL",
    // Current / most recently seen account first, so it wins if usernames collide.
    copySql = """
        INSERT OR IGNORE INTO `{T}`
            (id, username, email, password_hash, profile_picture, created_at, last_seen, is_current, device_info)
        SELECT id, username, COALESCE(email, ''), COALESCE(password_hash, ''), profile_picture,
               COALESCE(created_at, 0), COALESCE(last_seen, 0), COALESCE(is_current, 0), device_info
        FROM users
        WHERE id IS NOT NULL AND username IS NOT NULL
        ORDER BY COALESCE(is_current, 0) DESC, COALESCE(last_seen, 0) DESC
    """.trimIndent()
)

private val PEERS = TableSpec(
    name = "peers",
    createSql = "CREATE TABLE IF NOT EXISTS `{T}` (`device_id` TEXT NOT NULL, `display_name` TEXT, " +
        "`last_endpoint` TEXT, `last_seen` INTEGER NOT NULL, `visibility` TEXT NOT NULL DEFAULT 'OPEN', " +
        "`handshake_ts` INTEGER, `public_key` BLOB, `service_id` TEXT, `identity_hash` TEXT, " +
        "`owner_user_id` TEXT NOT NULL, `last_interaction` INTEGER NOT NULL DEFAULT 0, " +
        "`last_relay_attempt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`owner_user_id`, `device_id`))",
    indexSql = listOf(
        "CREATE INDEX IF NOT EXISTS `idx_peers_owner_lookup` ON `{T}` (`owner_user_id`, `last_seen`)",
        "CREATE INDEX IF NOT EXISTS `idx_peers_owner_interaction` ON `{T}` (`owner_user_id`, `last_interaction`)"
    ),
    indexNames = listOf("idx_peers_owner_lookup", "idx_peers_owner_interaction"),
    copyableWhere = "device_id IS NOT NULL AND owner_user_id IS NOT NULL",
    // Visibility is normalised like PeerVisibility.fromDatabaseValue. last_interaction is
    // back-filled with the same fallback the old cursor mapper applied on every read.
    // The legacy `trusted` column (old upgrade path only) is intentionally not copied.
    copySql = """
        INSERT OR IGNORE INTO `{T}`
            (device_id, display_name, last_endpoint, last_seen, visibility, handshake_ts, public_key,
             service_id, identity_hash, owner_user_id, last_interaction, last_relay_attempt)
        SELECT device_id, display_name, last_endpoint, COALESCE(last_seen, 0),
               CASE UPPER(COALESCE(visibility, ''))
                   WHEN 'TRUSTED' THEN 'TRUSTED'
                   WHEN 'BLOCKED' THEN 'BLOCKED'
                   ELSE 'OPEN'
               END,
               handshake_ts, public_key, service_id, identity_hash, owner_user_id,
               CASE
                   WHEN COALESCE(last_interaction, 0) > 0 THEN last_interaction
                   WHEN handshake_ts IS NOT NULL THEN MAX(COALESCE(last_seen, 0), handshake_ts)
                   ELSE COALESCE(last_seen, 0)
               END,
               COALESCE(last_relay_attempt, 0)
        FROM peers
        WHERE device_id IS NOT NULL AND owner_user_id IS NOT NULL
    """.trimIndent()
)

private val MESSAGES = TableSpec(
    name = "messages",
    createSql = "CREATE TABLE IF NOT EXISTS `{T}` (`message_id` TEXT NOT NULL, `sender_id` TEXT NOT NULL, " +
        "`receiver_id` TEXT NOT NULL, `payload_type` INTEGER NOT NULL, `content` BLOB NOT NULL, " +
        "`timestamp` INTEGER NOT NULL, `is_local` INTEGER NOT NULL, `owner_user_id` TEXT NOT NULL, " +
        "PRIMARY KEY(`message_id`))",
    indexSql = listOf(
        "CREATE INDEX IF NOT EXISTS `idx_messages_conversation` ON `{T}` (`sender_id`, `receiver_id`, `timestamp`)",
        "CREATE INDEX IF NOT EXISTS `idx_messages_owner_scope` ON `{T}` (`owner_user_id`, `sender_id`, `receiver_id`, `timestamp`)"
    ),
    indexNames = listOf("idx_messages_conversation", "idx_messages_owner_scope"),
    copyableWhere = "message_id IS NOT NULL AND sender_id IS NOT NULL AND receiver_id IS NOT NULL",
    copySql = """
        INSERT OR IGNORE INTO `{T}`
            (message_id, sender_id, receiver_id, payload_type, content, timestamp, is_local, owner_user_id)
        SELECT message_id, sender_id, receiver_id, COALESCE(payload_type, 0), COALESCE(content, X''),
               COALESCE(timestamp, 0), COALESCE(is_local, 0), COALESCE(owner_user_id, '')
        FROM messages
        WHERE message_id IS NOT NULL AND sender_id IS NOT NULL AND receiver_id IS NOT NULL
    """.trimIndent()
)

private val DTN_PENDING = TableSpec(
    name = "dtn_pending",
    createSql = "CREATE TABLE IF NOT EXISTS `{T}` (`bundle_id` TEXT NOT NULL, `serialized_bundle` BLOB NOT NULL, " +
        "`target_device_id` TEXT, `mode` TEXT NOT NULL, `expiry_at` INTEGER NOT NULL, " +
        "`hop_count` INTEGER NOT NULL DEFAULT 0, `last_attempt_at` INTEGER NOT NULL DEFAULT 0, " +
        "`attempted_peers` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL, PRIMARY KEY(`bundle_id`))",
    indexSql = listOf(
        "CREATE INDEX IF NOT EXISTS `idx_dtn_pending_expiry` ON `{T}` (`expiry_at`)"
    ),
    indexNames = listOf("idx_dtn_pending_expiry"),
    copyableWhere = "bundle_id IS NOT NULL AND serialized_bundle IS NOT NULL",
    copySql = """
        INSERT OR IGNORE INTO `{T}`
            (bundle_id, serialized_bundle, target_device_id, mode, expiry_at, hop_count, last_attempt_at,
             attempted_peers, created_at)
        SELECT bundle_id, serialized_bundle, target_device_id, COALESCE(mode, ''), COALESCE(expiry_at, 0),
               COALESCE(hop_count, 0), COALESCE(last_attempt_at, 0), COALESCE(attempted_peers, ''),
               COALESCE(created_at, 0)
        FROM dtn_pending
        WHERE bundle_id IS NOT NULL AND serialized_bundle IS NOT NULL
    """.trimIndent()
)
