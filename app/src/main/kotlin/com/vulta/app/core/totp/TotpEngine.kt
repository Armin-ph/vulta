package com.vulta.app.core.totp

import com.vulta.app.core.crypto.SecretBytes
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * موتور TOTP — پیاده‌سازی مستقیم RFC 6238 (که خودش RFC 4226 HOTP است).
 *
 * چرا `javax.crypto.Mac`؟ HMAC-SHA1/256/512 روی همه‌ی اندرویدها هست و نوشتن دستی
 * HMAC فقط سطح خطا اضافه می‌کند. تنها بخشی که دستی است، **dynamic truncation**
 * (RFC 4226 §5.3) و فرمت‌بندی است.
 *
 * نکات صحت:
 *  • شمارش بر پایه‌ی ثانیه‌های یونیکس / period است، نه زمان محلی.
 *  • صفرهای ابتدایی کد حفظ می‌شوند (`padStart`).
 *  • `Mac` در هر فراخوانی ساخته می‌شود (Thread-safe نیست؛ نمونه‌ی مشترک باگ است).
 *  • کلید Base32 رمزگشایی و سپس **پاک** می‌شود؛ خود secret هرگز در استثنا/لاگ نمی‌رود.
 *
 * وکتورهای مرجع در `TotpEngineTest` هستند (RFC 6238 Appendix B).
 */
object TotpEngine {

    const val DEFAULT_DIGITS = 6
    const val DEFAULT_PERIOD = 30
    const val DEFAULT_ALGORITHM = "SHA1"

    /** الگوریتم‌های پشتیبانی‌شده. */
    enum class Algorithm(val macName: String) {
        SHA1("HmacSHA1"),
        SHA256("HmacSHA256"),
        SHA512("HmacSHA512");

        companion object {
            fun fromName(name: String?): Algorithm = when (name?.trim()?.uppercase(Locale.ROOT)) {
                "SHA256", "SHA-256" -> SHA256
                "SHA512", "SHA-512" -> SHA512
                else -> SHA1
            }
        }
    }

    data class Config(
        val digits: Int = DEFAULT_DIGITS,
        val period: Int = DEFAULT_PERIOD,
        val algorithm: Algorithm = Algorithm.SHA1
    ) {
        /** اصلاح مقادیر بیرون بازه — استاندارد ۶ یا ۸ رقم و دوره‌ی ۱۰–۱۲۰ ثانیه. */
        fun sanitized(): Config = copy(
            digits = digits.coerceIn(4, 10),
            period = period.coerceIn(10, 120)
        )
    }

    /**
     * کد HOTP برای شمارنده‌ی مشخص.
     * @throws IllegalArgumentException اگر Base32 نامعتبر یا خالی باشد.
     */
    fun hotp(secretBase32: String, counter: Long, config: Config = Config()): String {
        val keyBytes = Base32.decodeOrNull(secretBase32)
            ?: throw IllegalArgumentException("invalid base32 secret")
        if (keyBytes.isEmpty()) throw IllegalArgumentException("empty secret")

        return try {
            val mac = Mac.getInstance(config.algorithm.macName)
            mac.init(SecretKeySpec(keyBytes, config.algorithm.macName))

            val message = ByteArray(8)
            var value = counter
            for (index in 7 downTo 0) {
                message[index] = (value and 0xFF).toByte()
                value = value ushr 8
            }

            val hash = mac.doFinal(message)
            // RFC 4226 §5.3 — dynamic truncation
            val offset = hash[hash.lastIndex].toInt() and 0x0F
            val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)

            val digits = config.digits.coerceIn(4, 10)
            (binary % POW10[digits]).toString().padStart(digits, '0')
        } finally {
            SecretBytes.wipe(keyBytes)
        }
    }

    /** کد برای یک لحظه‌ی مشخص (میلی‌ثانیه‌ی یونیکس). */
    fun code(secretBase32: String, timeMillis: Long, config: Config = Config()): String =
        hotp(secretBase32, timeMillis / 1000L / config.period, config)

    /** ثانیه‌های باقی‌مانده تا کد بعدی (۱..period). */
    fun remainingSeconds(timeMillis: Long, period: Int = DEFAULT_PERIOD): Int {
        val safePeriod = period.coerceIn(1, 120)
        val elapsed = ((timeMillis / 1000L) % safePeriod).toInt()
        return if (elapsed == 0) safePeriod else safePeriod - elapsed
    }

    /** درصد پیشرفت (۰..۱) برای حلقه — ۱ یعنی تازه شروع شده. */
    fun progress(timeMillis: Long, period: Int = DEFAULT_PERIOD): Float =
        remainingSeconds(timeMillis, period).toFloat() / period.coerceIn(1, 120)

    /**
     * ساخت URI استاندارد otpauth برای انتقال/نمایش مجدد (QR).
     * برچسب و نام حساب URL-encoded می‌شوند؛ خود secret در URI **رمز است** و
     * فقط باید در کپی/QR موقت استفاده شود.
     */
    fun buildOtpAuthUri(
        issuer: String,
        accountName: String,
        secretBase32: String,
        config: Config = Config()
    ): String {
        val label = encode(issuer) + ":" + encode(accountName)
        return buildString {
            append("otpauth://totp/").append(label)
            append("?secret=").append(secretBase32.uppercase(Locale.ROOT).replace(" ", ""))
            append("&issuer=").append(encode(issuer))
            if (config.digits != DEFAULT_DIGITS) append("&digits=").append(config.digits)
            if (config.period != DEFAULT_PERIOD) append("&period=").append(config.period)
            if (config.algorithm != Algorithm.SHA1) {
                append("&algorithm=").append(config.algorithm.name)
            }
        }
    }

    /**
     * کد را برای خوانایی وسطش فاصله می‌دهد: «482913» → «482 913».
     * فقط نمایشی است؛ مقدار کپی‌شده بدون فاصله است.
     */
    fun formatForDisplay(code: String): String {
        if (code.length < 6) return code
        val half = code.length / 2
        return code.substring(0, half) + " " + code.substring(half)
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private val POW10 = LongArray(11).also { array ->
        var value = 1L
        for (index in array.indices) {
            array[index] = value
            value *= 10L
        }
    }
}
