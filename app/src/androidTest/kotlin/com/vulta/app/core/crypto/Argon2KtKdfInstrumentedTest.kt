package com.vulta.app.core.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/**
 * تست instrumentation برای Argon2id.
 *
 * ⚠️ چرا instrumentation و نه unit test؟ چون `argon2kt` کتابخانه‌ی native است
 * (کد مرجع C از طریق JNI) و روی JVM دسکتاپ بارگذاری نمی‌شود. این تنها جایی است
 * که خروجی واقعی Argon2id سنجیده می‌شود.
 *
 * بردار مرجع (KAT): Argon2id، نسخه v=19 (V13)، password=`password`،
 * salt=`somesalt` (۸ بایت)، t=3، m=65536 KiB، p=2، خروجی ۳۲ بایت.
 * مقدار مورد انتظار با پیاده‌سازی مرجع (argon2-cffi که همان libargon2 است)
 * تولید شده:
 *
 * `3cad65eadbde748b76a4219f400d5f5f20f2128e0daa9fc5c9f9bd07f1c75dd6`
 *
 * اگر این تست روی دستگاه پاس شود، یعنی پارامترها و نسخه‌ی الگوریتم دقیقاً همان
 * چیزی است که پیاده‌سازی مرجع تولید می‌کند. اگر پاس نشود، یعنی کتابخانه پارامترها
 * را جور دیگری می‌فرستد و باید **قبل از انتشار** بررسی شود.
 *
 * اجرا: `gradlew connectedDebugAndroidTest` یا Run در Android Studio.
 */
@RunWith(AndroidJUnit4::class)
class Argon2KtKdfInstrumentedTest {

    private val kdf = Argon2KtKdf()

    private fun balancedParams(salt: ByteArray = "somesalt".toByteArray()) = KdfParams(
        profile = KdfProfile.BALANCED,
        memoryKiB = 65_536,
        iterations = 3,
        parallelism = 2,
        salt = salt,
        outputLength = 32
    )

    @Test
    fun jniIsAvailableOnThisDevice() {
        assertThat(kdf.isAvailable()).isTrue()
    }

    @Test
    fun matchesTheReferenceTestVector() {
        val actual = kdf.deriveKek("password".toCharArray(), balancedParams())

        try {
            assertThat(SecretBytes.toHex(actual))
                .isEqualTo("3cad65eadbde748b76a4219f400d5f5f20f2128e0daa9fc5c9f9bd07f1c75dd6")
            assertThat(actual.size).isEqualTo(32)
        } finally {
            SecretBytes.wipe(actual)
        }
    }

    @Test
    fun isDeterministicForTheSameInputs() {
        val params = balancedParams()
        val first = kdf.deriveKek("password".toCharArray(), params)
        val second = kdf.deriveKek("password".toCharArray(), params)

        try {
            assertThat(first.asList()).isEqualTo(second.asList())
        } finally {
            SecretBytes.wipe(first, second)
        }
    }

    @Test
    fun differentSaltProducesDifferentKek() {
        val first = kdf.deriveKek("password".toCharArray(), balancedParams("somesalt".toByteArray()))
        val second = kdf.deriveKek("password".toCharArray(), balancedParams("othersalt".toByteArray()))

        try {
            assertThat(first.asList()).isNotEqualTo(second.asList())
        } finally {
            SecretBytes.wipe(first, second)
        }
    }

    @Test
    fun theLowProfileOpensWithinTheTimeBudget() {
        val params = KdfParams.forProfile(KdfProfile.LOW)
        SecretBytes.wipe(params.salt)

        val started = System.nanoTime()
        val kek = kdf.deriveKek("password".toCharArray(), params)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        try {
            assertThat(kek.size).isEqualTo(32)
            // حتی روی گوشی ضعیف باید کمتر از ۳ ثانیه باشد (NFR-01).
            assertThat(elapsedMs).isLessThan(3_000L)
        } finally {
            SecretBytes.wipe(kek)
        }
    }
}
