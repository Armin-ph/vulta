package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * تخمین قدرت رمز — انتظارات پایه.
 *
 * نکته: هدف این تست «درست بودن عدد دقیق» نیست (تخمین است)؛ هدف این است که
 * ترتیب و مرزها منطقی بمانند و هیچ‌وقت رمز بد «قوی» برچسب نگیرد.
 */
class PasswordStrengthTest {

    @Test
    fun emptyIsWeakest() {
        val result = PasswordStrength.estimate("")
        assertThat(result.level).isEqualTo(0)
        assertThat(result.label).isEqualTo(PasswordStrength.Label.VERY_WEAK)
        assertThat(result.bits).isEqualTo(0.0)
    }

    @Test
    fun shortSimplePasswordIsVeryWeak() {
        val result = PasswordStrength.estimate("abc123")
        assertThat(result.level).isAtMost(2)
        assertThat(result.isAcceptable).isFalse()
    }

    @Test
    fun repeatedCharactersArePenalized() {
        val repeated = PasswordStrength.estimate("aaaaaaaaaaaaaaaa")
        val varied = PasswordStrength.estimate("kR7#mQ2xL9\$vN4pW")
        assertThat(repeated.bits).isLessThan(varied.bits)
        assertThat(repeated.level).isLessThan(varied.level)
    }

    @Test
    fun sequencesArePenalized() {
        val sequential = PasswordStrength.estimate("abcdefghij")
        val randomish = PasswordStrength.estimate("kRpZmQxLvN")
        assertThat(sequential.bits).isLessThan(randomish.bits)
    }

    @Test
    fun yearsArePenalized() {
        val withYear = PasswordStrength.estimate("Password2024!")
        val withoutYear = PasswordStrength.estimate("Password#xmlq!")
        assertThat(withYear.bits).isLessThan(withoutYear.bits)
    }

    @Test
    fun longRandomPasswordIsStrong() {
        val result = PasswordStrength.estimate("kR7#mQ2xL9\$vN4pW")
        assertThat(result.level).isEqualTo(4)
        assertThat(result.isAcceptable).isTrue()
        assertThat(result.bits).isGreaterThan(60.0)
    }

    @Test
    fun passphraseFromSixWordsIsAcceptable() {
        // ۶ کلمهٔ EFF ≈ ۶۲ بیت — باید «قابل قبول» باشد
        val result = PasswordStrength.estimate("acorn-blade-cider-eagle-flint-grove")
        assertThat(result.isAcceptable).isTrue()
    }

    @Test
    fun crackTimeBucketsAreOrdered() {
        assertThat(PasswordStrength.crackTimeBucket(5.0))
            .isEqualTo(PasswordStrength.Bucket.SECONDS)
        assertThat(PasswordStrength.crackTimeBucket(120.0))
            .isEqualTo(PasswordStrength.Bucket.MINUTES)
        assertThat(PasswordStrength.crackTimeBucket(7_200.0))
            .isEqualTo(PasswordStrength.Bucket.HOURS)
        assertThat(PasswordStrength.crackTimeBucket(172_800.0))
            .isEqualTo(PasswordStrength.Bucket.DAYS)
        assertThat(PasswordStrength.crackTimeBucket(5_184_000.0))
            .isEqualTo(PasswordStrength.Bucket.MONTHS)
        assertThat(PasswordStrength.crackTimeBucket(63_072_000.0))
            .isEqualTo(PasswordStrength.Bucket.YEARS)
        assertThat(PasswordStrength.crackTimeBucket(6.3072e9))
            .isEqualTo(PasswordStrength.Bucket.CENTURIES)
        assertThat(PasswordStrength.crackTimeBucket(1.0e18))
            .isEqualTo(PasswordStrength.Bucket.UNREACHABLE)
    }

    @Test
    fun bucketValueConvertsConsistently() {
        val oneYear = 31_536_000.0
        assertThat(PasswordStrength.bucketValue(oneYear, PasswordStrength.Bucket.YEARS))
            .isWithin(0.001).of(1.0)
        assertThat(PasswordStrength.bucketValue(3_600.0, PasswordStrength.Bucket.HOURS))
            .isWithin(0.001).of(1.0)
    }

    @Test
    fun generatorOutputIsAlwaysAtLeastFair() {
        // خروجی سازندهٔ رمز پیش‌فرض باید همیشه قوی باشد، نه فقط گاهی
        repeat(20) {
            val password = PasswordGenerator.generate(length = 20)
            val result = PasswordStrength.estimate(password)
            assertThat(result.level).isAtLeast(3)
        }
    }
}
