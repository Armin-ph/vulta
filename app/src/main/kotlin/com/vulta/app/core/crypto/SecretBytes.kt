package com.vulta.app.core.crypto

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * ابزار کار با بایت‌های حساس: تولید تصادفی امن، پاک‌سازی حافظه و مقایسه‌ی زمان‌ثابت.
 *
 * محدودیت صادقانه: JVM اجازه‌ی پاک‌کردن قطعی `String` را نمی‌دهد و GC ممکن است
 * کپی‌هایی جابه‌جا کند. بنابراین در تمام لایه‌ی رمزنگاری فقط با `ByteArray`
 * کار می‌کنیم و هر بافر را در `finally` صفر می‌کنیم.
 */
object SecretBytes {

    const val KEY_SIZE = 32      // AES-256
    const val NONCE_SIZE = 12    // GCM
    const val SALT_SIZE = 16
    const val HMAC_SIZE = 32     // SHA-256

    private val secureRandom = SecureRandom()

    fun random(size: Int): ByteArray = ByteArray(size).also { secureRandom.nextBytes(it) }

    fun randomKey(): ByteArray = random(KEY_SIZE)

    fun randomNonce(): ByteArray = random(NONCE_SIZE)

    fun randomSalt(): ByteArray = random(SALT_SIZE)

    /** صفر کردن یک یا چند بافر؛ ورودی null نادیده گرفته می‌شود. */
    fun wipe(vararg arrays: ByteArray?) {
        arrays.forEach { it?.fill(0) }
    }

    /**
     * اجرای یک بلوک با تضمین پاک‌سازی بافر پس از پایان (چه موفق چه استثنا).
     */
    inline fun <T> ByteArray.protect(block: (ByteArray) -> T): T =
        try {
            block(this)
        } finally {
            fill(0)
        }

    /** مقایسه‌ی زمان‌ثابت (مقاوم در برابر timing attack). */
    fun constantTimeEquals(a: ByteArray?, b: ByteArray?): Boolean {
        if (a == null || b == null) return a === b
        if (a.size != b.size) return false
        return MessageDigest.isEqual(a, b)
    }

    /** کپی امن یک بازه از بافر. */
    fun copyOf(source: ByteArray, length: Int = source.size): ByteArray =
        source.copyOfRange(0, length)

    /** نمایش هگز فقط برای تست/لاگ غیرحساس. */
    fun toHex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4])
            out.append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
