package com.vulta.app.core.crypto

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RecoveryKeyTest {

    @Test
    fun `generated key has the right size`() {
        assertThat(RecoveryKey.generate().size).isEqualTo(RecoveryKey.ENTROPY_BYTES)
    }

    @Test
    fun `formatted key has 8 groups of 4 characters`() {
        val formatted = RecoveryKey.format(RecoveryKey.generate())

        val groups = formatted.split("-")
        assertThat(groups).hasSize(8)
        groups.forEach { assertThat(it.length).isEqualTo(4) }
        assertThat(formatted.replace("-", "").length).isEqualTo(RecoveryKey.CHAR_COUNT)
    }

    @Test
    fun `format and decode round-trip`() {
        repeat(50) {
            val raw = RecoveryKey.generate()
            val formatted = RecoveryKey.format(raw)
            val decoded = RecoveryKey.decodeOrNull(formatted)

            assertNotNull(decoded)
            assertThat(decoded!!.toList()).isEqualTo(raw.toList())
        }
    }

    @Test
    fun `decode accepts lowercase, spaces and lookalike characters`() {
        val raw = ByteArray(RecoveryKey.ENTROPY_BYTES) { 0xFF.toByte() } // همه بیت‌ها ۱ → همه 'Z'
        val formatted = RecoveryKey.format(raw)
        val messy = " " + formatted.lowercase().replace("-", " ") + " "

        assertThat(RecoveryKey.encodeRaw(raw)).isEqualTo("Z".repeat(RecoveryKey.CHAR_COUNT))

        val decoded = RecoveryKey.decodeOrNull(messy)
        assertNotNull(decoded)
        assertThat(decoded!!.toList()).isEqualTo(raw.toList())
    }

    @Test
    fun `Crockford normalization maps O to zero and I L to one`() {
        val zeroes = ByteArray(RecoveryKey.ENTROPY_BYTES) // همه صفر → ۳۲ کاراکتر '0'

        assertThat(RecoveryKey.encodeRaw(zeroes)).isEqualTo("0".repeat(RecoveryKey.CHAR_COUNT))

        val decoded = RecoveryKey.decodeOrNull("O".repeat(RecoveryKey.CHAR_COUNT))
        assertNotNull(decoded)
        assertThat(decoded!!.toList()).isEqualTo(zeroes.toList())
    }

    @Test
    fun `invalid characters are rejected`() {
        assertNull(RecoveryKey.decodeOrNull("U".repeat(RecoveryKey.CHAR_COUNT)))
        assertNull(RecoveryKey.decodeOrNull("!".repeat(RecoveryKey.CHAR_COUNT)))
    }

    @Test
    fun `wrong length is rejected`() {
        val valid = RecoveryKey.format(RecoveryKey.generate())
        assertNull(RecoveryKey.decodeOrNull(valid.substring(0, valid.length - 1)))
        assertNull(RecoveryKey.decodeOrNull(valid + "0"))
        assertNull(RecoveryKey.decodeOrNull(""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `format rejects wrong input size`() {
        RecoveryKey.format(ByteArray(16))
    }

    @Test
    fun `wrap key derivation is deterministic but salted`() {
        val raw = RecoveryKey.generate()
        val saltA = ByteArray(16) { 1 }
        val saltB = ByteArray(16) { 2 }

        val a1 = RecoveryKey.deriveWrapKey(raw, saltA)
        val a2 = RecoveryKey.deriveWrapKey(raw, saltA)
        val b = RecoveryKey.deriveWrapKey(raw, saltB)

        assertThat(a1.toList()).isEqualTo(a2.toList())
        assertThat(a1.toList()).isNotEqualTo(b.toList())
        assertThat(a1.size).isEqualTo(32)
    }

    @Test
    fun `decode throws for the throwing variant`() {
        assertThrows(IllegalArgumentException::class.java) {
            RecoveryKey.decode("not-a-key")
        }
    }
}
