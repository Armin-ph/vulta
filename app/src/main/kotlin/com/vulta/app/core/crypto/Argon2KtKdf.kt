package com.vulta.app.core.crypto

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import com.lambdapioneer.argon2kt.Argon2Version
import com.vulta.app.core.VaultError
import com.vulta.app.core.util.Logx

/**
 * پیاده‌سازی [Argon2Kdf] با کتابخانه‌ی argon2kt (پیاده‌سازی مرجع C از طریق JNI).
 *
 * چرا این کتابخانه؟ چون Argon2id در JVM/Android بومی نیست و پیاده‌سازی دستی
 * هم کند است هم خطرناک. `argon2kt` همان کد مرجع را با NDK کامپایل می‌کند.
 *
 * ⚠️ بارگذاری کتابخانه‌ی native حدود ۱۰–۵۰ms طول می‌کشد؛ اولین فراخوانی
 * باید خارج از main thread باشد (KeyManager این را تضمین می‌کند).
 *
 * ⚠️ اگر APK برای ABI دستگاه کتابخانه‌ی native نداشته باشد، خطا در لحظه‌ی
 * فراخوانی رخ می‌دهد (نه در نصب). به همین دلیل [isAvailable] واقعاً یک
 * مشتق‌سازی کوچک انجام می‌دهد، نه فقط بارگذاری کلاس.
 */
class Argon2KtKdf : Argon2Kdf {

    private val argon2: Argon2Kt by lazy { Argon2Kt() }

    override fun deriveKek(password: CharArray, params: KdfParams): ByteArray {
        val passwordBytes = Argon2Kdf.passwordToBytes(password)
        try {
            val result = argon2.hash(
                mode = Argon2Mode.ARGON2_ID,
                password = passwordBytes,
                salt = params.salt,
                tCostInIterations = params.iterations,
                mCostInKibibyte = params.memoryKiB,
                parallelism = params.parallelism,
                hashLengthInBytes = params.outputLength,
                version = Argon2Version.V13
            )
            return result.rawHashAsByteArray()
        } catch (t: Throwable) {
            // پیام استثنای native ممکن است حاوی پارامترها باشد؛ لاگ نمی‌کنیم.
            Logx.e("argon2", "derive_failed")
            throw VaultError.KdfUnavailable(t)
        } finally {
            SecretBytes.wipe(passwordBytes)
        }
    }

    /**
     * آزمون واقعی: یک Argon2id با کمترین هزینه (۸KiB، یک تکرار).
     * اگر کتابخانه‌ی native در APK نباشد، همین‌جا استثنا می‌خورد.
     */
    override fun isAvailable(): Boolean = try {
        val probe = argon2.hash(
            mode = Argon2Mode.ARGON2_ID,
            password = ByteArray(1),
            salt = ByteArray(PROBE_SALT_SIZE),
            tCostInIterations = 1,
            mCostInKibibyte = 8,
            parallelism = 1,
            hashLengthInBytes = 16,
            version = Argon2Version.V13
        ).rawHashAsByteArray()
        SecretBytes.wipe(probe)
        true
    } catch (t: Throwable) {
        Logx.e("argon2", "jni_unavailable")
        false
    }

    private companion object {
        const val PROBE_SALT_SIZE = 8
    }
}
