package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * لیست رمزهای رایج — سه لایهٔ تطبیق و پرهیز از مثبت کاذب.
 *
 * داده از asset می‌آید، ولی اینجا با فهرست کوچک ساختگی تست می‌شود تا تست به
 * Context نیاز نداشته باشد. هر انتظار این فایل با اجرای ذهنی الگوریتم نوشته شده
 * (نه حدس)؛ اگر کسی الگوریتم را عوض کند، یکی از این‌ها می‌شکند.
 */
class WeakPasswordListTest {

    private val list = WeakPasswordList.parse(
        sequenceOf(
            "password",
            "123456",
            "qwerty",
            "iloveyou",
            "",
            "  ",
            "PASSWORD"
        )
    )

    @Test
    fun parsesAndDeduplicates() {
        // PASSWORD و password یکی هستند (بی‌توجه به حرف بزرگ)
        assertThat(list.size).isEqualTo(4)
        assertThat(list.isEmpty).isFalse()
    }

    @Test
    fun exactMatchIsCaseInsensitive() {
        assertThat(list.contains("password")).isTrue()
        assertThat(list.contains("PASSWORD")).isTrue()
        assertThat(list.contains("PaSsWoRd")).isTrue()
    }

    @Test
    fun decoratedSuffixStillMatches() {
        assertThat(list.contains("password123")).isTrue()
        assertThat(list.contains("password!")).isTrue()
        assertThat(list.contains("qwerty2024")).isTrue()
    }

    @Test
    fun leetVariantsMatch() {
        assertThat(list.contains("p@ssw0rd")).isTrue()
        assertThat(list.contains("1l0v3y0u")).isTrue()
        assertThat(list.contains("il0vey0u")).isTrue()
    }

    @Test
    fun ordinaryPasswordsAreNotFlagged() {
        assertThat(list.contains("kR7#mQ2xL9\$vN4pW")).isFalse()
        assertThat(list.contains("acorn-blade-cider-eagle")).isFalse()
        assertThat(list.contains("correct horse battery")).isFalse()
    }

    @Test
    fun blankAndEmptyAreSafe() {
        assertThat(list.contains(null)).isFalse()
        assertThat(list.contains("")).isFalse()
        assertThat(list.contains("   ")).isFalse()
    }

    @Test
    fun emptyListNeverMatches() {
        val empty = WeakPasswordList.empty()
        assertThat(empty.size).isEqualTo(0)
        assertThat(empty.isEmpty).isTrue()
        assertThat(empty.contains("password")).isFalse()
    }

    @Test
    fun shortCoreIsNotMatched() {
        // «ab» فقط دو نویسه است؛ تطبیق «هسته» باید رد شود
        assertThat(list.contains("ab")).isFalse()
        assertThat(list.contains("xyz")).isFalse()
    }

    @Test
    fun trailingSpaceIsStrippedBeforeCoreMatch() {
        // عمدی: «password » عملاً همان رمز رایج است و باید گرفته شود
        assertThat(list.contains("password ")).isTrue()
        assertThat(list.contains(" qwerty")).isTrue()
    }

    @Test
    fun leadingNoiseIsKeptSoLongPasswordIsNotFalselyCommon() {
        // «123456abc» هسته‌اش «123456abc» است، نه «123456» → نباید گرفته شود
        assertThat(list.contains("123456abc")).isFalse()
    }
}
