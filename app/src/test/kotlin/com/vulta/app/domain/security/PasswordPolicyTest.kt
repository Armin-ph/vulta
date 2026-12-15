package com.vulta.app.domain.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PasswordPolicyTest {

    @Test
    fun `short passwords are rejected`() {
        assertThat(PasswordPolicy.validate("abc123".toCharArray()))
            .isEqualTo(PasswordPolicy.Issue.TOO_SHORT)
    }

    @Test
    fun `digits only is rejected`() {
        assertThat(PasswordPolicy.validate("1234567890".toCharArray()))
            .isEqualTo(PasswordPolicy.Issue.ALL_DIGITS)
    }

    @Test
    fun `a single repeated character is rejected`() {
        assertThat(PasswordPolicy.validate("aaaaaaaaaaaaaa".toCharArray()))
            .isEqualTo(PasswordPolicy.Issue.SINGLE_REPEATED_CHARACTER)
    }

    @Test
    fun `common passwords and their padded variants are rejected`() {
        assertThat(PasswordPolicy.validate("password123".toCharArray()))
            .isEqualTo(PasswordPolicy.Issue.TOO_COMMON)
        assertThat(PasswordPolicy.validate("qwerty12345".toCharArray()))
            .isEqualTo(PasswordPolicy.Issue.TOO_COMMON)
        assertThat(PasswordPolicy.validate("password123456".toCharArray()))
            .isEqualTo(PasswordPolicy.Issue.TOO_COMMON)
    }

    @Test
    fun `a reasonable passphrase is accepted`() {
        assertThat(PasswordPolicy.validate("kitab-e sabz 42".toCharArray())).isNull()
        assertThat(PasswordPolicy.validate("یک رمز فارسی طولانی".toCharArray())).isNull()
    }

    @Test
    fun `entropy grows with length and character variety`() {
        val short = PasswordPolicy.estimateEntropyBits("abcdefghij".toCharArray())
        val long = PasswordPolicy.estimateEntropyBits("abcdefghijklmnopqrst".toCharArray())
        val mixed = PasswordPolicy.estimateEntropyBits("aB3!aB3!aB3!".toCharArray())

        assertThat(long).isGreaterThan(short)
        assertThat(mixed).isGreaterThan(short)
        assertThat(PasswordPolicy.estimateEntropyBits(CharArray(0))).isEqualTo(0)
    }

    @Test
    fun `too long input is rejected`() {
        val tooLong = CharArray(PasswordPolicy.MAX_LENGTH + 1) { 'a' }
        assertThat(PasswordPolicy.validate(tooLong)).isEqualTo(PasswordPolicy.Issue.TOO_LONG)
    }
}
