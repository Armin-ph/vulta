package com.vulta.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * دفتر تغییرات برای Sync افزایشی (فاز ۱۱).
 * هیچ آیتمی بدون ردیف change_log نوشته نمی‌شود (قاعده‌ی `docs/03` §۵).
 */
@Entity(
    tableName = "change_log",
    indices = [Index(name = "idx_change_device_seq", value = ["device_id", "seq"])]
)
data class ChangeLogEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "seq") val seq: Long = 0,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    /** UPSERT | DELETE | PURGE */
    @ColumnInfo(name = "op") val op: String,
    @ColumnInfo(name = "version") val version: Int,
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "ts") val ts: Long,
    /** SHA-256 کوتاه ciphertext برای تشخیص تغییر واقعی. */
    @ColumnInfo(name = "payload_digest") val payloadDigest: String? = null
)

/** دستگاه جفت‌شده (فاز ۱۰). کلید عمومی X25519 و PSK رمزشده با DEK. */
@Entity(tableName = "trusted_device")
data class TrustedDeviceEntity(
    @PrimaryKey @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "model") val model: String? = null,
    @ColumnInfo(name = "os_version") val osVersion: String? = null,
    @ColumnInfo(name = "public_key") val publicKey: ByteArray,
    @ColumnInfo(name = "link_secret") val linkSecret: ByteArray,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "last_sync_at") val lastSyncAt: Long? = null,
    @ColumnInfo(name = "last_seen_ip") val lastSeenIp: String? = null,
    /** TRUSTED | REVOKED */
    @ColumnInfo(name = "status") val status: String = "TRUSTED",
    @ColumnInfo(name = "sync_enabled") val syncEnabled: Boolean = true
) {
    override fun equals(other: Any?): Boolean = other is TrustedDeviceEntity && other.deviceId == deviceId
    override fun hashCode(): Int = deviceId.hashCode()
}

/** وضعیت sync برای هر همتا. */
@Entity(
    tableName = "sync_state",
    foreignKeys = [
        ForeignKey(
            entity = TrustedDeviceEntity::class,
            parentColumns = ["device_id"],
            childColumns = ["peer_device_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SyncStateEntity(
    @PrimaryKey @ColumnInfo(name = "peer_device_id") val peerDeviceId: String,
    @ColumnInfo(name = "last_local_seq") val lastLocalSeq: Long = 0,
    @ColumnInfo(name = "last_remote_seq") val lastRemoteSeq: Long = 0,
    @ColumnInfo(name = "last_sync_at") val lastSyncAt: Long? = null,
    /** OK | ABORTED | CONFLICT */
    @ColumnInfo(name = "last_result") val lastResult: String? = null
)

/** تعارض sync — هرگز بازنویسی بی‌اطلاع نمی‌شود. */
@Entity(
    tableName = "sync_conflict",
    indices = [Index(name = "idx_conflict_open", value = ["resolved_at"])]
)
data class SyncConflictEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "local_version") val localVersion: Int,
    @ColumnInfo(name = "remote_version") val remoteVersion: Int,
    @ColumnInfo(name = "remote_payload") val remotePayload: ByteArray,
    @ColumnInfo(name = "remote_nonce") val remoteNonce: ByteArray,
    @ColumnInfo(name = "remote_device") val remoteDevice: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "resolved_at") val resolvedAt: Long? = null,
    /** LOCAL | REMOTE | MERGED | DELETED */
    @ColumnInfo(name = "resolution") val resolution: String? = null
) {
    override fun equals(other: Any?): Boolean = other is SyncConflictEntity && other.id == id
    override fun hashCode(): Int = id.hashCode()
}
