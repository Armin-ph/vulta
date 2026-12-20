package com.vulta.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** حالت تم انتخابی کاربر. */
enum class ThemeMode { SYSTEM, DARK, LIGHT }

/** زبان انتخابی کاربر. SYSTEM یعنی از زبان دستگاه پیروی کن. */
enum class AppLanguage { SYSTEM, FA, EN }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    /** دقیقه تا قفل خودکار در پس‌زمینه؛ ۰ = فوری. */
    val autoLockMinutes: Int = SettingsStore.DEFAULT_AUTO_LOCK_MINUTES,
    /** با خاموش شدن صفحه فوراً قفل کن. */
    val lockOnScreenOff: Boolean = true,
    /**
     * سرویس Autofill پاسخ بدهد یا نه.
     *
     * این کلید **جایگزین** تنظیم سیستم نیست: اگر Vulta در تنظیمات اندروید به‌عنوان
     * سرویس Autofill انتخاب نشده باشد، این کلید هیچ اثری ندارد. برای خاموش‌کردن
     * سریع بدون عوض کردن تنظیمات سیستم است.
     */
    val autofillEnabled: Boolean = true,
    /** بعد از پر کردن، نشست دوباره قفل شود (معیار پذیرش فاز ۸). */
    val lockAfterAutofill: Boolean = true,
    /**
     * بکاپ خودکار روزانه در فضای خصوصی اپ.
     *
     * فقط بعد از یک بار باز شدن گاوصندوق در همان روز اجرا می‌شود، چون کلید
     * بکاپ از DEK می‌آید و DEK فقط در نشست باز وجود دارد.
     */
    val autoBackupEnabled: Boolean = false,
    /** چند نسخه‌ی خودکار نگه داشته شود (۳ تا ۱۰). */
    val backupRetention: Int = SettingsStore.DEFAULT_BACKUP_RETENTION,
    /**
     * بررسی خودکار به‌روزرسانی هنگام باز شدن برنامه.
     *
     * پیش‌فرض **خاموش** است (وعده‌ی README: آپدیت‌چک اختیاری است و روشن نیست).
     * یک GET به api.github.com — فقط اگر این کلید روشن باشد.
     */
    val updateCheckEnabled: Boolean = false,
    /**
     * جلوگیری از اسکرین‌شات و پیش‌نمایش در Recents (FLAG_SECURE).
     *
     * پیش‌فرض روشن است (رفتار امن قبلی)؛ کاربر می‌تواند از تنظیمات خاموشش کند
     * تا بتواند اسکرین‌شات بگیرد.
     */
    val blockScreenshots: Boolean = true
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vulta_settings"
)

/**
 * تنظیمات غیرحساس برنامه.
 *
 * ⚠️ هیچ کلید، رمز یا مقدار حساسی اینجا ذخیره نمی‌شود — این فایل روی دیسک
 * رمزنگاری‌شده نیست. کلیدها در `core/crypto/KeyBlobStorage` نگه‌داری می‌شوند.
 */
class SettingsStore(private val context: Context) {

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME].toThemeMode(),
            language = prefs[KEY_LANGUAGE].toAppLanguage(),
            autoLockMinutes = (prefs[KEY_AUTO_LOCK] ?: DEFAULT_AUTO_LOCK_MINUTES)
                .coerceIn(MIN_AUTO_LOCK_MINUTES, MAX_AUTO_LOCK_MINUTES),
            lockOnScreenOff = prefs[KEY_LOCK_ON_SCREEN_OFF] ?: true,
            autofillEnabled = prefs[KEY_AUTOFILL_ENABLED] ?: true,
            lockAfterAutofill = prefs[KEY_LOCK_AFTER_AUTOFILL] ?: true,
            autoBackupEnabled = prefs[KEY_AUTO_BACKUP] ?: false,
            backupRetention = (prefs[KEY_BACKUP_RETENTION] ?: DEFAULT_BACKUP_RETENTION)
                .coerceIn(MIN_BACKUP_RETENTION, MAX_BACKUP_RETENTION),
            updateCheckEnabled = prefs[KEY_UPDATE_CHECK] ?: false,
            blockScreenshots = prefs[KEY_BLOCK_SCREENSHOTS] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.settingsDataStore.edit {
            it[KEY_AUTO_LOCK] = minutes.coerceIn(MIN_AUTO_LOCK_MINUTES, MAX_AUTO_LOCK_MINUTES)
        }
    }

    suspend fun setLockOnScreenOff(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_LOCK_ON_SCREEN_OFF] = enabled }
    }

    suspend fun setAutofillEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTOFILL_ENABLED] = enabled }
    }

    suspend fun setLockAfterAutofill(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_LOCK_AFTER_AUTOFILL] = enabled }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_BACKUP] = enabled }
    }

    suspend fun setBackupRetention(count: Int) {
        context.settingsDataStore.edit {
            it[KEY_BACKUP_RETENTION] = count.coerceIn(MIN_BACKUP_RETENTION, MAX_BACKUP_RETENTION)
        }
    }

    suspend fun setUpdateCheckEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_UPDATE_CHECK] = enabled }
    }

    suspend fun setBlockScreenshots(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_BLOCK_SCREENSHOTS] = enabled }
    }

    /**
     * آخرین نسخه‌ای که وضعیت «تازه‌ها» برایش مشخص شده؛ `null` = نصب تازه.
     *
     * عمداً بیرون از [AppSettings] است: فقط منطق آپدیت مصرفش می‌کند و نیازی
     * به مشاهده‌ی reactive آن نیست.
     */
    suspend fun lastAppVersion(): String? =
        context.settingsDataStore.data.map { it[KEY_LAST_APP_VERSION] }.first()

    suspend fun setLastAppVersion(version: String) {
        context.settingsDataStore.edit { it[KEY_LAST_APP_VERSION] = version }
    }

    private fun String?.toThemeMode(): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == this } ?: ThemeMode.SYSTEM

    private fun String?.toAppLanguage(): AppLanguage =
        AppLanguage.entries.firstOrNull { it.name == this } ?: AppLanguage.SYSTEM

    companion object {
        const val DEFAULT_AUTO_LOCK_MINUTES = 2
        const val MIN_AUTO_LOCK_MINUTES = 0
        const val MAX_AUTO_LOCK_MINUTES = 60

        const val DEFAULT_BACKUP_RETENTION = 5
        const val MIN_BACKUP_RETENTION = 3
        const val MAX_BACKUP_RETENTION = 10

        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_AUTO_LOCK = intPreferencesKey("auto_lock_minutes")
        private val KEY_LOCK_ON_SCREEN_OFF = booleanPreferencesKey("lock_on_screen_off")
        private val KEY_AUTOFILL_ENABLED = booleanPreferencesKey("autofill_enabled")
        private val KEY_LOCK_AFTER_AUTOFILL = booleanPreferencesKey("lock_after_autofill")
        private val KEY_AUTO_BACKUP = booleanPreferencesKey("auto_backup_enabled")
        private val KEY_BACKUP_RETENTION = intPreferencesKey("backup_retention")
        private val KEY_UPDATE_CHECK = booleanPreferencesKey("update_check_enabled")
        private val KEY_BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        private val KEY_LAST_APP_VERSION = stringPreferencesKey("last_app_version")
    }
}
