package com.vulta.app.core.totp

import com.vulta.app.core.crypto.SecretBytes

/**
 * Base32 (RFC 4648) برای TOTP.
 *
 * چرا دستی و نه کتابخانه؟ TOTP فقط decode لازم دارد، الگوریتم کوتاه است و
 * وابستگی اضافه در یک اپ امنیتی سطح حمله را بی‌دلیل بزرگ می‌کند.
 *
 * قواعد ورودی که در عمل دیده می‌شوند (و همه پذیرفته می‌شوند):
 *  • فاصله و خط‌تیره و کاراکترهای کنترلی نادیده گرفته می‌شوند (`JBSW Y3DP` رایج است)
 *  • کوچک/بزرگ بودن حروف مهم نیست
 *  • پدینگ `=` اختیاری است
 *  • هر نویسهٔ بیرون الفبا → خطای مشخص، نه صفر خاموش
 */
object Base32 {

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    private val LOOKUP: IntArray = IntArray(128) { -1 }.also { table ->
        ALPHABET.forEachIndexed { index, ch -> table[ch.code] = index }
    }

    sealed interface Result {
        data class Ok(val bytes: ByteArray) : Result
        data class Invalid(val reason: Reason) : Result
    }

    enum class Reason { EMPTY, BAD_CHARACTER, BAD_LENGTH }

    /** شکست = `null` (برای مسیرهایی که خطا را در سطح بالاتر نشان می‌دهند). */
    fun decodeOrNull(input: String?): ByteArray? = (decode(input) as? Result.Ok)?.bytes

    fun decode(input: String?): Result {
        if (input.isNullOrBlank()) return Result.Invalid(Reason.EMPTY)

        // فیلتر نویسه‌های تزئینی: فاصله، تب، خط جدید، خط‌تیره، پدینگ
        val clean = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '=' || ch.isWhitespace() || ch == '-' || ch == '_' -> Unit
                else -> clean.append(ch.uppercaseChar())
            }
        }
        if (clean.isEmpty()) return Result.Invalid(Reason.EMPTY)

        // طول‌های ۱، ۳ و ۶ (باقی‌مانده بر ۸) در Base32 معتبر نیستند
        val remainder = clean.length % 8
        if (remainder == 1 || remainder == 3 || remainder == 6) {
            return Result.Invalid(Reason.BAD_LENGTH)
        }

        val out = ByteArray(clean.length * 5 / 8)
        var buffer = 0
        var bits = 0
        var written = 0

        for (ch in clean) {
            val code = ch.code
            val value = if (code < 128) LOOKUP[code] else -1
            if (value < 0) return Result.Invalid(Reason.BAD_CHARACTER)
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out[written++] = ((buffer shr bits) and 0xFF).toByte()
            }
        }
        return Result.Ok(out)
    }

    /** کدگذاری بدون پدینگ (برای نمایش/انتقال). */
    fun encode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(ALPHABET[(buffer shr bits) and 0x1F])
            }
        }
        if (bits > 0) {
            sb.append(ALPHABET[(buffer shl (5 - bits)) and 0x1F])
        }
        return sb.toString()
    }

    /** نسخه‌ی نمایشی گروه‌بندی‌شده (۴ نویسه) برای صفحه‌ی جزئیات. */
    fun formatGroups(secret: String): String =
        secret.uppercase().filter { ch -> ALPHABET.indexOf(ch) >= 0 }
            .chunked(4).joinToString(" ")

    /** پاک‌سازی آرایه‌ی رمزگشایی‌شده پس از استفاده. */
    fun wipe(bytes: ByteArray?) {
        if (bytes != null) SecretBytes.wipe(bytes)
    }
}
