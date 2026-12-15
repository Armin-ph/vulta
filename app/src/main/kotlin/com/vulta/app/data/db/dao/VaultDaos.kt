package com.vulta.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.vulta.app.data.db.entity.VaultEntity
import com.vulta.app.data.db.entity.VaultItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {

    @Upsert
    suspend fun upsert(vault: VaultEntity)

    @Query("SELECT * FROM vault WHERE id = :id")
    suspend fun getById(id: String): VaultEntity?

    @Query("SELECT * FROM vault LIMIT 1")
    suspend fun firstVault(): VaultEntity?

    @Query("UPDATE vault SET last_unlock_at = :ts WHERE id = :id")
    suspend fun touchLastUnlock(id: String, ts: Long)

    @Query("DELETE FROM vault")
    suspend fun deleteAll()
}

data class TypeCountRow(val type: String, val count: Int)
data class SecurityCandidateRow(val id: String, val last_password_change: Long?)

@Dao
interface VaultItemDao {

    /** لیست زنده‌ی یک vault — کوئری مرجع `docs/03` §۷. */
    @Query(
        """
        SELECT * FROM vault_item
        WHERE vault_id = :vaultId AND deleted_at IS NULL
        ORDER BY favorite DESC, updated_at DESC
        """
    )
    fun observeLive(vaultId: String): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_item WHERE id = :id")
    suspend fun getById(id: String): VaultItemEntity?

    @Query("SELECT * FROM vault_item WHERE id = :id")
    fun observeById(id: String): Flow<VaultItemEntity?>

    @Upsert
    suspend fun upsert(item: VaultItemEntity)

    @Query("UPDATE vault_item SET deleted_at = :deletedAt, purge_after = :purgeAfter WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long, purgeAfter: Long)

    @Query("UPDATE vault_item SET deleted_at = NULL, purge_after = NULL WHERE id = :id")
    suspend fun restore(id: String)

    @Query("DELETE FROM vault_item WHERE id = :id")
    suspend fun purge(id: String)

    /** حذف خودکار Trash (روزانه) — کوئری مرجع §۷. */
    @Query("DELETE FROM vault_item WHERE purge_after IS NOT NULL AND purge_after < :now")
    suspend fun purgeDue(now: Long): Int

    @Query(
        """
        SELECT type, COUNT(*) AS count FROM vault_item
        WHERE vault_id = :vaultId AND deleted_at IS NULL GROUP BY type
        """
    )
    fun countsByType(vaultId: String): Flow<List<TypeCountRow>>

    /** آیتم‌های نیازمند رسیدگی امنیتی — بدون رمزگشایی (فقط کاندیدها). */
    @Query(
        """
        SELECT id, last_password_change FROM vault_item
        WHERE vault_id = :vaultId AND deleted_at IS NULL
          AND type IN ('WEBSITE','EMAIL','SOCIAL','BANKING','SERVER','SSH_FTP')
        """
    )
    suspend fun securityCandidates(vaultId: String): List<SecurityCandidateRow>

    @Query("SELECT COUNT(*) FROM vault_item WHERE vault_id = :vaultId AND deleted_at IS NULL")
    suspend fun countLive(vaultId: String): Int

    /** برای MaintenanceWorker (فاز ۱۲): شناسه‌های آماده‌ی حذف دائمی. */
    @Query("SELECT id FROM vault_item WHERE purge_after IS NOT NULL AND purge_after < :now")
    suspend fun idsDueForPurge(now: Long): List<String>

    /** سطل: فقط tombstoneها، تازه‌ترین حذف اول. */
    @Query(
        "SELECT * FROM vault_item WHERE vault_id = :vaultId AND deleted_at IS NOT NULL " +
            "ORDER BY deleted_at DESC"
    )
    fun observeTrashed(vaultId: String): Flow<List<VaultItemEntity>>

    // --- فاز ۹: بکاپ و بازگردانی ---

    /**
     * همه‌ی ردیف‌ها، **با** tombstoneها. بکاپ باید سطل را هم داشته باشد،
     * وگرنه بعد از بازگردانی چیزی برای بازیابی نمی‌ماند.
     */
    @Query("SELECT * FROM vault_item WHERE vault_id = :vaultId ORDER BY created_at ASC")
    suspend fun allRows(vaultId: String): List<VaultItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<VaultItemEntity>)

    @Query("DELETE FROM vault_item")
    suspend fun deleteAll()
}

@Dao
interface AttachmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(attachment: com.vulta.app.data.db.entity.AttachmentEntity)

    @Query("SELECT * FROM attachment WHERE item_id = :itemId")
    suspend fun forItem(itemId: String): List<com.vulta.app.data.db.entity.AttachmentEntity>

    @Query("DELETE FROM attachment WHERE id = :id")
    suspend fun delete(id: String)
}
