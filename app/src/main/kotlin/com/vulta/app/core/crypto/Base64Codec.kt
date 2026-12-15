package com.vulta.app.core.crypto

import java.util.Base64

/**
 * Base64 بدون padding (URL-safe نیست؛ خروجی فقط داخل فایل کلیدها می‌نشیند).
 *
 * چرا `java.util.Base64` و نه `android.util.Base64`؟ چون API 26+ در دسترس است،
 * و همین باعث می‌شود لایه‌ی رمزنگاری روی JVM هم قابل تست باشد.
 */
object Base64Codec {

    private val encoder: Base64.Encoder = Base64.getEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getDecoder()

    fun encode(bytes: ByteArray): String = encoder.encodeToString(bytes)

    fun decode(text: String): ByteArray = decoder.decode(text)

    /** رمزگشایی امن: در صورت قالب نامعتبر null برمی‌گرداند (بدون استثنا). */
    fun decodeOrNull(text: String): ByteArray? = try {
        decoder.decode(text)
    } catch (t: Throwable) {
        null
    }
}
