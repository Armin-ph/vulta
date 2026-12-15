package com.vulta.app.core.crypto

import com.vulta.app.core.VaultError
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * تنها نقطه‌ی رمزنگاری داده در پروژه.
 *
 * همه‌چیز AES-256-GCM است:
 *  • محتوای آیتم‌ها        → [seal] / [open]
 *  • پیچیدن کلیدها (wrap)   → [wrapKey] / [unwrapKey] (همان AES-GCM با AAD متفاوت)
 *  • بازبینی رمز اصلی       → [kekVerifier]
 *
 * قواعد سخت (نقض = باگ امنیتی):
 *  ۱. هیچ‌گاه دو بار با یک (کلید، nonce) رمز نکن؛ nonce هر بار تصادفی ۱۲ بایتی است.
 *  ۲. AAD هر دامنه جداست تا یک رمزش را نتوان در جای دیگری باز کرد.
 *  ۳. هر تگ نامعتبر یکسان گزارش می‌شود ([VaultError.Crypto]) تا oracle ساخته نشود.
 */
object VaultCrypto {

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_ALGORITHM = "AES"
    private const val TAG_BITS = 128

    /** نتیجه‌ی رمزگذاری: ciphertext (شامل تگ) + nonce لازم برای باز کردن. */
    class SealedBox(
        val nonce: ByteArray,
        val ciphertext: ByteArray
    )

    /** کلید تصادفی ۳۲ بایتی (DEK). */
    fun newKey(): ByteArray = SecretBytes.randomKey()

    /**
     * رمزگذاری.
     *
     * @param nonce برای تست‌های برداری قابل تزریق است؛ در تولید هرگز پاس داده نشود.
     */
    fun seal(
        key: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray,
        nonce: ByteArray = SecretBytes.randomNonce()
    ): SealedBox {
        requireKey(key)
        require(nonce.size == SecretBytes.NONCE_SIZE) { "nonce must be ${SecretBytes.NONCE_SIZE} bytes" }

        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, KEY_ALGORITHM),
                GCMParameterSpec(TAG_BITS, nonce)
            )
            if (aad.isNotEmpty()) cipher.updateAAD(aad)
            SealedBox(nonce = nonce.copyOf(), ciphertext = cipher.doFinal(plaintext))
        } catch (t: Throwable) {
            throw VaultError.Crypto(t)
        }
    }

    /**
     * رمزگشایی. تگ نامعتبر (کلید/AAD/nonce اشتباه یا داده دستکاری‌شده)
     * به [VaultError.Crypto] تبدیل می‌شود — بدون تفکیک دلیل.
     */
    fun open(key: ByteArray, box: SealedBox, aad: ByteArray): ByteArray {
        requireKey(key)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, KEY_ALGORITHM),
                GCMParameterSpec(TAG_BITS, box.nonce)
            )
            if (aad.isNotEmpty()) cipher.updateAAD(aad)
            cipher.doFinal(box.ciphertext)
        } catch (e: AEADBadTagException) {
            throw VaultError.Crypto(e)
        } catch (t: Throwable) {
            throw VaultError.Crypto(t)
        }
    }

    // ---------------------------------------------------------------------
    // پیچیدن کلید (key wrapping)
    // ---------------------------------------------------------------------

    fun wrapKey(kek: ByteArray, dek: ByteArray, aad: ByteArray): SealedBox {
        require(dek.size == SecretBytes.KEY_SIZE) { "DEK must be ${SecretBytes.KEY_SIZE} bytes" }
        return seal(kek, dek, aad)
    }

    fun unwrapKey(kek: ByteArray, box: SealedBox, aad: ByteArray): ByteArray {
        val dek = open(kek, box, aad)
        if (dek.size != SecretBytes.KEY_SIZE) {
            SecretBytes.wipe(dek)
            throw VaultError.Crypto()
        }
        return dek
    }

    // ---------------------------------------------------------------------
    // تأییدکننده‌ی رمز اصلی
    // ---------------------------------------------------------------------

    /**
     * HMAC-SHA256(KEK, "vulta-verify-v1|vaultId").
     *
     * تنها کاربردش این است که در مسیر «تغییر رمز» بدون باز کردن DEK بفهمیم
     * رمز فعلی درست است. تأیید اصلی همیشه تگ GCM در mpWrap است.
     */
    fun kekVerifier(kek: ByteArray, vaultId: String): ByteArray {
        requireKey(kek)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(kek, "HmacSHA256"))
        return mac.doFinal((Aad.VERIFIER_PREFIX + vaultId).toByteArray(Charsets.UTF_8))
    }

    private fun requireKey(key: ByteArray) {
        if (key.size != SecretBytes.KEY_SIZE) {
            throw IllegalArgumentException("key must be ${SecretBytes.KEY_SIZE} bytes")
        }
    }
}

/**
 * دامنه‌های AAD.
 *
 * تغییر این رشته‌ها = ناسازگاری با داده‌ی موجود. هرگز بدون migration عوض نشوند.
 */
object Aad {

    private const val PREFIX = "vulta:v1:"

    const val VERIFIER_PREFIX = "vulta-verify-v1|"

    val MASTER_PASSWORD: ByteArray = "${PREFIX}mp".toByteArray(Charsets.UTF_8)
    val RECOVERY: ByteArray = "${PREFIX}rk".toByteArray(Charsets.UTF_8)
    val DEVICE: ByteArray = "${PREFIX}device".toByteArray(Charsets.UTF_8)
    val BACKUP: ByteArray = "${PREFIX}backup".toByteArray(Charsets.UTF_8)

    /**
     * AAD آیتم گاوصندوق: به شناسه، نوع و نسخه‌ی اسکیمای payload گره می‌خورد.
     * نتیجه: جابه‌جایی ciphertext بین دو آیتم، رمزگشایی نمی‌شود.
     */
    fun item(itemId: String, typeCode: String, payloadSchema: Int): ByteArray =
        "${PREFIX}item|$itemId|$typeCode|$payloadSchema".toByteArray(Charsets.UTF_8)

    /** AAD حساب TOTP (بدون نوع، چون همیشه یکسان است). */
    fun totp(accountId: String): ByteArray =
        "${PREFIX}totp|$accountId".toByteArray(Charsets.UTF_8)

    /**
     * AAD فایل بکاپ. به هش header گره می‌خورد، پس اگر کسی متادیتا را عوض
     * کند (مثلاً `vaultId` را جعل کند)، رمزگشایی هم شكست می‌خورد و فقط بررسی
     * هش شکسته نمی‌شود.
     */
    fun backup(headerDigest: String): ByteArray =
        "${PREFIX}backup|$headerDigest".toByteArray(Charsets.UTF_8)

    /** AAD پیوست فایل. */
    fun attachment(attachmentId: String): ByteArray =
        "${PREFIX}attachment|$attachmentId".toByteArray(Charsets.UTF_8)
}
