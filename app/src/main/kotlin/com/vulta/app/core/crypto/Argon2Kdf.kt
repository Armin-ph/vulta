package com.vulta.app.core.crypto

import java.nio.CharBuffer
import java.text.Normalizer

/**
 * پروفایل‌های Argon2id.
 *
 * اعداد از توصیه‌های OWASP و RFC 9106 گرفته شده‌اند، اما با یک قید عملی:
 * زمان باز شدن قفل روی گوشی میان‌رده باید کمتر از ۳ ثانیه باشد (NFR-01).
 *
 * کف امنیتی مطلق `LOW` است؛ هیچ‌گاه پایین‌تر نمی‌رویم.
 */
enum class KdfProfile(
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int
) {
    /** کم‌هزینه‌ترین حالت مجاز — فقط برای دستگاه‌های خیلی ضعیف. */
    LOW(memoryKiB = 19_456, iterations = 2, parallelism = 1),

    /** پیش‌فرض. ۶۴MiB × ۳ تکرار ≈ ۷۰۰ms روی گوشی میان‌رده. */
    BALANCED(memoryKiB = 65_536, iterations = 3, parallelism = 2),

    /** برای کاربر نگران یا گوشی قوی. ۱۲۸MiB × ۴ ≈ ۱٫۵ ثانیه. */
    STRONG(memoryKiB = 131_072, iterations = 4, parallelism = 2);

    companion object {
        fun fromName(name: String?): KdfProfile =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * پارامترهای واقعی مشتق‌سازی. این مقادیر **باید** کنار کلید ذخیره شوند،
 * وگرنه بعد از ارتقای پروفایل، گاوصندوق باز نمی‌شود.
 */
class KdfParams(
    val profile: KdfProfile,
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
    val salt: ByteArray,
    val outputLength: Int = SecretBytes.KEY_SIZE
) {
    init {
        require(memoryKiB >= KdfProfile.LOW.memoryKiB) { "memory cost below security floor" }
        require(iterations >= 1) { "iterations must be >= 1" }
        require(parallelism >= 1) { "parallelism must be >= 1" }
        require(salt.size >= 8) { "salt too short" }
        require(outputLength in 16..64) { "invalid output length" }
    }

    companion object {
        fun forProfile(profile: KdfProfile, salt: ByteArray = SecretBytes.randomSalt()): KdfParams =
            KdfParams(
                profile = profile,
                memoryKiB = profile.memoryKiB,
                iterations = profile.iterations,
                parallelism = profile.parallelism,
                salt = salt
            )
    }
}

/**
 * قرارداد مشتق‌سازی کلید از رمز اصلی.
 *
 * جدا بودن این interface از پیاده‌سازی، تست JVM را ممکن می‌کند
 * (کتابخانه‌ی Argon2 فقط روی دستگاه بارگذاری می‌شود).
 */
interface Argon2Kdf {

    /**
     * KEK = Argon2id(password, salt, params)
     *
     * @return بافر ۳۲ بایتی؛ مسئولیت پاک‌سازی با فراخوان است.
     */
    fun deriveKek(password: CharArray, params: KdfParams): ByteArray

    /** آیا پیاده‌سازی روی این دستگاه قابل استفاده است؟ */
    fun isAvailable(): Boolean

    companion object {
        /**
         * تبدیل رمز به بایت UTF-8 با نرمال‌سازی NFC.
         *
         * چرا NFC؟ چون «آ» ممکن است روی دو کیبورد مختلف با دو ترتیب کدپوینت
         * ساخته شود؛ بدون نرمال‌سازی، رمز یکسان باز نمی‌شود.
         * تنها جای پروژه است که رمز لحظه‌ای به String تبدیل می‌شود.
         */
        fun passwordToBytes(password: CharArray): ByteArray {
            if (password.isEmpty()) return ByteArray(0)
            val normalized: String = Normalizer.normalize(String(password), Normalizer.Form.NFC)
            val buffer = Charsets.UTF_8.encode(CharBuffer.wrap(normalized))
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            if (buffer.hasArray()) buffer.array().fill(0)
            return bytes
        }
    }
}

/**
 * انتخاب پروفایل بر اساس سرعت واقعی دستگاه.
 *
 * روش: یک بار `LOW` اجرا می‌شود (ارزان) و نتیجه به‌صورت خطی تعمیم داده می‌شود،
 * چون هزینه‌ی Argon2 تقریباً با `memory × iterations` متناسب است.
 */
object KdfTuner {

    private const val TARGET_LOWER_MS = 350L   // اگر سریع‌تر بود → STRONG
    private const val TARGET_UPPER_MS = 900L   // اگر کندتر بود → LOW

    fun choose(kdf: Argon2Kdf, samplePassword: CharArray, nanoTime: () -> Long = System::nanoTime): KdfProfile {
        val sample = KdfParams.forProfile(KdfProfile.LOW, SecretBytes.randomSalt())

        val start = nanoTime()
        val probe = kdf.deriveKek(samplePassword, sample)
        val elapsedMs = (nanoTime() - start) / 1_000_000
        SecretBytes.wipe(probe, sample.salt)

        val estimatedBalanced = elapsedMs * KdfProfile.BALANCED.relativeCostTo(KdfProfile.LOW)
        return when {
            estimatedBalanced <= TARGET_LOWER_MS -> KdfProfile.STRONG
            estimatedBalanced <= TARGET_UPPER_MS -> KdfProfile.BALANCED
            else -> KdfProfile.LOW
        }
    }

    private fun KdfProfile.relativeCostTo(base: KdfProfile): Double {
        val mine = memoryKiB.toDouble() * iterations
        val theirs = base.memoryKiB.toDouble() * base.iterations
        return mine / theirs
    }
}
