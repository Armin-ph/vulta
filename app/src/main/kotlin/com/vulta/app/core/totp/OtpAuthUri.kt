package com.vulta.app.core.totp

import java.net.URLDecoder
import java.util.Locale

/**
 * تجزیه‌ی `otpauth://totp/...` — خروجی QR یا ورودی «پیست».
 *
 * سخت‌گیری عمدی: هر چیزی که **کاملاً** روشن نباشد رد می‌شود، چون یک حساب TOTP
 * با secret اشتباه یعنی کاربر همیشه کد غلط می‌بیند و دنبال باگ در جای دیگر می‌گردد.
 *
 * پشتیبانی:
 *  • `otpauth://totp/Issuer:account?secret=…&issuer=…&digits=…&period=…&algorithm=…`
 *  • `otpauth://hotp/…` **رد می‌شود** (شمارنده‌ی دستی خارج از دامنه‌ی این ابزار)
 *  • برچسب بدون دونقطه هم پذیرفته می‌شود (issuer از پارامتر خوانده می‌شود)
 *  • پارامترهای ناشناخته نادیده گرفته می‌شوند
 */
object OtpAuthUri {

    data class Parsed(
        val issuer: String,
        val accountName: String,
        val secretBase32: String,
        val digits: Int,
        val period: Int,
        val algorithm: TotpEngine.Algorithm
    ) {
        fun config(): TotpEngine.Config =
            TotpEngine.Config(digits = digits, period = period, algorithm = algorithm)
    }

    sealed interface Result {
        data class Ok(val parsed: Parsed) : Result
        data class Invalid(val reason: Reason) : Result
    }

    enum class Reason {
        NOT_OTPAUTH,
        UNSUPPORTED_TYPE,
        MISSING_SECRET,
        BAD_SECRET,
        MISSING_LABEL
    }

    fun parse(raw: String?): Result {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return Result.Invalid(Reason.NOT_OTPAUTH)

        val lower = text.lowercase(Locale.ROOT)
        if (!lower.startsWith("otpauth://")) return Result.Invalid(Reason.NOT_OTPAUTH)

        val afterScheme = text.substring("otpauth://".length)
        val type = afterScheme.substringBefore('/').lowercase(Locale.ROOT)
        if (type != "totp") return Result.Invalid(Reason.UNSUPPORTED_TYPE)

        val rest = afterScheme.substringAfter('/', "")
        val rawLabel = rest.substringBefore('?')
        val query = if (rest.contains('?')) rest.substringAfter('?') else ""

        val params = parseQuery(query)

        val secret = params["secret"]?.replace(" ", "")?.replace("=", "")
        if (secret.isNullOrBlank()) return Result.Invalid(Reason.MISSING_SECRET)
        if (Base32.decodeOrNull(secret) == null) return Result.Invalid(Reason.BAD_SECRET)

        val decodedLabel = decode(rawLabel)
        if (decodedLabel.isBlank()) return Result.Invalid(Reason.MISSING_LABEL)

        val labelIssuer: String
        val account: String
        if (decodedLabel.contains(':')) {
            labelIssuer = decodedLabel.substringBefore(':').trim()
            account = decodedLabel.substringAfter(':').trim()
        } else {
            labelIssuer = ""
            account = decodedLabel.trim()
        }

        val issuer = params["issuer"]?.let(::decode)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: labelIssuer

        val digits = params["digits"]?.toIntOrNull()?.takeIf { it in 4..10 }
            ?: TotpEngine.DEFAULT_DIGITS
        val period = params["period"]?.toIntOrNull()?.takeIf { it in 1..120 }
            ?: TotpEngine.DEFAULT_PERIOD
        val algorithm = TotpEngine.Algorithm.fromName(params["algorithm"])

        return Result.Ok(
            Parsed(
                issuer = issuer.ifEmpty { account },
                accountName = account.ifEmpty { issuer },
                secretBase32 = secret.uppercase(Locale.ROOT),
                digits = digits,
                period = period,
                algorithm = algorithm
            )
        )
    }

    /**
     * نرمال‌سازی secret دستی: حذف فاصله/خط‌تیره، بزرگ‌کردن حروف، و پذیرش
     * Base32 معتبر. خروجی `null` = نامعتبر.
     */
    fun normalizeSecret(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val cleaned = input.filterNot { it.isWhitespace() || it == '-' || it == '_' }
        if (Base32.decodeOrNull(cleaned) == null) return null
        return cleaned.uppercase(Locale.ROOT)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        query.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            val value = pair.substringAfter('=', "")
            if (key.isNotEmpty() && !map.containsKey(key)) {
                map[key] = decode(value)
            }
        }
        return map
    }

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, "UTF-8")
    }.getOrElse { value }
}
