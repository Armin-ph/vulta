package com.vulta.app.core.crypto

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * بردارهای تست RFC 5869 برای HKDF-SHA256.
 *
 * این تنها جایی است که یک مقدار رمزنگاری «هاردکد» می‌شود، چون HKDF را
 * خودمان پیاده کرده‌ایم و باید ثابت شود درست است.
 */
class HkdfTest {

    /** RFC 5869 — Appendix A.1 (SHA-256, Test Case 1). */
    @Test
    fun `rfc 5869 test case 1`() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = byteArrayOf(
            0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07,
            0x08, 0x09, 0x0a, 0x0b, 0x0c
        )
        val info = byteArrayOf(
            0xf0.toByte(), 0xf1.toByte(), 0xf2.toByte(), 0xf3.toByte(),
            0xf4.toByte(), 0xf5.toByte(), 0xf6.toByte(), 0xf7.toByte(),
            0xf8.toByte(), 0xf9.toByte()
        )

        val okm = Hkdf.derive(salt = salt, ikm = ikm, info = info, length = 42)

        val expectedPrk = "077709362c2e32df0ddc3f0dc47bba63" +
            "90b6c73bb50f9c3122ec844ad7c2b3e5"
        val expectedOkm = "3cb25f25faacd57a90434f64d0362f2a" +
            "2d2d0a90cf1a5a4c5db02d56ecc4c5bf" +
            "34007208d5b887185865"

        assertThat(SecretBytes.toHex(Hkdf.extract(salt, ikm))).isEqualTo(expectedPrk)
        assertThat(SecretBytes.toHex(okm)).isEqualTo(expectedOkm)
    }

    @Test
    fun `different info produces different output`() {
        val ikm = ByteArray(16) { 1 }
        val salt = ByteArray(16) { 2 }

        val a = Hkdf.derive(salt, ikm, "info-a".toByteArray(), 32)
        val b = Hkdf.derive(salt, ikm, "info-b".toByteArray(), 32)

        assertThat(a).isNotEqualTo(b)
    }

    @Test
    fun `expand is deterministic and respects the requested length`() {
        val prk = Hkdf.extract(ByteArray(16), ByteArray(8))

        val short = Hkdf.expand(prk, ByteArray(0), 16)
        val long = Hkdf.expand(prk, ByteArray(0), 64)

        assertThat(short.size).isEqualTo(16)
        assertThat(long.size).isEqualTo(64)
        // خروجی کوتاه باید پیشوند خروجی بلند باشد (خاصیت HKDF).
        assertThat(long.copyOfRange(0, 16)).isEqualTo(short)
    }

    @Test
    fun `empty salt is allowed`() {
        val out = Hkdf.derive(ByteArray(0), ByteArray(8) { 3 }, ByteArray(0), 32)
        assertThat(out.size).isEqualTo(32)
    }

    @org.junit.Test(expected = IllegalArgumentException::class)
    fun `zero length is rejected`() {
        Hkdf.expand(ByteArray(32), ByteArray(0), 0)
    }
}
