package com.vulta.app.core.crypto

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SecretBytesTest {

    @Test
    fun `random produces the requested length and varies`() {
        val a = SecretBytes.random(32)
        val b = SecretBytes.random(32)

        assertThat(a.size).isEqualTo(32)
        assertThat(a.asList()).isNotEqualTo(b.asList())
    }

    @Test
    fun `keys nonces and salts have the documented sizes`() {
        assertThat(SecretBytes.randomKey().size).isEqualTo(32)
        assertThat(SecretBytes.randomNonce().size).isEqualTo(12)
        assertThat(SecretBytes.randomSalt().size).isEqualTo(16)
    }

    @Test
    fun `wipe zeroes every buffer it receives`() {
        val first = ByteArray(8) { 5 }
        val second = ByteArray(4) { 9 }

        SecretBytes.wipe(first, second, null)

        assertThat(first.all { it == 0.toByte() }).isTrue()
        assertThat(second.all { it == 0.toByte() }).isTrue()
    }

    @Test
    fun `protect wipes the buffer after a successful block`() {
        val secret = ByteArray(16) { 3 }

        // `protect` اکستنشنِ عضوِ `SecretBytes` است؛ بدون dispatch receiver
        // (with) در اسکوپ نیست.
        val result = with(SecretBytes) { secret.protect { it.size } }

        assertThat(result).isEqualTo(16)
        assertThat(secret.all { it == 0.toByte() }).isTrue()
    }

    @Test
    fun `protect wipes the buffer even when the block throws`() {
        val secret = ByteArray(16) { 3 }

        runCatching {
            with(SecretBytes) { secret.protect { throw IllegalStateException("boom") } }
        }

        assertThat(secret.all { it == 0.toByte() }).isTrue()
    }

    @Test
    fun `constant time equality accepts equal and rejects different buffers`() {
        val a = byteArrayOf(1, 2, 3)
        val b = byteArrayOf(1, 2, 3)
        val c = byteArrayOf(1, 2, 4)

        assertThat(SecretBytes.constantTimeEquals(a, b)).isTrue()
        assertThat(SecretBytes.constantTimeEquals(a, c)).isFalse()
        assertThat(SecretBytes.constantTimeEquals(a, null)).isFalse()
        assertThat(SecretBytes.constantTimeEquals(null, null)).isTrue()
    }

    @Test
    fun `hex helper is lowercase and zero padded`() {
        assertThat(SecretBytes.toHex(byteArrayOf(0x00, 0x0F, 0xA1.toByte())))
            .isEqualTo("000fa1")
    }
}
