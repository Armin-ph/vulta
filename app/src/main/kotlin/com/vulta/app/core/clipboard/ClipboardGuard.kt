package com.vulta.app.core.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import com.vulta.app.core.util.Logx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * کپی امن با پاک‌سازی خودکار.
 *
 * قاعده (`docs/09` فاز ۵): هر رمز/مقدار حساس که کپی می‌شود، پس از
 * [clearAfterMillis] از کلیپ‌بورد پاک می‌شود.
 *
 * دو نکته‌ی مهم که ساده‌انگاری می‌شکند:
 *  ۱. **پاک کردن کورکورانه ممنوع:** اگر کاربر در این فاصله چیز دیگری کپی کرده
 *     باشد، کلیپ‌بورد مال ما نیست — پاکش نمی‌کنیم. مقایسه با [lastCopied] انجام
 *     می‌شود.
 *  ۲. **حساس علامت می‌خورد:** روی API 33+ پرچم `EXTRA_IS_SENSITIVE` ست می‌شود تا
 *     پیش‌نمایش نوتیفیکیشن/کلیپ‌بورد سیستم متن را نشان ندهد.
 *
 * ⚠️ کلیپ‌بورد سیستم مشترک است؛ اگر اپ دیگری همان لحظه کپی کند، داده‌ی ما از
 * دست می‌رود — این طبیعی و مطلوب است، نه باگ.
 */
class ClipboardGuard(
    context: Context,
    private val scope: CoroutineScope,
    private val clearAfterMillis: Long = DEFAULT_CLEAR_AFTER_MS
) {

    private val clipboard: ClipboardManager? =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val monitor = Any()
    private var pendingClear: Job? = null
    private var lastCopied: String? = null

    /**
     * کپی می‌کند و زمان‌بندی پاک‌سازی را از نو می‌گذارد.
     * @return false اگر کلیپ‌بورد در دسترس نباشد (دستگاه/پروفایل محدود).
     */
    fun copySensitive(label: String, value: String): Boolean {
        val manager = clipboard ?: return false
        if (value.isEmpty()) return false

        val clip = ClipData.newPlainText(label, value).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
                description.extras = extras
            }
        }

        return runCatching {
            manager.setPrimaryClip(clip)
            synchronized(monitor) {
                lastCopied = value
                pendingClear?.cancel()
                pendingClear = scope.launch {
                    delay(clearAfterMillis)
                    clearIfOurs(manager)
                }
            }
            true
        }.getOrElse { error ->
            Logx.e("clipboard", error::class.simpleName ?: "unknown")
            false
        }
    }

    /** پاک‌سازی فوری (مثلاً هنگام قفل شدن گاوصندوق). */
    fun clearNow() {
        val manager = clipboard ?: return
        synchronized(monitor) {
            pendingClear?.cancel()
            pendingClear = null
        }
        clearIfOurs(manager)
    }

    private fun clearIfOurs(manager: ClipboardManager) {
        val copied = synchronized(monitor) {
            val value = lastCopied
            lastCopied = null
            pendingClear = null
            value
        } ?: return

        runCatching {
            val current = manager.primaryClip
            val currentText = if (current != null && current.itemCount > 0) {
                current.getItemAt(0).text?.toString()
            } else {
                null
            }
            // فقط اگر هنوز همان چیزی است که ما گذاشتیم
            if (currentText == copied) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    manager.clearPrimaryClip()
                } else {
                    manager.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }.onFailure { error ->
            Logx.e("clipboard_clear", error::class.simpleName ?: "unknown")
        }
    }

    companion object {
        const val DEFAULT_CLEAR_AFTER_MS = 30_000L
    }
}
