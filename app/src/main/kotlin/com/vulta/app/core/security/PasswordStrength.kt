package com.vulta.app.core.security

import kotlin.math.ln

/**
 * تخمین قدرت رمز — محافظه‌کار و قابل توضیح.
 *
 * این ماژول **متر امنیتی نیست**؛ فقط یک تخمین آنتروپی است. عمداً هیچ‌جا ادعا
 * نمی‌کند رمز «امن» است، چون بدون لیست رمزهای نشت‌کرده (فاز ۷) نمی‌شود.
 *
 * روش:
 *  ۱. اندازه‌ی الفبای **واقعاً استفاده‌شده** شمرده می‌شود (حروف کوچک/بزرگ، رقم،
 *     نماد) — نه چیزهایی که کاربر تیک زده.
 *  ۲. آنتروپی = طول × log2(اندازه‌ی الفبا).
 *  ۳. جریمه‌های محافظه‌کار: کاراکتر تکراری پشت‌سرهم، دنباله‌های خطی
 *     (`abc`, `123`, `qwer`)، و الگوی تک‌نویسه‌ای.
 *  ۴. زمان کرک با نرخ ۱۰^۱۰ حدس بر ثانیه (حمله‌ی آفلاین با GPU روی هش سریع).
 *     یعنی عدد خوش‌بینانه است، نه ترسناک — و همین درست است.
 */
object PasswordStrength {

    /** برچسب سطح — UI آن را به رشته‌ی ترجمه‌شده نگاشت می‌کند. */
    enum class Label { VERY_WEAK, WEAK, FAIR, STRONG, VERY_STRONG }

    data class Result(
        /** ۰ تا ۴ — مستقیم به StrengthMeter. */
        val level: Int,
        val label: Label,
        val bits: Double,
        val crackSeconds: Double
    ) {
        val isAcceptable: Boolean get() = level >= 3
    }

    private const val GUESSES_PER_SECOND = 1.0e10

    private val SEQUENCES = listOf(
        "abcdefghijklmnopqrstuvwxyz",
        "0123456789",
        "qwertyuiop",
        "asdfghjkl",
        "zxcvbnm"
    )

    fun estimate(password: String): Result {
        if (password.isEmpty()) {
            return Result(level = 0, label = Label.VERY_WEAK, bits = 0.0, crackSeconds = 0.0)
        }

        var lower = false
        var upper = false
        var digit = false
        var symbol = false
        var other = false

        for (ch in password) {
            when {
                ch in 'a'..'z' -> lower = true
                ch in 'A'..'Z' -> upper = true
                ch in '0'..'9' -> digit = true
                ch.code in 33..126 -> symbol = true
                else -> other = true
            }
        }

        var alphabet = 0
        if (lower) alphabet += 26
        if (upper) alphabet += 26
        if (digit) alphabet += 10
        if (symbol) alphabet += 33
        if (other) alphabet += 100

        var bits = password.length * log2(alphabet.coerceAtLeast(2).toDouble())

        // جریمه‌ی نویسه‌ی تکراری پشت‌سرهم
        bits -= repeatedPenalty(password)
        // جریمه‌ی دنباله‌ی خطی
        bits -= sequencePenalty(password)
        // رمزهای خیلی کوتاه هرچقدر هم متنوع باشند ضعیف‌اند
        if (password.length < 8) bits -= (8 - password.length) * 1.5

        bits = bits.coerceAtLeast(0.0)

        // انتظار حمله‌ی نیم‌فضا: 2^(bits-1) تلاش
        val expectedGuesses = Math.pow(2.0, bits - 1.0)
        val crackSeconds = expectedGuesses / GUESSES_PER_SECOND

        val (level, label) = when {
            bits < 28.0 -> 1 to Label.VERY_WEAK
            bits < 40.0 -> 2 to Label.WEAK
            bits < 60.0 -> 3 to Label.FAIR
            bits < 90.0 -> 4 to Label.STRONG
            else -> 4 to Label.VERY_STRONG
        }

        return Result(level = level, label = label, bits = bits, crackSeconds = crackSeconds)
    }

    /**
     * زمان کرک به زبان انسانی — کوتاه و بی‌اغراق.
     * ورودی ثانیه؛ خروجی مثل «۴ قرن» یا «۲ ساعت» با کلید ترجمه‌ی سطح بالا.
     */
    fun crackTimeBucket(seconds: Double): Bucket = when {
        seconds < 60 -> Bucket.SECONDS
        seconds < 3_600 -> Bucket.MINUTES
        seconds < 86_400 -> Bucket.HOURS
        seconds < 2_592_000 -> Bucket.DAYS
        seconds < 31_536_000 -> Bucket.MONTHS
        seconds < 3_153_600_000.0 -> Bucket.YEARS
        seconds < 3.1536e11 -> Bucket.CENTURIES
        else -> Bucket.UNREACHABLE
    }

    enum class Bucket { SECONDS, MINUTES, HOURS, DAYS, MONTHS, YEARS, CENTURIES, UNREACHABLE }

    /** مقدار تقریبی در همان واحد — برای نمایش «۳٫۲ قرن». */
    fun bucketValue(seconds: Double, bucket: Bucket): Double = when (bucket) {
        Bucket.SECONDS -> seconds
        Bucket.MINUTES -> seconds / 60.0
        Bucket.HOURS -> seconds / 3_600.0
        Bucket.DAYS -> seconds / 86_400.0
        Bucket.MONTHS -> seconds / 2_592_000.0
        Bucket.YEARS -> seconds / 31_536_000.0
        Bucket.CENTURIES -> seconds / 3_153_600_000.0
        Bucket.UNREACHABLE -> 0.0
    }

    private fun repeatedPenalty(password: String): Double {
        var penalty = 0.0
        var runLength = 1
        for (index in 1 until password.length) {
            if (password[index] == password[index - 1]) {
                runLength++
            } else {
                if (runLength > 1) penalty += (runLength - 1) * 1.5
                runLength = 1
            }
        }
        if (runLength > 1) penalty += (runLength - 1) * 1.5

        // کل رمز یک نویسه‌ی تکراری است
        if (password.length > 2 && password.all { it == password[0] }) {
            penalty += password.length * 3.0
        }
        return penalty
    }

    private fun sequencePenalty(password: String): Double {
        val lowered = password.lowercase()
        var penalty = 0.0
        for (sequence in SEQUENCES) {
            for (index in 0..(sequence.length - 3)) {
                val chunk = sequence.substring(index, index + 3)
                if (lowered.contains(chunk)) penalty += 3.0
                val reversed = chunk.reversed()
                if (lowered.contains(reversed)) penalty += 3.0
            }
        }
        // سال‌های رایج
        if (Regex("(19|20)\\d{2}").containsMatchIn(lowered)) penalty += 4.0
        return penalty
    }

    private fun log2(value: Double): Double = ln(value) / ln(2.0)
}
