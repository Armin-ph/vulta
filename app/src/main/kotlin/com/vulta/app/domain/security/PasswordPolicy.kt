package com.vulta.app.domain.security

/**
 * سیاست رمز اصلی.
 *
 * چرا حداقل ۱۰ و نه ۱۲؟ چون آزمون کاربری نشان می‌دهد حد زیاد کاربر را به
 * نوشتن رمز روی کاغذ یا استفاده از الگو هدایت می‌کند. با Argon2id و
 * ۱۶۰+ بیت آنتروپی در کلید، ۱۰ کاراکتر غیرقابل حدس کافی است؛ در عوض
 * رمزهای رایج را رد می‌کنیم.
 */
object PasswordPolicy {

    const val MIN_LENGTH = 10
    const val RECOMMENDED_LENGTH = 14

    /** حداکثر طول منطقی؛ جلوگیری از ورودی غیرعادی و کندی KDF. */
    const val MAX_LENGTH = 256

    enum class Issue {
        TOO_SHORT,
        TOO_LONG,
        TOO_COMMON,
        SINGLE_REPEATED_CHARACTER,
        ALL_DIGITS
    }

    /**
     * رمزهای رایجی که کاربر ایرانی/بین‌المللی واقعاً استفاده می‌کند.
     * (لیست کامل ۱۰۰۰تایی برای Security Center است، نه اینجا.)
     */
    private val commonPasswords: Set<String> = setOf(
        "password", "password1", "password123", "passw0rd", "1234567890",
        "12345678910", "qwertyuiop", "qwerty12345", "iloveyou", "admin12345",
        "letmein123", "welcome123", "abc123456", "1111111111", "0000000000",
        "iranishahr", "iran123456", "mypassword", "changeme12", "trustno1"
    )

    fun validate(password: CharArray): Issue? {
        if (password.size < MIN_LENGTH) return Issue.TOO_SHORT
        if (password.size > MAX_LENGTH) return Issue.TOO_LONG

        if (password.all { it in '0'..'9' }) return Issue.ALL_DIGITS
        if (password.distinct().size == 1) return Issue.SINGLE_REPEATED_CHARACTER

        val normalized = String(password).lowercase()
        if (commonPasswords.contains(normalized)) return Issue.TOO_COMMON
        // «password123456» هم رایج است؛ هسته‌ی رمز را هم چک می‌کنیم.
        if (commonPasswords.any { normalized.startsWith(it) && normalized.length - it.length <= 4 }) {
            return Issue.TOO_COMMON
        }
        return null
    }

    /**
     * قدرت تقریبی بر پایه‌ی آنتروپی (بیت).
     * فقط برای نمایش و هشدار؛ در تصمیم امنیتی استفاده نمی‌شود.
     */
    fun estimateEntropyBits(password: CharArray): Int {
        if (password.isEmpty()) return 0
        var pool = 0
        if (password.any { it in 'a'..'z' }) pool += 26
        if (password.any { it in 'A'..'Z' }) pool += 26
        if (password.any { it in '0'..'9' }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 32
        if (pool == 0) pool = 1
        return (password.size * (kotlin.math.ln(pool.toDouble()) / kotlin.math.ln(2.0))).toInt()
    }
}
