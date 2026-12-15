package com.vulta.app.core.session

/**
 * محدودکننده‌ی تلاش‌های ناموفق باز کردن قفل.
 *
 * پیاده‌سازی واقعی در `data/prefs/DataStoreAttemptGuard` است (مقاوم به force-stop)
 * و نسخه‌ی درون‌حافظه‌ای برای تست JVM.
 *
 * چرا در هسته و نه در UI؟ چون هر مسیری (صفحه قفل، Autofill، بازیابی) باید
 * یکسان محدود شود؛ اگر در UI باشد، دور زدنش آسان است.
 */
interface AttemptGuard {

    /** چند میلی‌ثانیه تا تلاش بعدی مجاز است (۰ = آزاد). */
    suspend fun remainingDelayMillis(): Long

    /** ثبت یک تلاش ناموفق؛ خروجی = تاخیر جدید. */
    suspend fun recordFailure(): Long

    /** پس از باز شدن موفق. */
    suspend fun reset()

    companion object {
        /**
         * جدول تاخیر: ۳ تلاش آزاد، بعد تصاعدی.
         * مقدارها بر اساس FU-04 سند امنیت.
         */
        fun delayForFailureCount(count: Int): Long = when {
            count <= 3 -> 0L
            count <= 5 -> 5_000L
            count <= 7 -> 30_000L
            count <= 9 -> 120_000L
            else -> 300_000L
        }
    }
}

/**
 * نسخه‌ی درون‌حافظه‌ای برای تست و برای حالتی که ذخیره‌سازی در دسترس نیست.
 * (در برنامه استفاده نمی‌شود؛ جانشین امن ندارد.)
 */
class InMemoryAttemptGuard(
    private val now: () -> Long = System::currentTimeMillis
) : AttemptGuard {

    private var failures: Int = 0
    private var lastFailureAt: Long = 0L

    override suspend fun remainingDelayMillis(): Long {
        val delay = AttemptGuard.delayForFailureCount(failures)
        if (delay == 0L) return 0L
        val elapsed = now() - lastFailureAt
        return (delay - elapsed).coerceAtLeast(0L)
    }

    override suspend fun recordFailure(): Long {
        failures++
        lastFailureAt = now()
        return remainingDelayMillis()
    }

    override suspend fun reset() {
        failures = 0
        lastFailureAt = 0L
    }
}
