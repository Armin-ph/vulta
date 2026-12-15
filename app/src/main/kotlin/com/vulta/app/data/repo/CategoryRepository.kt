package com.vulta.app.data.repo

import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.db.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * دسته‌بندی‌ها. دسته‌های سیستمی `id` ثابت (sys.*) دارند و ترجمه در UI انجام
 * می‌شود؛ متن ذخیره‌شده فقط پیش‌فرض نمایش است (تصمیم `docs/03` §۱۰).
 */
class CategoryRepository(private val db: VultaDatabase) {

    data class SystemCategory(
        val id: String,
        val fallbackName: String,
        val colorHex: String,
        val iconKey: String
    )

    companion object {
        val DEFAULTS = listOf(
            SystemCategory("sys.bank", "بانک", "#2E7BFF", "bank"),
            SystemCategory("sys.email", "ایمیل", "#D99A2B", "mail"),
            SystemCategory("sys.social", "شبکه اجتماعی", "#7C5CFF", "chat"),
            SystemCategory("sys.server", "سرور و توسعه", "#00A98F", "server"),
            SystemCategory("sys.wifi", "وای‌فای", "#3BAA7A", "wifi"),
            SystemCategory("sys.license", "لایسنس", "#E86A6A", "key"),
            SystemCategory("sys.api", "API", "#9468C9", "api"),
            SystemCategory("sys.personal", "شخصی", "#2B8FD9", "folder")
        )
    }

    fun observe(vaultId: String): Flow<List<CategoryEntity>> =
        db.categoryDao().observeForVault(vaultId)

    /** ساخت دسته‌های سیستمی در اولین اجرا (idempotent). */
    suspend fun seedDefaults(vaultId: String) {
        if (db.categoryDao().countForVault(vaultId) > 0) return
        val now = System.currentTimeMillis()
        db.categoryDao().insertAll(
            DEFAULTS.mapIndexed { index, seed ->
                CategoryEntity(
                    id = seed.id,
                    vaultId = vaultId,
                    name = seed.fallbackName,
                    colorHex = seed.colorHex,
                    iconKey = seed.iconKey,
                    sortOrder = index,
                    isSystem = true,
                    createdAt = now
                )
            }
        )
    }

    suspend fun create(vaultId: String, name: String, colorHex: String, iconKey: String): String {
        val id = java.util.UUID.randomUUID().toString()
        val order = db.categoryDao().forVault(vaultId).maxOfOrNull { it.sortOrder } ?: -1
        db.categoryDao().upsert(
            CategoryEntity(
                id = id,
                vaultId = vaultId,
                name = name.trim(),
                colorHex = colorHex,
                iconKey = iconKey,
                sortOrder = order + 1,
                isSystem = false,
                createdAt = System.currentTimeMillis()
            )
        )
        return id
    }

    suspend fun rename(id: String, name: String) {
        val existing = db.categoryDao().getById(id) ?: return
        if (existing.isSystem) return // دسته سیستمی با ترجمه UI تغییر نام می‌دهد
        db.categoryDao().upsert(existing.copy(name = name.trim()))
    }

    /** حذف؛ آیتم‌ها با SET_NULL بی‌دسته می‌شوند (FK). */
    suspend fun delete(id: String) = db.categoryDao().delete(id)
}
