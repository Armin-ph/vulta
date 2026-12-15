package com.vulta.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * لاگ فعالیت — **هرگز** هیچ مقدار حساس در آن نیست؛ فقط نوع رویداد و شناسه‌ها.
 */
@Entity(
    tableName = "activity_log",
    indices = [Index(name = "idx_activity_ts", value = ["ts"])]
)
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    /** UNLOCK, LOCK, ITEM_CREATED, ITEM_UPDATED, ITEM_DELETED, ITEM_RESTORED,
     *  ITEM_PURGED, TOTP_SAVED, TOTP_DELETED, SYNC_OK, BACKUP_CREATED, MP_CHANGED ... */
    @ColumnInfo(name = "event") val event: String,
    @ColumnInfo(name = "item_id") val itemId: String? = null,
    /** JSON کوچک بدون محتوا، مثلاً {"count":3} */
    @ColumnInfo(name = "meta") val meta: String? = null,
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "ts") val ts: Long
)

/** فقط متادیتای بکاپ؛ خود فایل بیرون از DB است. */
@Entity(tableName = "backup_metadata")
data class BackupMetadataEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "file_uri") val fileUri: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "item_count") val itemCount: Int,
    /** AUTO | MANUAL */
    @ColumnInfo(name = "mode") val mode: String,
    /** VAULT_KEY | PASSWORD (هم‌نام با `BackupMode`) */
    @ColumnInfo(name = "enc_mode") val encMode: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "integrity_ok") val integrityOk: Boolean = true,
    @ColumnInfo(name = "note") val note: String? = null
)
