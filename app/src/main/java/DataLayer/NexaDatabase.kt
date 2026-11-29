// NexaDatabase - Room database holding users, peers, messages and DTN pending bundles.
package DataLayer

import DataLayer.dao.MessageDao
import DataLayer.dao.PeerDao
import DataLayer.dao.PendingBundleDao
import DataLayer.dao.UserDao
import DataLayer.migrations.MIGRATION_8_9
import DataLayer.models.PendingBundleEntity
import DataLayer.models.StoredMessageEntity
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Process-wide Room database stored in `nexa_local.db` (the same file the old SQLiteOpenHelper
 * used, so existing installs are migrated in place).
 *
 * Migration policy:
 *  - v8 (last SQLiteOpenHelper schema) -> v9: [MIGRATION_8_9], a data-preserving table rebuild.
 *  - v1..v7: destructive (never shipped; the old 6->7 path could already crash).
 *  - Downgrade: throws (Room default), so data is never dropped silently.
 */
@Database(
    entities = [
        UserEntity::class,
        PeerProfile::class,
        StoredMessageEntity::class,
        PendingBundleEntity::class
    ],
    version = NexaDatabase.VERSION,
    exportSchema = true
)
@TypeConverters(NexaTypeConverters::class)
abstract class NexaDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun peerDao(): PeerDao
    abstract fun messageDao(): MessageDao
    abstract fun pendingBundleDao(): PendingBundleDao

    companion object {
        const val DATABASE_NAME = "nexa_local.db"
        const val VERSION = 9

        @Volatile
        private var instance: NexaDatabase? = null

        fun getInstance(context: Context): NexaDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext, DATABASE_NAME).also { instance = it }
            }

        /**
         * Builds (but does not open) a database. The file is opened, and any migration run, on the
         * first DAO call, which always happens off the main thread because every DAO is suspend.
         */
        @VisibleForTesting
        internal fun build(context: Context, name: String): NexaDatabase =
            Room.databaseBuilder(context, NexaDatabase::class.java, name)
                .addMigrations(MIGRATION_8_9)
                .fallbackToDestructiveMigrationFrom(true, 1, 2, 3, 4, 5, 6, 7)
                // Not WAL: android:allowBackup=true has no backup rules, so a backup could capture
                // the .db file without its -wal file. Room then uses the device's default mode.
                .setJournalMode(JournalMode.TRUNCATE)
                .build()
    }
}
