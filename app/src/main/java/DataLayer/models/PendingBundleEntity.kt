// PendingBundleEntity - Room entity for outbound DTN bundles awaiting delivery (table `dtn_pending`).
// Created by Thanyani Nemukumbini.
// Date: 2025-08-19
package DataLayer.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dtn_pending",
    indices = [Index(value = ["expiry_at"], name = "idx_dtn_pending_expiry")]
)
data class PendingBundleEntity(
    @PrimaryKey
    @ColumnInfo(name = "bundle_id")
    val bundleId: String,
    @ColumnInfo(name = "serialized_bundle")
    val serializedBundle: ByteArray,
    @ColumnInfo(name = "target_device_id")
    val targetDeviceId: String?,
    @ColumnInfo(name = "mode")
    val mode: String,
    @ColumnInfo(name = "expiry_at")
    val expiryAt: Long,
    @ColumnInfo(name = "hop_count", defaultValue = "0")
    val hopCount: Int,
    @ColumnInfo(name = "last_attempt_at", defaultValue = "0")
    val lastAttemptAt: Long,
    @ColumnInfo(name = "attempted_peers", defaultValue = "''")
    val attemptedPeersCsv: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
