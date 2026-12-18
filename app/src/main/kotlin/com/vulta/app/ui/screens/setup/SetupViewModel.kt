package com.vulta.app.ui.screens.setup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.R
import com.vulta.app.core.backup.BackupMode
import com.vulta.app.core.backup.BackupPreview
import com.vulta.app.core.crypto.KdfProfile
import com.vulta.app.core.session.CreateResult
import com.vulta.app.core.session.DeviceWrapResult
import com.vulta.app.core.VaultError
import com.vulta.app.data.backup.RestorePolicy
import com.vulta.app.domain.security.PasswordPolicy
import com.vulta.app.ui.util.messageRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

enum class SetupStep { INTRO, PASSWORD, RECOVERY_KEY, BIOMETRIC, RESTORE }

data class SetupUiState(
    val step: SetupStep = SetupStep.INTRO,
    val busy: Boolean = false,
    val recoveryKey: String = "",
    val errorRes: Int? = null,
    val finished: Boolean = false,
    /** فایل انتخاب‌شده برای بازگردانی — عمداً فقط در حافظه. */
    val restoreBytes: ByteArray? = null,
    val restorePreview: BackupPreview? = null,
    val restoreNeedsPassword: Boolean = false
)

/**
 * جریان ساخت گاوصندوق: رمز اصلی → نمایش کلید بازیابی → بیومتریک اختیاری.
 *
 * ⚠️ رمز اصلی هرگز در این ViewModel نگه‌داری نمی‌شود؛ به‌صورت `CharArray` از UI
 * می‌آید، فقط به [com.vulta.app.core.session.KeyManager] پاس می‌شود و بافر همان‌جا
 * صفر می‌شود. `SetupUiState` فقط رشته‌ی **کلید بازیابی** را دارد (قابل نمایش).
 */
class SetupViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    fun start() = _state.update { it.copy(step = SetupStep.PASSWORD, errorRes = null) }

    /** ورود به مرحله‌ی «بازگردانی از فایل» از صفحه‌ی معرفی. */
    fun startRestore() = _state.update { it.copy(step = SetupStep.RESTORE, errorRes = null) }

    fun clearRestore() = _state.update {
        it.copy(
            errorRes = null,
            restoreBytes = null,
            restorePreview = null,
            restoreNeedsPassword = false
        )
    }

    /** نمایش خطای ثابت (مثلاً وقتی فایل باز نشد). */
    fun showError(resId: Int) = _state.update { it.copy(errorRes = resId) }

    /**
     * خواندن فایل انتخابی و نمایش پیش‌نمایش آن (بدون رمز، بدون نوشتن).
     *
     * بایت‌ها در ViewModel می‌مانند (نه SavedState) تا در Bundle ننشینند.
     */
    fun loadRestoreFile(bytes: ByteArray) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            runCatching { graph.backupManager.preview(bytes) }
                .onSuccess { preview ->
                    _state.update {
                        it.copy(
                            busy = false,
                            step = SetupStep.RESTORE,
                            restoreBytes = bytes,
                            restorePreview = preview,
                            restoreNeedsPassword = preview.mode == BackupMode.PASSWORD,
                            errorRes = null
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, errorRes = errorMessageOf(error)) }
                }
        }
    }

    /**
     * اجرای بازگردانی کامل (فقط REPLACE) روی نصب تازه.
     *
     * اگر keys در فایل هست (حالت PASSWORD)، کلیدهای قبلی نوشته می‌شود و نشست
     * قفل می‌شود؛ AppRoot خودبه‌خود به صفحه‌ی Unlock می‌رود تا با رمز اصلی
     * قبلی وارد شوید. `finished = true` همان مسیر پایان Setup است.
     */
    fun restoreVault(password: CharArray?) {
        val bytes = _state.value.restoreBytes ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            runCatching { graph.backupManager.restore(bytes, RestorePolicy.REPLACE, password) }
                .onSuccess {
                    _state.update {
                        it.copy(
                            busy = false,
                            finished = true,
                            restoreBytes = null,
                            restorePreview = null,
                            restoreNeedsPassword = false
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, errorRes = errorMessageOf(error)) }
                }
        }
    }

    fun back() = _state.update {
        when (it.step) {
            SetupStep.INTRO -> it
            SetupStep.PASSWORD -> it.copy(step = SetupStep.INTRO, errorRes = null)
            SetupStep.RECOVERY_KEY -> it
            SetupStep.BIOMETRIC -> it.copy(step = SetupStep.RECOVERY_KEY, errorRes = null)
            SetupStep.RESTORE -> it.copy(
                step = SetupStep.INTRO,
                errorRes = null,
                restoreBytes = null,
                restorePreview = null,
                restoreNeedsPassword = false
            )
        }
    }

    fun clearError() = _state.update { it.copy(errorRes = null) }

    /** اعتبارسنجی زنده برای نمایش زیر فیلد. */
    fun issueOf(password: CharArray): PasswordPolicy.Issue? = PasswordPolicy.validate(password)

    fun createVault(password: CharArray) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, errorRes = null) }

        viewModelScope.launch {
            // KDF سنگین است؛ KeyManager خودش Dispatchers.Default را می‌گیرد.
            when (val result = graph.keyManager.createVault(password, KdfProfile.BALANCED)) {
                is CreateResult.Created -> {
                    graph.vaultRepository.ensureVaultRow(result.vaultId)
                    graph.categoryRepository.seedDefaults(result.vaultId)
                    graph.activityRepository.log(result.vaultId, "VAULT_CREATED")
                    _state.update {
                        it.copy(
                            busy = false,
                            step = SetupStep.RECOVERY_KEY,
                            recoveryKey = result.recoveryKey
                        )
                    }
                }

                is CreateResult.Rejected -> _state.update {
                    it.copy(busy = false, errorRes = result.issue.messageRes)
                }

                is CreateResult.Failed -> _state.update {
                    it.copy(busy = false, errorRes = result.error.messageRes)
                }
            }
        }
    }

    fun acknowledgeRecoveryKey() = _state.update { it.copy(step = SetupStep.BIOMETRIC) }

    fun skipBiometric() = _state.update { it.copy(finished = true) }

    /** Cipher آماده برای پیچیدن DEK؛ باید پیش از doFinal توسط BiometricPrompt تأیید شود. */
    suspend fun biometricWrapCipher(): Cipher? = withContext(Dispatchers.IO) {
        runCatching {
            val gateway = graph.keystoreGateway
            if (!gateway.createKey()) null else gateway.cipherForWrap()
        }.getOrNull()
    }

    fun enableBiometric(cipher: Cipher) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            when (val result = graph.keyManager.enableDeviceUnlock(cipher)) {
                is DeviceWrapResult.Success -> _state.update { it.copy(busy = false, finished = true) }
                is DeviceWrapResult.Locked -> _state.update {
                    it.copy(busy = false, errorRes = com.vulta.app.R.string.err_locked)
                }

                is DeviceWrapResult.Failure -> _state.update {
                    it.copy(busy = false, errorRes = result.error.messageRes)
                }
            }
        }
    }

    /** نگاشت خطا به رشتهٔ ثابت — پیام استثنا هرگز نمایش داده نمی‌شود. */
    private fun errorMessageOf(error: Throwable): Int =
        (error as? VaultError)?.messageRes ?: R.string.err_backup_corrupt
}
