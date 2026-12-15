package com.vulta.app.core.util

/**
 * نرمال‌سازی متن فارسی برای جستجو و مرتب‌سازی.
 *
 * چرا لازم است: کاربران فارسی به‌طور طبیعی «ي» و «ك» عربی تایپ می‌کنند، نیم‌فاصله
 * می‌گذارند، یا اعداد را فارسی/عربی وارد می‌کنند. بدون نرمال‌سازی، جستجوی
 * «ميکاييل» هیچ‌وقت «میکائیل» را پیدا نمی‌کند — و این یکی از معیارهای پذیرش
 * فاز ۵ است (`docs/09`).
 *
 * قواعد (فقط برای **مقایسه**؛ متن ذخیره‌شده هرگز تغییر نمی‌کند):
 *  • ي/ى/ئ → ی ، ك → ک ، ة → ه ، أ/إ/آ/ٱ → ا ، ؤ → و
 *  • حذف نیم‌فاصله (U+200C) و فاصله‌های مجازی U+200B/U+200E/U+200F/U+FEFF
 *  • حذف اعراب (U+064B..U+0652, U+0670) و کشیده (U+0640)
 *  • ارقام فارسی (۰-۹) و عربی (٠-٩) → ASCII (0-9)
 *  • فشرده‌کردن فاصله‌های تکراری و trim
 *  • case-folding برای لاتین (lowercase با Locale.ROOT)
 *
 * ⚠️ این تابع idempotent است: `normalize(normalize(x)) == normalize(x)`.
 */
object PersianText {

    private const val ZWNJ = '\u200C'
    private const val ZWJ = '\u200D'
    private const val ZWSP = '\u200B'
    private const val LRM = '\u200E'
    private const val RLM = '\u200F'
    private const val BOM = '\uFEFF'
    private const val TATWEEL = '\u0640'
    private const val ARABIC_ALEF_WASLA = '\u0671'

    private const val FA_ZERO = '\u06F0'
    private const val FA_NINE = '\u06F9'
    private const val AR_ZERO = '\u0660'
    private const val AR_NINE = '\u0669'

    /** نرمال‌سازی حروف (بدون دست‌زدن به فاصله‌ها). */
    fun normalizeLetters(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'ي', 'ى', 'ئ', '\u064A' -> sb.append('ی')
                'ك', '\u06AA' -> sb.append('ک')
                'ة' -> sb.append('ه')
                'أ', 'إ', 'آ', 'ٱ', ARABIC_ALEF_WASLA -> sb.append('ا')
                'ؤ' -> sb.append('و')
                in FA_ZERO..FA_NINE -> sb.append(('0' + (ch - FA_ZERO)))
                in AR_ZERO..AR_NINE -> sb.append(('0' + (ch - AR_ZERO)))
                ZWNJ, ZWJ, ZWSP, LRM, RLM, BOM -> Unit
                TATWEEL -> Unit
                '\u064B', '\u064C', '\u064D', '\u064E', '\u064F',
                '\u0650', '\u0651', '\u0652', '\u0670' -> Unit

                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** نرمال‌سازی کامل برای مقایسه (حروف + فاصله + حروف کوچک). */
    fun normalize(input: String): String {
        val letters = normalizeLetters(input)
        val collapsed = StringBuilder(letters.length)
        var lastWasSpace = true
        for (ch in letters) {
            if (ch.isWhitespace()) {
                if (!lastWasSpace) {
                    collapsed.append(' ')
                    lastWasSpace = true
                }
            } else {
                collapsed.append(ch.lowercaseChar())
                lastWasSpace = false
            }
        }
        return collapsed.toString().trim()
    }

    /** آیا `haystack` شامل `needle` است، با نرمال‌سازی هر دو طرف؟ */
    fun contains(haystack: String?, needle: String): Boolean {
        if (haystack.isNullOrEmpty()) return false
        val n = normalize(needle)
        if (n.isEmpty()) return true
        return normalize(haystack).contains(n)
    }

    /** کلید مرتب‌سازی: نرمال‌شده، با حذف «ال» ابتدایی برای ترتیب طبیعی‌تر. */
    fun sortKey(input: String): String {
        val n = normalize(input)
        return if (n.length > 3 && n.startsWith("ال ")) n.removePrefix("ال ") else n
    }
}
