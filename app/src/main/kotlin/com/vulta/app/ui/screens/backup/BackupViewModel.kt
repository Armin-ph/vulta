package com.vulta.app.ui.screens.backup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.R
import com.vulta.app.VultaApplication
import com.vulta.app.core.VaultError
import com.vulta.app.core.backup.BackupMode
import com.vulta.app.core.backup.BackupNaming
import com.vulta.app.core.backup.BackupPreview
import com.vulta.app.core.backup.BackupVerification
import com.vulta.app.data.backup.BackupManager
import com.vulta.app.data.backup.BackupRecord
import com.vulta.app.data.backup.RestorePolicy
import com.vulta.app.data.backup.RestoreReport
import com.vulta.app.data.prefs.SettingsStore
import com.vulta.app.ui.util.messageRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/** پیامی که صفحه باید نشان دهد (متن از قبل ترجمه شده). */
data class BackupToast(val text: String, val error: Boolean)

/**
 * گزارش بازگردانی که باید پس از قفل شدن نشست هم دیده شود.
 *
 * چرا بیرون از ViewModel؟ چون بازگردانی گاوصندوق دیگری، نشست را قفل می‌کند و
 * صفحه از بین می‌رود؛ گزارش در حافظه‌ی فرایند می‌ماند تا بعد از باز کردن دوباره
 * نشان داده شود. هیچ داده‌ی محتوایی در آن نیست (فقط شمارش‌ها).
 */
object PendingRestoreReport {
    @Volatile
    var report: RestoreReport? = null
}

/**
 * وضعیت صفحه‌ی بکاپ.
 *
 * `pendingBytes` عمداً **در حافظه** است و در `SavedStateHandle` نمی‌رود: محتوای
 * بکاپ نباید در Bundle/دیسک سیستم بنشیند. با بستن صفحه پاک می‌شود.
 */
data class BackupUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val records: List<BackupRecord> = emptyList(),
    val latest: BackupRecord? = null,
    val autoBackupEnabled: Boolean = true,
    val retention: Int = SettingsStore.DEFAULT_BACKUP_RETENTION,
    val pendingPreview: BackupPreview? = null,
    val pendingNeedsPassword: Boolean = false,
    val pendingBytes: ByteArray? = null,
    val verification: BackupVerification? = null,
    val restoreReport: RestoreReport? = null,
    val toast: BackupToast? = null
) {
    val hasInternalBackups: Boolean get() = records.isNotEmpty()
}

/**
 * ViewModel صفحه‌ی بکاپ.
 *
 * قاعده: هر عملیات سنگین (ساخت، بازگردانی، بررسی) در `BackupManager` روی
 * `Dispatchers.IO` اجرا می‌شود؛ این‌جا فقط وضعیت UI جمع می‌شود.
 */
class BackupViewModel(application: Application) : AndroidViewModel(application) {

    private val graph = (application as VultaApplication).graph
    private val manager: BackupManager = graph.backupManager
    private val settingsStore: SettingsStore = graph.settingsStore

    private val _ui = MutableStateFlow(BackupUiState())
    val ui: StateFlow<BackupUiState> = _ui.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val settings = settingsStore.settings.first()
            val records = manager.list()
            val pending = PendingRestoreReport.report
            PendingRestoreReport.report = null
            _ui.value = _ui.value.copy(
                loading = false,
                records = records,
                latest = manager.latest(),
                autoBackupEnabled = settings.autoBackupEnabled,
                retention = settings.backupRetention,
                restoreReport = _ui.value.restoreReport ?: pending
            )
        }
    }

    // ------------------------------------------------------------------
    // تنظیمات
    // ------------------------------------------------------------------

    fun setAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoBackupEnabled(enabled)
            _ui.value = _ui.value.copy(autoBackupEnabled = enabled)
        }
    }

    fun setRetention(count: Int) {
        viewModelScope.launch {
            settingsStore.setBackupRetention(count)
            _ui.value = _ui.value.copy(retention = count.coerceIn(3, 10))
        }
    }

    // ------------------------------------------------------------------
    // ساخت
    // ------------------------------------------------------------------

    /**
     * ساخت بکاپ و تحویل بایت‌ها به صفحه تا در محل انتخاب‌شده نوشته شود.
     *
     * چرا بایت در حافظه؟ چون نوشتن در SAF نیاز به Uri دارد و Uri را فقط UI
     * می‌گیرد. حجم بکاپ یک گاوصندوق شخصی در حد چند صد کیلوبایت است.
     */
    fun createBackup(mode: BackupMode, password: CharArray?, onReady: (ByteArray, String) -> Unit) {
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true)

        viewModelScope.launch {
            runCatching { manager.create(mode, password) }
                .onSuccess { bytes ->
                    _ui.value = _ui.value.copy(
                        busy = false,
                        toast = BackupToast(getString(R.string.backup_created_toast), error = false)
                    )
                    onReady(bytes, BackupNaming.fileName(System.currentTimeMillis()))
                }
                .onFailure { error ->
                    _ui.value = _ui.value.copy(busy = false, toast = toastFor(error))
                }
        }
    }

    /** ذخیره‌ی یک نسخه در فضای خصوصی اپ (همان مسیر بکاپ خودکار). */
    fun saveInternal(mode: BackupMode, password: CharArray?) {
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true)

        viewModelScope.launch {
            runCatching {
                val bytes = manager.create(mode, password)
                val vaultId = graph.vaultSession.currentVaultId()
                val count = vaultId?.let { graph.vaultRepository.liveCount(it) } ?: 0
                manager.saveToInternal(
                    bytes = bytes,
                    mode = mode,
                    source = BackupManager.SOURCE_MANUAL,
                    createdAt = System.currentTimeMillis(),
                    itemCount = count
                )
            }
                .onSuccess {
                    _ui.value = _ui.value.copy(busy = false)
                    refresh()
                    _ui.value = _ui.value.copy(
                        toast = BackupToast(getString(R.string.backup_saved_internal_toast), error = false)
                    )
                }
                .onFailure { error ->
                    _ui.value = _ui.value.copy(busy = false, toast = toastFor(error))
                }
        }
    }

    // ------------------------------------------------------------------
    // فایل بیرونی: پیش‌نمایش / بررسی / بازگردانی
    // ------------------------------------------------------------------

    /** خواندن فایل انتخاب‌شده و نمایش پیش‌نمایش (بدون رمز). */
    fun openFile(bytes: ByteArray) {
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true)

        viewModelScope.launch {
            runCatching { manager.preview(bytes) }
                .onSuccess { preview ->
                    _ui.value = _ui.value.copy(
                        busy = false,
                        pendingPreview = preview,
                        pendingNeedsPassword = preview.mode == BackupMode.PASSWORD,
                        pendingBytes = bytes,
                        verification = null,
                        restoreReport = null
                    )
                }
                .onFailure { error ->
                    _ui.value = _ui.value.copy(busy = false, toast = toastFor(error))
                }
        }
    }

    /** بررسی سلامت فایل انتخاب‌شده (بدون نوشتن). */
    fun verifyFile(bytes: ByteArray, password: CharArray?) {
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true)

        viewModelScope.launch {
            runCatching { manager.verify(bytes, password) }
                .onSuccess { verification ->
                    _ui.value = _ui.value.copy(
                        busy = false,
                        verification = verification,
                        pendingPreview = null,
                        pendingBytes = null,
                        toast = BackupToast(
                            text = getString(
                                if (verification.allOk) {
                                    R.string.backup_verify_ok
                                } else {
                                    R.string.backup_verify_failed
                                }
                            ),
                            error = !verification.allOk
                        )
                    )
                }
                .onFailure { error ->
                    _ui.value = _ui.value.copy(busy = false, toast = toastFor(error))
                }
        }
    }

    /** بازگردانی فایل در انتظار. */
    fun restore(policy: RestorePolicy, password: CharArray?) {
        val bytes = _ui.value.pendingBytes ?: return
        if (_ui.value.busy) return
        _ui.value = _ui.value.copy(busy = true)

        viewModelScope.launch {
            runCatching { manager.restore(bytes, policy, password) }
                .onSuccess { report ->
                    _ui.value = _ui.value.copy(
                        busy = false,
                        pendingBytes = null,
                        pendingPreview = null,
                        pendingNeedsPassword = false,
                        restoreReport = if (report.sessionLocked) null else report,
                        toast = BackupToast(getString(R.string.backup_restore_done), error = false)
                    )
                    if (report.sessionLocked) {
                        // صفحه در حال خاموش شدن است؛ گزارش برای بعد از باز کردن نگه داشته می‌شود.
                        PendingRestoreReport.report = report
                    } else {
                        refresh()
                    }
                }
                .onFailure { error ->
                    _ui.value = _ui.value.copy(busy = false, toast = toastFor(error))
                }
        }
    }

    fun dismissPending() {
        _ui.value = _ui.value.copy(
            pendingBytes = null,
            pendingPreview = null,
            pendingNeedsPassword = false
        )
    }

    fun clearReport() {
        _ui.value = _ui.value.copy(restoreReport = null)
    }

    fun clearToast() {
        _ui.value = _ui.value.copy(toast = null)
    }

    /** بستن شیت نتیجه‌ی بررسی سلامت. */
    fun verifyDismiss() {
        _ui.value = _ui.value.copy(verification = null)
    }

    /** فایل یک بکاپ داخلی — صفحه خودش می‌خواند (بدون SAF). */
    fun fileOf(record: BackupRecord): File = manager.fileOf(record)

    // ------------------------------------------------------------------
    // حذف
    // ------------------------------------------------------------------

    fun delete(record: BackupRecord, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = manager.delete(record)
            refresh()
            onResult(
                getString(
                    if (ok) R.string.backup_deleted_toast else R.string.err_storage
                )
            )
        }
    }

    // ------------------------------------------------------------------

    private fun getString(resId: Int): String = getApplication<Application>().getString(resId)

    /**
     * نگاشت خطا به متن.
     *
     * ⚠️ پیام خود استثنا نمایش داده نمی‌شود؛ فقط نوعش — ممکن است داده‌ی
     * کاربر در پیام باشد.
     */
    private fun toastFor(error: Throwable): BackupToast {
        val resId = when (error) {
            is VaultError -> error.messageRes
            else -> R.string.err_backup_corrupt
        }
        return BackupToast(text = getString(resId), error = true)
    }
}

