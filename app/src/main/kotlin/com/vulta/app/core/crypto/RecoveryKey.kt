package com.vulta.app.core.crypto

/**
 * کلید بازیابی (Recovery Key).
 *
 * فرمت: **۲۰ بایت آنتروپی (۱۶۰ بیت)** که با الفبای Crockford Base32 به
 * ۳۲ کاراکتر تبدیل و در ۸ گروه ۴ کاراکتری نمایش داده می‌شود:
 *
 * ```
 * 7F3K-9QMX-2BTR-V8ND-4CWL-H6PZ-J5YA-3EUQ
 * ```
 *
 * چرا ۱۶۰ بیت و نه ۲۵۶؟ چون ۲۵۶ بیت ۵۲ کاراکتر می‌شد و تایپ دستی آن عملاً
 * غیرممکن است؛ کاربر آن را روی کاغذ می‌نویسد و اشتباه می‌کند. ۱۶۰ بیت
 * (۲^۱۶۰ حالت) از هر حمله‌ی عملی بسیار دور است و همچنان بالاتر از
 * حداقل توصیه‌شده‌ی NIST (۱۱۲ بیت) برای کلید متقارن است.
 *
 * الفبای Crockford: بدون I، L، O، U تا اشتباه خواندن کم شود؛ در ورودی هم
 * O→0 و I/L→1 نرمال می‌شوند.
 */
object RecoveryKey {

    const val ENTROPY_BYTES = 20
    const val CHAR_COUNT = 32
    const val GROUP_SIZE = 4

    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** تولید کلید جدید (۲۰ بایت). */
    fun generate(): ByteArray = SecretBytes.random(ENTROPY_BYTES)

    /**
     * تبدیل بایت خام به رشته‌ی نمایشی گروه‌بندی‌شده.
     * @throws IllegalArgumentException اگر طول ورودی ۲۰ بایت نباشد.
     */
    fun format(key: ByteArray): String {
        require(key.size == ENTROPY_BYTES) { "recovery key must be $ENTROPY_BYTES bytes" }
        return encodeRaw(key).chunked(GROUP_SIZE).joinToString("-")
    }

    /** نمایش بدون خط تیره (برای ذخیره/مقایسه). */
    fun encodeRaw(key: ByteArray): String {
        require(key.size == ENTROPY_BYTES) { "recovery key must be $ENTROPY_BYTES bytes" }

        val out = StringBuilder(CHAR_COUNT)
        var buffer = 0
        var bitsLeft = 0

        for (byte in key) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer ushr (bitsLeft - 5)) and 0x1F
                out.append(ALPHABET[index])
                bitsLeft -= 5
            }
        }
        // 160 % 5 == 0 → bitsLeft همیشه دقیقاً صفر است.
        return out.toString()
    }

    /**
     * خواندن ورودی کاربر.
     *
     * نرمال‌سازی: حروف کوچک، خط تیره/فاصله/نیم‌فاصله حذف، O→0، I/L→1.
     *
     * @return بایت خام یا null اگر ورودی معتبر نباشد.
     */
    fun decodeOrNull(input: String): ByteArray? {
        val normalized = StringBuilder(CHAR_COUNT)
        for (raw in input) {
            val c = raw.uppercaseChar()
            when (c) {
                '-', ' ', '\u200C', '\u2010', '\u2011', '\u2012', '\u2013', '\u2014', '_',
                // کنترل کاراکترهای bidi / BOM که در کپی‌پیست فارسی ممکن است بچسبند
                '\u200E', '\u200F', '\uFEFF' -> Unit
                'O' -> normalized.append('0')
                'I', 'L' -> normalized.append('1')
                else -> {
                    if (ALPHABET.indexOf(c) < 0) return null
                    normalized.append(c)
                }
            }
        }
        if (normalized.length != CHAR_COUNT) return null

        val out = ByteArray(ENTROPY_BYTES)
        var buffer = 0
        var bitsInBuffer = 0
        var outIndex = 0

        for (c in normalized) {
            val value = ALPHABET.indexOf(c)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bitsInBuffer += 5
            if (bitsInBuffer >= 8) {
                out[outIndex++] = ((buffer ushr (bitsInBuffer - 8)) and 0xFF).toByte()
                bitsInBuffer -= 8
            }
        }
        return if (outIndex == ENTROPY_BYTES) out else null
    }

    /** نسخه‌ی استثنایی [decodeOrNull] برای مسیرهایی که ورودی نامعتبر خطاست. */
    fun decode(input: String): ByteArray =
        decodeOrNull(input) ?: throw IllegalArgumentException("invalid recovery key format")

    /**
     * استخراج کلید پیچیدن از Recovery Key خام.
     * ورودی خام هرگز مستقیم به AES نمی‌رود؛ اول از HKDF عبور می‌کند.
     */
    fun deriveWrapKey(rawKey: ByteArray, salt: ByteArray): ByteArray =
        Hkdf.derive(
            salt = salt,
            ikm = rawKey,
            info = RecoveryWrapDescriptor.HKDF_INFO.toByteArray(Charsets.UTF_8),
            length = SecretBytes.KEY_SIZE
        )
}
