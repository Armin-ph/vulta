package com.vulta.app.data.repo

import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.db.dao.TagAssignmentRow
import com.vulta.app.data.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow

/** تگ‌ها: ساخت، تغییر نام، حذف. اتصال تگ به آیتم در VaultRepository انجام می‌شود. */
class TagRepository(private val db: VultaDatabase) {

    fun observe(vaultId: String): Flow<List<TagEntity>> =
        db.tagDao().observeForVault(vaultId)

    /** نقشه‌ی آیتم→تگ برای لیست اصلی. */
    fun observeAssignments(vaultId: String): Flow<List<TagAssignmentRow>> =
        db.tagDao().observeAssignments(vaultId)

    suspend fun byName(vaultId: String, name: String): TagEntity? =
        db.tagDao().byName(vaultId, name.trim())

    suspend fun rename(tagId: String, newName: String) {
        db.tagDao().rename(tagId, newName.trim())
    }

    /** حذف تگ؛ پیوندها با FK CASCADE پاک می‌شوند. */
    suspend fun delete(tagId: String) = db.tagDao().delete(tagId)
}
