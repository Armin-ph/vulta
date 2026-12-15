package com.vulta.app.di

import android.content.Context
import com.vulta.app.core.crypto.Argon2Kdf
import com.vulta.app.core.crypto.Argon2KtKdf
import com.vulta.app.core.crypto.KeyBlobStorage
import com.vulta.app.core.crypto.KeystoreGateway
import com.vulta.app.core.clipboard.ClipboardGuard
import com.vulta.app.core.session.AttemptGuard
import com.vulta.app.core.session.KeyManager
import com.vulta.app.core.session.LockController
import com.vulta.app.core.session.LockPolicy
import com.vulta.app.core.session.VaultSession
import com.vulta.app.BuildConfig
import com.vulta.app.data.backup.BackupManager
import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.prefs.DataStoreAttemptGuard
import com.vulta.app.data.prefs.DeviceIdentityStore
import com.vulta.app.data.prefs.FileKeyBlobStorage
import com.vulta.app.data.repo.ActivityRepository
import com.vulta.app.data.repo.CategoryRepository
import com.vulta.app.data.repo.TagRepository
import com.vulta.app.data.repo.TotpRepository
import com.vulta.app.data.repo.VaultRepository
import com.vulta.app.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map

/**
 * سرویس‌لوکیتور دستی (بدون Hilt).
 *
 * قواعد این کلاس:
 *  • فقط ساخت و نگه‌داری وابستگی‌ها؛ هیچ منطق تجاری اینجا نیست.
 *  • همه وابستگی‌ها lazy؛ هیچ کاری روی main thread انجام نمی‌شود.
 *  • هر وابستگی که به Context نیاز دارد فقط applicationContext می‌گیرد.
 *  • Singleton بودن [vaultSession] حیاتی است: اگر دو نمونه ساخته شود، قفل کردن
 *    یکی، دیگری را قفل نمی‌کند.
 */
class AppGraph(context: Context) {

    private val appContext: Context = context.applicationContext

    /** اسکوپ عمر-برنامه برای کارهایی که به lifecycle صفحه وابسته نیستند. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** وابستگی‌های سنگین اینجا ساخته نمی‌شوند؛ اولین استفاده = ساخت. */

    // --- تنظیمات ---
    val settingsStore: SettingsStore by lazy { SettingsStore(appContext) }

    // --- رمزنگاری و نشست ---
    val vaultSession: VaultSession by lazy { VaultSession() }

    /**
     * کپی امن با پاک‌سازی ۳۰ ثانیه‌ای (`docs/09` فاز ۵).
     * روی `appScope` کار می‌کند تا زنده‌بودن تایمر به صفحه گره نخورد — کاربر
     * ممکن است بلافاصله صفحه را ببندد ولی کلیپ‌بورد هنوز پر باشد.
     */
    val clipboardGuard: ClipboardGuard by lazy {
        ClipboardGuard(appContext, appScope)
    }

    val keyBlobStorage: KeyBlobStorage by lazy { FileKeyBlobStorage(appContext) }

    val argon2Kdf: Argon2Kdf by lazy { Argon2KtKdf() }

    val attemptGuard: AttemptGuard by lazy { DataStoreAttemptGuard(appContext) }

    val keystoreGateway: KeystoreGateway by lazy { KeystoreGateway() }

    val keyManager: KeyManager by lazy {
        KeyManager(
            storage = keyBlobStorage,
            kdf = argon2Kdf,
            session = vaultSession,
            guard = attemptGuard
        )
    }

    /** قفل خودکار/صفحه‌خاموش — از ProcessLifecycleOwner و receiver در Application صدا زده می‌شود. */
    val lockController: LockController by lazy {
        LockController(
            session = vaultSession,
            policy = settingsStore.settings.map {
                LockPolicy(
                    autoLockMinutes = it.autoLockMinutes,
                    lockOnScreenOff = it.lockOnScreenOff
                )
            },
            scope = appScope
        )
    }

    // --- دیتابیس و ریپازیتوری‌ها (فاز ۲) ---

    val database: VultaDatabase by lazy { VultaDatabase.build(appContext) }

    val deviceIdentity: DeviceIdentityStore by lazy { DeviceIdentityStore(appContext) }

    val vaultRepository: VaultRepository by lazy {
        VaultRepository(
            db = database,
            session = vaultSession,
            deviceIdentity = deviceIdentity
        )
    }

    val categoryRepository: CategoryRepository by lazy { CategoryRepository(database) }

    val tagRepository: TagRepository by lazy { TagRepository(database) }

    val totpRepository: TotpRepository by lazy {
        TotpRepository(
            db = database,
            session = vaultSession,
            deviceIdentity = deviceIdentity
        )
    }

    val activityRepository: ActivityRepository by lazy {
        ActivityRepository(
            db = database,
            deviceIdentity = deviceIdentity
        )
    }

    /**
     * فاز ۹ — بکاپ محلی. تنها نقطه‌ای که فرمت خالص (`core/backup`) به دیسک و
     * دیتابیس وصل می‌شود.
     */
    val backupManager: BackupManager by lazy {
        BackupManager(
            context = appContext,
            db = database,
            session = vaultSession,
            keyBlobStorage = keyBlobStorage,
            kdf = argon2Kdf,
            deviceIdentity = deviceIdentity,
            settingsStore = settingsStore,
            appVersion = BuildConfig.VERSION_NAME
        )
    }

    /**
     * فاز ۳+ اینجا اضافه می‌شود:
     *   LockController، ViewModelهای صفحه قفل/Setup، Autofill service ...
     */
}
