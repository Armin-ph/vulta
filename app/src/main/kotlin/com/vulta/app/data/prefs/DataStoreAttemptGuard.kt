package com.vulta.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vulta.app.core.session.AttemptGuard
import kotlinx.coroutines.flow.first

/**
 * ذخیره‌ی شمارنده‌ی تلاش‌های ناموفق در DataStore.
 *
 * چرا جدا از `SettingsStore`؟ چون شمارنده «حالت امنیتی» است و نباید با پاک‌کردن
 * تنظیمات عادی صفر شود. فایل مستقل: `vulta_guard.preferences_pb`.
 *
 * چرا اینجا رمزنگاری نیست؟ چون خود شمارنده داده‌ی حساسی نیست؛ اما اگر مهاجم
 * بتواند آن را صفر کند، عملاً محدودیت را برداشته. برای همین:
 *  • فایل در فضای خصوصی اپ است.
 *  • پاک‌کردن داده‌ی اپ = پاک‌شدن گاوصندوق هم (بدون backup).
 *  • در ۱٫۱ می‌توان با Keystore یک MAC روی این مقدار گذاشت.
 */
class DataStoreAttemptGuard(private val context: Context) : AttemptGuard {

    override suspend fun remainingDelayMillis(): Long {
        val prefs = context.guardDataStore.data.first()
        val failures = prefs[KEY_FAILURES] ?: 0
        val lastAt = prefs[KEY_LAST_AT] ?: 0L
        val delay = AttemptGuard.delayForFailureCount(failures)
        if (delay == 0L) return 0L
        val elapsed = System.currentTimeMillis() - lastAt
        return (delay - elapsed).coerceAtLeast(0L)
    }

    override suspend fun recordFailure(): Long {
        var resultingDelay = 0L
        context.guardDataStore.edit { prefs ->
            val failures = (prefs[KEY_FAILURES] ?: 0) + 1
            prefs[KEY_FAILURES] = failures
            prefs[KEY_LAST_AT] = System.currentTimeMillis()
            resultingDelay = AttemptGuard.delayForFailureCount(failures)
        }
        return resultingDelay
    }

    override suspend fun reset() {
        context.guardDataStore.edit { prefs ->
            prefs.remove(KEY_FAILURES)
            prefs.remove(KEY_LAST_AT)
        }
    }

    private companion object {
        val KEY_FAILURES = intPreferencesKey("unlock_failures")
        val KEY_LAST_AT = longPreferencesKey("unlock_last_failure_at")
    }
}

private val Context.guardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vulta_guard"
)
