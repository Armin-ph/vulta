package com.vulta.app.core.security

import android.content.Context
import java.util.Locale

/**
 * لیست رمزهای رایج (۱۰۰۰ مورد، asset ~۸KB).
 *
 * چرا لازم است؟ [PasswordStrength] فقط آنتروپی را می‌بیند و «P@ssw0rd1» را
 * «متوسط» می‌بیند، ولی این رمز در هر لیست نشت دیده می‌شود. این کلاس آن شکاف را
 * می‌بندد: وجود در لیست == ضعیف، مستقل از آنتروپی.
 *
 * تطبیق سه‌لایه است تا فقط تطبیق دقیق نباشد و کاربر را گمراه نکند:
 *  ۱. **دقیق، بی‌توجه به大小:** `PASSWORD` == `password`
 *  ۲. **بدون پسوند رقم/نماد:** `password123!` → `password`
 *  ۳. **بدون LEET:** `p@ssw0rd` → `password` (0→o، 1→i، 3→e، 4→a، 5→s، 7→t، @→a، $→s)
 *
 * همه‌چیز در حافظه است؛ هیچ رمزی نوشته یا لاگ نمی‌شود. لیست خودش دادهٔ عمومی است،
 * پس رمز کردنش معنا ندارد.
 */
class WeakPasswordList private constructor(private val entries: Set<String>) {

    val size: Int get() = entries.size

    val isEmpty: Boolean get() = entries.isEmpty()

    /** @return true اگر رمز در لیست رایج باشد (با هر سه لایهٔ تطبیق). */
    fun contains(password: String?): Boolean {
        if (password.isNullOrBlank() || entries.isEmpty()) return false

        // فاصلهٔ اضافی تایپی است، نه رمز دیگر: قبل از هر مقایسه حذف می‌شود
        val lower = password.trim().lowercase(Locale.ROOT)
        if (lower in entries) return true

        // لایهٔ ۲: پسوندهای تزئینی را بردار (password123!, P@ssw0rd2024)
        val stripped = lower.trimEnd { !it.isLetter() }
        if (stripped.length >= MIN_CORE_LENGTH && stripped in entries) return true

        // لایهٔ ۳: leet را برگردان
        val unleet = deLeet(lower).trimEnd { !it.isLetter() }
        if (unleet.length >= MIN_CORE_LENGTH && unleet in entries) return true

        return false
    }

    companion object {
        const val ASSET_NAME = "common_passwords_1000.txt"

        /** اندازهٔ فایل مرجع — مبنای هشدار «لیست کامل بارگذاری نشد». */
        const val EXPECTED_SIZE = 1000

        /** کوتاه‌تر از این، تطبیق «هسته» بی‌معنا و پرخطاست (مثلاً «a»). */
        private const val MIN_CORE_LENGTH = 4

        @Volatile
        private var cached: WeakPasswordList? = null

        fun empty(): WeakPasswordList = WeakPasswordList(emptySet())

        fun load(context: Context): WeakPasswordList {
            cached?.let { return it }
            synchronized(this) {
                cached?.let { return it }
                val list = runCatching {
                    context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8)
                        .useLines { lines -> parse(lines) }
                }.getOrElse { empty() }
                cached = list
                return list
            }
        }

        /** قابل تست بدون Context. */
        fun parse(lines: Sequence<String>): WeakPasswordList {
            val set = LinkedHashSet<String>(EXPECTED_SIZE)
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                // لیست مرجع یک ورودی مثل «<password>» هم دارد؛ همان‌طور ذخیره می‌شود
                set += trimmed.lowercase(Locale.ROOT)
            }
            return WeakPasswordList(set)
        }

        private fun deLeet(value: String): String {
            val sb = StringBuilder(value.length)
            for (ch in value) {
                sb.append(
                    when (ch) {
                        '0' -> 'o'
                        '1', '!' -> 'i'
                        '3' -> 'e'
                        '4', '@' -> 'a'
                        '5', '$' -> 's'
                        '7' -> 't'
                        '8' -> 'b'
                        else -> ch
                    }
                )
            }
            return sb.toString()
        }
    }
}
