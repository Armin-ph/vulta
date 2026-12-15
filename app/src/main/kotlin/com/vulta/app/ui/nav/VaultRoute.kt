package com.vulta.app.ui.nav

import com.vulta.app.data.model.ItemType

/**
 * مسیرهای تودرتوی تب گاوصندوق و ابزارها.
 *
 * چرا رشته و نه شیء؟ برای `rememberSaveable`: کلاس `sealed` بدون `Saver` ذخیره
 * نمی‌شود ولی `String` می‌شود. تبدیل در [fromKey] انجام می‌شود و هر مقدار
 * ناشناخته به `null` (یعنی «ریشه») نگاشت می‌شود — پس وضعیت ذخیره‌شده‌ی نسخه‌های
 * قدیمی‌تر هم اپ را نمی‌شکند.
 *
 * ⚠️ هیچ **راز**ی داخل کلید نمی‌رود: `rememberSaveable` به `Bundle` و
 * `onSaveInstanceState` می‌رود که ممکن است سیستم روی دیسک بنویسد. رمز پیش‌پر
 * از سازندهٔ رمز در حافظهٔ MainShell نگه داشته می‌شود، نه اینجا.
 *
 * قالب کلیدها:
 *  • `detail:<itemId>`
 *  • `editor:<itemId>`    (ویرایش)
 *  • `editor:new:<TYPE>`  (ساخت)
 *  • `categories`
 *  • `trash`
 *  • `generator`
 *  • `authenticator`
 *  • `security`
 *  • `backup`
 */
sealed interface VaultRoute {
    data class Detail(val itemId: String) : VaultRoute
    data class Editor(val itemId: String?, val type: ItemType) : VaultRoute
    data object Categories : VaultRoute
    data object Trash : VaultRoute
    data object Generator : VaultRoute
    data object Authenticator : VaultRoute
    data object Security : VaultRoute
    data object Backup : VaultRoute

    fun toKey(): String = when (this) {
        is Detail -> "detail:$itemId"
        is Editor -> if (itemId == null) "editor:new:${type.name}" else "editor:$itemId"
        Categories -> "categories"
        Trash -> "trash"
        Generator -> "generator"
        Authenticator -> "authenticator"
        Security -> "security"
        Backup -> "backup"
    }

    companion object {
        fun fromKey(key: String?): VaultRoute? {
            if (key.isNullOrBlank()) return null
            return when {
                key.startsWith("detail:") ->
                    Detail(key.removePrefix("detail:")).takeIf { it.itemId.isNotBlank() }

                key.startsWith("editor:new:") ->
                    Editor(
                        itemId = null,
                        type = ItemType.fromName(key.removePrefix("editor:new:"))
                    )

                key.startsWith("editor:") ->
                    Editor(itemId = key.removePrefix("editor:"), type = ItemType.WEBSITE)
                        .takeIf { it.itemId != null && it.itemId.isNotBlank() }

                key == "categories" -> Categories
                key == "trash" -> Trash
                key == "generator" -> Generator
                key == "authenticator" -> Authenticator
                key == "security" -> Security
                key == "backup" -> Backup
                else -> null
            }
        }
    }
}
