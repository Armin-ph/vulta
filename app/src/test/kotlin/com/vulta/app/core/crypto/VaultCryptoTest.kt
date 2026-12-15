package com.vulta.app.core.crypto

import com.google.common.truth.Truth.assertThat
import com.vulta.app.core.VaultError
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * تست‌های لایه‌ی AEAD.
 *
 * نکته: عملاً AES-GCM را پلتفرم (Conscrypt/JCE) اجرا می‌کند؛ بنابراین اینجا
 * بردار رمزنگاری هاردکد نمی‌کنیم، بلکه «سیم‌کشی» خودمان را می‌سنجیم:
 * طول تگ، رفتار AAD، شناسایی دستکاری و پیچیدن کلید.
 */
class VaultCryptoTest {

    private val key = ByteArray(32) { it.toByte() }
    private val otherKey = ByteArray(32) { (it + 1).toByte() }
    private val aad = "vulta:test".toByteArray()

    @Test
    fun `seal then open returns the original plaintext`() {
        val plaintext = "رمز عبور نمونه ۱۲۳".toByteArray(Charsets.UTF_8)

        val box = VaultCrypto.seal(key, plaintext, aad)
        val opened = VaultCrypto.open(key, box, aad)

        assertThat(opened.asList()).isEqualTo(plaintext.asList())
    }

    @Test
    fun `ciphertext carries a 16 byte tag and a 12 byte nonce`() {
        val plaintext = ByteArray(40) { 7 }

        val box = VaultCrypto.seal(key, plaintext, aad)

        assertThat(box.nonce.size).isEqualTo(12)
        assertThat(box.ciphertext.size).isEqualTo(plaintext.size + 16)
    }

    @Test
    fun `two seals of the same data use different nonces`() {
        val plaintext = "same".toByteArray()

        val first = VaultCrypto.seal(key, plaintext, aad)
        val second = VaultCrypto.seal(key, plaintext, aad)

        assertThat(first.nonce.asList()).isNotEqualTo(second.nonce.asList())
        assertThat(first.ciphertext.asList()).isNotEqualTo(second.ciphertext.asList())
    }

    @Test
    fun `a flipped ciphertext bit is rejected`() {
        val box = VaultCrypto.seal(key, "payload".toByteArray(), aad)
        val tampered = box.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }

        val bad = VaultCrypto.SealedBox(box.nonce, tampered)

        assertThrows(VaultError.Crypto::class.java) {
            VaultCrypto.open(key, bad, aad)
        }
    }

    @Test
    fun `a different aad is rejected`() {
        val box = VaultCrypto.seal(key, "payload".toByteArray(), aad)

        assertThrows(VaultError.Crypto::class.java) {
            VaultCrypto.open(key, box, "vulta:other".toByteArray())
        }
    }

    @Test
    fun `a wrong key is rejected`() {
        val box = VaultCrypto.seal(key, "payload".toByteArray(), aad)

        assertThrows(VaultError.Crypto::class.java) {
            VaultCrypto.open(otherKey, box, aad)
        }
    }

    @Test
    fun `item aad binds the ciphertext to its identifier`() {
        val box = VaultCrypto.seal(
            key,
            "secret".toByteArray(),
            Aad.item(itemId = "item-1", typeCode = "WEBSITE", payloadSchema = 1)
        )

        // همان بایت‌ها، اما با شناسه‌ی دیگر → رمزگشایی نمی‌شود.
        assertThrows(VaultError.Crypto::class.java) {
            VaultCrypto.open(
                key,
                box,
                Aad.item(itemId = "item-2", typeCode = "WEBSITE", payloadSchema = 1)
            )
        }
    }

    @Test
    fun `wrapping a key round-trips`() {
        val dek = SecretBytes.randomKey()

        val wrapped = VaultCrypto.wrapKey(key, dek, Aad.MASTER_PASSWORD)
        val unwrapped = VaultCrypto.unwrapKey(key, wrapped, Aad.MASTER_PASSWORD)

        assertThat(unwrapped.asList()).isEqualTo(dek.asList())
    }

    @Test
    fun `wrapped key cannot be opened under another purpose aad`() {
        val dek = SecretBytes.randomKey()
        val wrapped = VaultCrypto.wrapKey(key, dek, Aad.MASTER_PASSWORD)

        assertThrows(VaultError.Crypto::class.java) {
            VaultCrypto.unwrapKey(key, wrapped, Aad.RECOVERY)
        }
    }

    @Test
    fun `verifier is stable for the same kek and vault id`() {
        val first = VaultCrypto.kekVerifier(key, "vault-a")
        val second = VaultCrypto.kekVerifier(key, "vault-a")
        val otherVault = VaultCrypto.kekVerifier(key, "vault-b")

        assertThat(first.asList()).isEqualTo(second.asList())
        assertThat(first.asList()).isNotEqualTo(otherVault.asList())
        assertThat(first.size).isEqualTo(32)
    }

    @Test
    fun `a rejected key length fails loudly`() {
        assertThrows(IllegalArgumentException::class.java) {
            VaultCrypto.seal(ByteArray(16), "x".toByteArray(), aad)
        }
    }
}
