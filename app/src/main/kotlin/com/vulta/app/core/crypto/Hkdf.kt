package com.vulta.app.core.crypto

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * HKDF (RFC 5869) بر پایه‌ی HMAC-SHA256.
 *
 * استفاده در پروژه:
 *  • مشتق‌سازی کلید پیچیدن (rkKey) از Recovery Key خام
 *  • مشتق‌سازی کلید رمز فایل بکاپ در حالت VAULT_KEY (فاز ۹)
 *  • مشتق‌سازی کلید کانال در پروتکل Sync (فاز ۱۰)
 *
 * چرا HKDF و نه SHA-256 ساده؟ چون کلید باید «کلید» باشد: با salt و info جدا
 * می‌شود و هیچ رابطه‌ای با ورودی ندارد.
 */
object Hkdf {

    private const val ALGORITHM = "HmacSHA256"
    private const val HASH_LEN = 32

    /**
     * مرحله Extract: تبدیل ورودی با آنتروپی دلخواه به یک کلید شبه‌تصادفی ثابت‌طول.
     * معادل `HMAC(salt, ikm)` در RFC 5869.
     */
    fun extract(salt: ByteArray, ikm: ByteArray): ByteArray {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(HASH_LEN) else salt, ALGORITHM))
        return mac.doFinal(ikm)
    }

    /**
     * مرحله Expand: تولید خروجی به طول دلخواه از PRK (حداکثر ۲۵۵×۳۲ بایت).
     */
    fun expand(prk: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 1..(255 * HASH_LEN)) { "invalid HKDF length: $length" }

        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(prk, ALGORITHM))

        val output = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var counter = 1

        while (offset < length) {
            mac.reset()
            mac.update(previous)
            mac.update(info)
            mac.update(counter.toByte())
            val block = mac.doFinal()

            val take = minOf(block.size, length - offset)
            System.arraycopy(block, 0, output, offset, take)
            offset += take

            SecretBytes.wipe(previous)
            previous = block
            counter++
        }

        SecretBytes.wipe(previous)
        return output
    }

    /** Extract + Expand در یک فراخوانی. */
    fun derive(salt: ByteArray, ikm: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = extract(salt, ikm)
        return try {
            expand(prk, info, length)
        } finally {
            SecretBytes.wipe(prk)
        }
    }
}
