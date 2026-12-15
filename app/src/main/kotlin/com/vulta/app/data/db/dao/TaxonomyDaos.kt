package com.vulta.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.vulta.app.data.db.entity.CategoryEntity
import com.vulta.app.data.db.entity.ItemTagEntity
import com.vulta.app.data.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM category WHERE vault_id = :vaultId ORDER BY sort_order ASC, name ASC")
    fun observeForVault(vaultId: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE vault_id = :vaultId ORDER BY sort_order ASC")
    suspend fun forVault(vaultId: String): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM category WHERE vault_id = :vaultId")
    suspend fun countForVault(vaultId: String): Int

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Upsert
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: String)

    // --- فاز ۹: بازگردانی کامل ---

    @Query("SELECT * FROM category ORDER BY sort_order ASC, name ASC")
    suspend fun allRows(): List<CategoryEntity>

    @Query("DELETE FROM category")
    suspend fun deleteAll()
}

data class TagAssignmentRow(
    val item_id: String,
    val tag_id: String,
    val name: String,
    val color_hex: String
)

@Dao
interface TagDao {

    @Query("SELECT * FROM tag WHERE vault_id = :vaultId ORDER BY name ASC")
    fun observeForVault(vaultId: String): Flow<List<TagEntity>>

    @Query("SELECT * FROM tag WHERE vault_id = :vaultId ORDER BY name ASC")
    suspend fun forVault(vaultId: String): List<TagEntity>

    @Query("SELECT * FROM tag WHERE vault_id = :vaultId AND name = :name LIMIT 1")
    suspend fun byName(vaultId: String, name: String): TagEntity?

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Query("UPDATE tag SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM tag WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM item_tag WHERE item_id = :itemId")
    suspend fun clearTagsForItem(itemId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun assignTags(links: List<ItemTagEntity>)

    /** درج گروهی تگ — فقط در بازگردانی (فاز ۹). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(tags: List<TagEntity>)

    /**
     * تگ‌های آیتم‌های زنده‌ی یک vault (برای اتصال به لیست بدون N+1).
     */
    @Query(
        """
        SELECT it.item_id AS item_id, t.id AS tag_id, t.name AS name, t.color_hex AS color_hex
        FROM item_tag it
        JOIN tag t ON t.id = it.tag_id
        JOIN vault_item vi ON vi.id = it.item_id
        WHERE vi.vault_id = :vaultId AND vi.deleted_at IS NULL
        """
    )
    fun observeAssignments(vaultId: String): Flow<List<TagAssignmentRow>>

    @Transaction
    suspend fun replaceItemTags(itemId: String, links: List<ItemTagEntity>) {
        clearTagsForItem(itemId)
        assignTags(links)
    }

    // --- فاز ۹: بکاپ و بازگردانی ---

    /** نسخه‌ی یک‌باره‌ی [observeAssignments] برای بکاپ. */
    @Query(
        """
        SELECT it.item_id AS item_id, t.id AS tag_id, t.name AS name, t.color_hex AS color_hex
        FROM item_tag it
        JOIN tag t ON t.id = it.tag_id
        JOIN vault_item vi ON vi.id = it.item_id
        WHERE vi.vault_id = :vaultId
        """
    )
    suspend fun assignments(vaultId: String): List<TagAssignmentRow>

    @Query("SELECT * FROM tag ORDER BY name ASC")
    suspend fun allRows(): List<TagEntity>

    @Query("DELETE FROM item_tag")
    suspend fun clearAllLinks()

    @Query("DELETE FROM tag")
    suspend fun deleteAll()
}
