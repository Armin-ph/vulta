package com.vulta.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * دسته‌بندی. نام دسته عمداً بدون رمز است (تصمیم `docs/03` §۱).
 * دسته‌های سیستمی `id` ثابت دارند (sys.*) و ترجمه در UI انجام می‌شود.
 */
@Entity(
    tableName = "category",
    foreignKeys = [
        ForeignKey(
            entity = VaultEntity::class,
            parentColumns = ["id"],
            childColumns = ["vault_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(name = "idx_category_vault", value = ["vault_id"])]
)
data class CategoryEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "color_hex") val colorHex: String,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_system") val isSystem: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "tag",
    foreignKeys = [
        ForeignKey(
            entity = VaultEntity::class,
            parentColumns = ["id"],
            childColumns = ["vault_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(name = "idx_tag_unique", value = ["vault_id", "name"], unique = true)]
)
data class TagEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "color_hex") val colorHex: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

/** رابطه‌ی many-to-many آیتم↔تگ. */
@Entity(
    tableName = "item_tag",
    primaryKeys = ["item_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = VaultItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(name = "idx_item_tag_tag", value = ["tag_id"])]
)
data class ItemTagEntity(
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "tag_id") val tagId: String
)
