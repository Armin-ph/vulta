package com.vulta.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول vault — امروز فقط یک ردیف؛ از ابتدا پارتیشن‌شده تا Decoy (فاز ۱٫۲)
 * بدون migration اضافه شود.
 *
 * نام ستون‌ها دقیقاً مطابق DDL مرجع در `docs/03` است.
 */
@Entity(tableName = "vault")
data class VaultEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int = 1,
    @ColumnInfo(name = "last_unlock_at") val lastUnlockAt: Long? = null
)

/**
 * جدول vault_item — قلب دیتابیس.
 *
 * رمزنگاری: ستون‌های `payload` (BLOB) و `nonce` با AES-256-GCM و
 * AAD = `vulta:v1:item|id|type|schema` (تطابق با `Aad.item`).
 * بقیه ستون‌ها متادیتای مسیریابی‌اند و عمداً بدون رمز.
 *
 * ⚠️ ایندکس partial (favorite=1 و deleted_at IS NOT NULL) را Room نمی‌تواند
 * تعریف کند؛ معادل کامل‌ستونه گذاشته شده — برای حجم داده‌ی ما همان اثر.
 */
@Entity(
    tableName = "vault_item",
    foreignKeys = [
        ForeignKey(
            entity = VaultEntity::class,
            parentColumns = ["id"],
            childColumns = ["vault_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(name = "idx_item_vault_live", value = ["vault_id", "deleted_at"]),
        Index(name = "idx_item_type", value = ["type"]),
        Index(name = "idx_item_category", value = ["category_id"]),
        Index(name = "idx_item_updated", value = ["updated_at"]),
        Index(name = "idx_item_favorite", value = ["favorite"]),
        Index(name = "idx_item_purge", value = ["purge_after"])
    ]
)
data class VaultItemEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    /** مقدار خام enum ItemType — تبدیل در Repository، نه در Room. */
    @ColumnInfo(name = "type") val type: String,
    @ColumnInfo(name = "category_id") val categoryId: String? = null,
    @ColumnInfo(name = "favorite") val favorite: Boolean = false,
    @ColumnInfo(name = "payload") val payload: ByteArray,
    @ColumnInfo(name = "nonce") val nonce: ByteArray,
    @ColumnInfo(name = "payload_schema") val payloadSchema: Int = 1,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_password_change") val lastPasswordChange: Long? = null,
    /** نسخه‌ی Lamport per-item برای Sync. */
    @ColumnInfo(name = "version") val version: Int = 1,
    @ColumnInfo(name = "last_writer_device") val lastWriterDevice: String,
    /** tombstone: NULL = زنده. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "purge_after") val purgeAfter: Long? = null,
    /** عنوان نرمال‌شده برای مرتب‌سازی — نمایش از payload می‌آید. */
    @ColumnInfo(name = "sort_key") val sortKey: String? = null
) {
    // ByteArray محتوایی مقایسه نمی‌شود؛ Room همیشه بر اساس ستون‌ها می‌نویسد.
    override fun equals(other: Any?): Boolean =
        other is VaultItemEntity && other.id == id && other.version == version && other.updatedAt == updatedAt

    override fun hashCode(): Int = id.hashCode() * 31 + version
}
