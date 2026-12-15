package com.vulta.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.vulta.app.data.db.entity.ItemRevisionEntity
import com.vulta.app.data.db.entity.TotpAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TotpDao {

    @Query("SELECT * FROM totp_account WHERE vault_id = :vaultId ORDER BY sort_order ASC, created_at ASC")
    fun observeForVault(vaultId: String): Flow<List<TotpAccountEntity>>

    /** نسخه‌ی یک‌باره‌ی همان کوئری — بکاپ نیاز به لیست دارد، نه Flow. */
    @Query("SELECT * FROM totp_account WHERE vault_id = :vaultId ORDER BY sort_order ASC, created_at ASC")
    suspend fun forVault(vaultId: String): List<TotpAccountEntity>

    @Query("SELECT * FROM totp_account ORDER BY created_at ASC")
    suspend fun allRows(): List<TotpAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<TotpAccountEntity>)

    @Query("DELETE FROM totp_account")
    suspend fun deleteAll()

    @Query("SELECT * FROM totp_account WHERE id = :id")
    suspend fun getById(id: String): TotpAccountEntity?

    @Upsert
    suspend fun upsert(account: TotpAccountEntity)

    @Query("DELETE FROM totp_account WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM totp_account WHERE vault_id = :vaultId")
    suspend fun countForVault(vaultId: String): Int
}

@Dao
interface ItemRevisionDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(revision: ItemRevisionEntity)

    @Query("SELECT * FROM item_revision WHERE item_id = :itemId ORDER BY saved_at DESC")
    suspend fun forItem(itemId: String): List<ItemRevisionEntity>

    @Query("SELECT COUNT(*) FROM item_revision WHERE item_id = :itemId")
    suspend fun countForItem(itemId: String): Int

    /** نگه‌داشتن آخرین [keep] نسخه؛ بقیه حذف (سیاست §۸). */
    @Query(
        """
        DELETE FROM item_revision WHERE item_id = :itemId AND id NOT IN
        (SELECT id FROM item_revision WHERE item_id = :itemId ORDER BY saved_at DESC, version DESC LIMIT :keep)
        """
    )
    suspend fun trimTo(itemId: String, keep: Int)
}
