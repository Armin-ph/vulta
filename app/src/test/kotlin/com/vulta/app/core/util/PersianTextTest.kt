package com.vulta.app.core.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * معیار پذیرش فاز ۵: «جستجوی فارسی با نیم‌فاصله و ی/ک عربی کار می‌کند».
 *
 * تست‌ها عمداً از جفت‌های واقعی استفاده می‌کنند تا رگرسیون در نرمال‌سازی سریع
 * دیده شود.
 */
class PersianTextTest {

    @Test
    fun arabicYehMatchesPersianYeh() {
        // «ميکاييل» با ي عربی باید «میکائیل» را پیدا کند
        assertThat(PersianText.contains("میکائیل", "ميکاييل")).isTrue()
    }

    @Test
    fun arabicKafMatchesPersianKaf() {
        assertThat(PersianText.contains("کتابخانه", "كتابخانه")).isTrue()
    }

    @Test
    fun zwnjIsIgnoredWhenSearching() {
        // «می‌خواهم» با نیم‌فاصله، جستجوی «میخواهم» را می‌پذیرد
        assertThat(PersianText.contains("می\u200Cخواهم", "میخواهم")).isTrue()
    }

    @Test
    fun persianAndArabicDigitsMatchAscii() {
        assertThat(PersianText.contains("رمز ۱۲۳۴", "1234")).isTrue()
        assertThat(PersianText.contains("رمز ١٢٣٤", "1234")).isTrue()
    }

    @Test
    fun diacriticsAndTatweelAreIgnored() {
        assertThat(PersianText.contains("كِتابـخانه", "کتابخانه")).isTrue()
    }

    @Test
    fun latinSearchIsCaseInsensitive() {
        assertThat(PersianText.contains("accounts.google.com", "GOOGLE")).isTrue()
    }

    @Test
    fun normalizeIsIdempotent() {
        val samples = listOf(
            "مي‌خواهم",
            "كتاب  خانه",
            "۱۲۳۴ abc",
            "كِتابـ"
        )
        samples.forEach { sample ->
            val once = PersianText.normalize(sample)
            assertThat(PersianText.normalize(once)).isEqualTo(once)
        }
    }

    @Test
    fun emptyNeedleMatchesEverything() {
        assertThat(PersianText.contains("anything", "")).isTrue()
    }

    @Test
    fun nullHaystackNeverMatches() {
        assertThat(PersianText.contains(null, "abc")).isFalse()
    }

    @Test
    fun sortKeyNormalizesLetters() {
        // دو نگارش یک عنوان باید یک کلید بدهند
        assertThat(PersianText.sortKey("كتاب")).isEqualTo(PersianText.sortKey("کتاب"))
    }
}
