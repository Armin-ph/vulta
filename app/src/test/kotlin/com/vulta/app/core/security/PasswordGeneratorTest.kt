package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * سازندهٔ رمز — خواصی که نباید بشکنند.
 *
 * این تست‌ها «تصادفی» نیستند: هرکدام یک قاعده‌ی مشخص را می‌سنجند (طول دقیق،
 * حداقل یک نویسه از هر مجموعه، پرهیز از نویسه‌های هم‌شکل، تعداد کلمه).
 */
class PasswordGeneratorTest {

    @Test
    fun lengthIsAlwaysExact() {
        listOf(8, 12, 20, 64, 128).forEach { length ->
            val password = PasswordGenerator.generate(length = length)
            assertThat(password.length).isEqualTo(length)
        }
    }

    @Test
    fun lengthIsClampedToSafeRange() {
        assertThat(PasswordGenerator.generate(length = 1).length)
            .isEqualTo(PasswordGenerator.MIN_LENGTH)
        assertThat(PasswordGenerator.generate(length = 500).length)
            .isEqualTo(PasswordGenerator.MAX_LENGTH)
    }

    @Test
    fun everyEnabledSetIsRepresented() {
        repeat(30) {
            val password = PasswordGenerator.generate(length = 16)
            assertThat(password.any { it in 'a'..'z' }).isTrue()
            assertThat(password.any { it in 'A'..'Z' }).isTrue()
            assertThat(password.any { it in '0'..'9' }).isTrue()
            assertThat(password.any { !it.isLetterOrDigit() }).isTrue()
        }
    }

    @Test
    fun disabledSetNeverAppears() {
        repeat(20) {
            val digitsOnly = PasswordGenerator.generate(
                options = PasswordGenerator.Options(
                    length = 24,
                    uppercase = false,
                    lowercase = false,
                    digits = true,
                    symbols = false
                )
            )
            assertThat(digitsOnly.all { it in '0'..'9' }).isTrue()
        }
    }

    @Test
    fun avoidAmbiguousRemovesLookAlikes() {
        repeat(20) {
            val password = PasswordGenerator.generate(
                options = PasswordGenerator.Options(length = 40, avoidAmbiguous = true)
            )
            "0Oo1lI5SsZ2B8".forEach { bad ->
                assertThat(password).doesNotContain(bad.toString())
            }
        }
    }

    @Test
    fun allSetsDisabledStillProducesSomething() {
        val password = PasswordGenerator.generate(
            options = PasswordGenerator.Options(
                length = 10,
                uppercase = false,
                lowercase = false,
                digits = false,
                symbols = false
            )
        )
        assertThat(password.length).isEqualTo(10)
        assertThat(password.all { it in 'a'..'z' }).isTrue()
    }

    @Test
    fun twoCallsDiffer() {
        val first = PasswordGenerator.generate(length = 32)
        val second = PasswordGenerator.generate(length = 32)
        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun passphraseHasRequestedWordCount() {
        val words = WordlistFixture.words
        val phrase = PasswordGenerator.passphrase(
            words,
            PasswordGenerator.PassphraseOptions(words = 6, separator = "-")
        )
        assertThat(phrase.split("-")).hasSize(6)
        assertThat(phrase.split("-").all { it in words }).isTrue()
    }

    @Test
    fun passphraseOptionsApply() {
        val words = WordlistFixture.words
        val phrase = PasswordGenerator.passphrase(
            words,
            PasswordGenerator.PassphraseOptions(
                words = 5,
                separator = ".",
                capitalize = true,
                appendDigits = true
            )
        )
        val parts = phrase.split(".")
        assertThat(parts).hasSize(5)
        // هر کلمه با حرف بزرگ شروع می‌شود (به‌جز پسوند عددی که به کلمه‌ی آخر می‌چسبد)
        parts.take(4).forEach { part ->
            assertThat(part.first().isUpperCase()).isTrue()
        }
        // پسوند دورقمی به آخرین بخش چسبیده
        assertThat(parts.last().any { it in '0'..'9' }).isTrue()
    }

    @Test
    fun passphraseWordCountIsClamped() {
        val words = WordlistFixture.words
        val tooFew = PasswordGenerator.passphrase(
            words,
            PasswordGenerator.PassphraseOptions(words = 1)
        )
        assertThat(tooFew.split("-")).hasSize(PasswordGenerator.MIN_WORDS)

        val tooMany = PasswordGenerator.passphrase(
            words,
            PasswordGenerator.PassphraseOptions(words = 99)
        )
        assertThat(tooMany.split("-")).hasSize(PasswordGenerator.MAX_WORDS)
    }

    @Test
    fun entropyEstimateMatchesAlphabet() {
        // ۲۰ نویسه با الفبای کامل ≈ ۲۰ × log2(26+26+10+33) ≈ ۱۲۹ بیت
        val bits = PasswordGenerator.randomEntropyBits(
            PasswordGenerator.Options(length = 20)
        )
        assertThat(bits).isGreaterThan(120.0)
        assertThat(bits).isLessThan(140.0)
    }

    @Test
    fun passphraseEntropyUsesRealWordlistSize() {
        val six = PasswordGenerator.passphraseEntropyBits(
            wordlistSize = 1296,
            options = PasswordGenerator.PassphraseOptions(words = 6)
        )
        // ۶ × log2(1296) ≈ ۶۲ بیت
        assertThat(six).isGreaterThan(60.0)
        assertThat(six).isLessThan(64.0)
    }

    @Test
    fun tinyWordlistIsRejected() {
        val error = runCatching {
            PasswordGenerator.passphrase(listOf("a", "b", "c"))
        }.exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
    }
}

/** واژه‌نامهٔ ساختگی برای تست — لازم نیست فایل asset را بخوانیم. */
private object WordlistFixture {
    val words: List<String> = (1..300).map { "word$it" }
}
