package com.vulta.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** پیوست فایل؛ خود فایل بیرون DB با DEK رمز شده است. */
@Entity(
    tableName = "attachment",
    foreignKeys = [
        ForeignKey(
            entity = VaultItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(name = "idx_attachment_item", value = ["item_id"])]
)
data class AttachmentEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "sha256") val sha256: String,
    @ColumnInfo(name = "nonce") val nonce: ByteArray,
    @ColumnInfo(name = "created_at") val createdAt: Long
) {
    override fun equals(other: Any?): Boolean = other is AttachmentEntity && other.id == id
    override fun hashCode(): Int = id.hashCode()
}

/**
 * حساب TOTP.
 *
 * ⚠️ سه فیلد `issuer`/`account_name`/`secret` با **یک** nonce ذخیره می‌شوند ولی
 * هر کدام با **کلید زیرمجموعه‌ی متفاوتی** (HKDF از DEK با info متفاوت) رمز
 * می‌شوند. این اصلاح امنیتی نسبت به DDL مرجع است — «یک nonce برای سه فیلد» با
 * کلید مشترک یعنی nonce-reuse در GCM که فاجعه است. توضیح در DEVELOPER.md.
 */
@Entity(
    tableName = "totp_account",
    foreignKeys = [
        ForeignKey(
            entity = VaultEntity::class,
            parentColumns = ["id"],
            childColumns = ["vault_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = VaultItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(name = "idx_totp_vault", value = ["vault_id"]),
        Index(name = "idx_totp_item", value = ["item_id"])
    ]
)
data class TotpAccountEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    @ColumnInfo(name = "item_id") val itemId: String? = null,
    @ColumnInfo(name = "issuer") val issuer: ByteArray,
    @ColumnInfo(name = "account_name") val accountName: ByteArray,
    @ColumnInfo(name = "secret") val secret: ByteArray,
    @ColumnInfo(name = "nonce") val nonce: ByteArray,
    @ColumnInfo(name = "digits") val digits: Int = 6,
    @ColumnInfo(name = "period") val period: Int = 30,
    /** SHA1 | SHA256 | SHA512 */
    @ColumnInfo(name = "algorithm") val algorithm: String = "SHA1",
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
) {
    override fun equals(other: Any?): Boolean = other is TotpAccountEntity && other.id == id
    override fun hashCode(): Int = id.hashCode()
}

/** نسخه‌ی قبلی یک آیتم (payload رمزشده) — حداکثر ۱۰ نسخه، پاک‌سازی در Repository. */
@Entity(
    tableName = "item_revision",
    foreignKeys = [
        ForeignKey(
            entity = VaultItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(name = "idx_revision_item", value = ["item_id", "saved_at"])]
)
data class ItemRevisionEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "payload") val payload: ByteArray,
    @ColumnInfo(name = "nonce") val nonce: ByteArray,
    @ColumnInfo(name = "version") val version: Int,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    @ColumnInfo(name = "device_id") val deviceId: String
) {
    override fun equals(other: Any?): Boolean = other is ItemRevisionEntity && other.id == id
    override fun hashCode(): Int = id.hashCode()
}
