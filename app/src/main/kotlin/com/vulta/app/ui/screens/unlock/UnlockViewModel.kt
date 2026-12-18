package com.vulta.app.ui.screens.unlock

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.session.UnlockResult
import com.vulta.app.ui.security.BiometricUnlock
import com.vulta.app.ui.util.messageRes
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.crypto.Cipher

data class UnlockUiState(
    val busy: Boolean = false,
    val errorRes: Int? = null,
    /** شمارش معکوس قفل موقت (میلی‌ثانیه)؛ ۰ = ورودی آزاد. */
    val retryAfterMillis: Long = 0L,
    /** مسیر بازیابی باز است؟ */
    val recoveryVisible: Boolean = false,
    /** دکمه‌ی بیومتریک نمایش داده شود؟ (wrap وجود دارد و سخت‌افزار پشتیبانی می‌کند) */
    val biometricAvailable: Boolean = false
)

/**
 * باز کردن گاوصندوق: رمز اصلی، بیومتریک، یا کلید بازیابی + رمز جدید.
 *
 * تمام محدودیت تلاش در `AttemptGuard` (فاز ۱) اعمال می‌شود؛ این VM فقط
 * نتیجه را به شمارش معکوس تبدیل می‌کند.
 */
class UnlockViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(UnlockUiState())
    val state: StateFlow<UnlockUiState> = _state.asStateFlow()

    private var countdown: Job? = null

    init {
        // آماده‌سازی دکمه‌ی بیومتریک: deviceWrap هست؟ سخت‌افزار اجازه می‌دهد؟
        viewModelScope.launch {
            val hasWrap = graph.keyManager.metadata()?.hasBiometricWrap == true
            val available = hasWrap && BiometricUnlock.isAvailable(getApplication())
            _state.update { it.copy(biometricAvailable = available) }
        }
    }

    fun clearError() = _state.update { it.copy(errorRes = null) }

    fun unlock(password: CharArray) {
        if (_state.value.busy || _state.value.retryAfterMillis > 0L) return
        _state.update { it.copy(busy = true, errorRes = null) }

        viewModelScope.launch {
            handle(graph.keyManager.unlockWithPassword(password))
        }
    }

    fun openRecovery() = _state.update { it.copy(recoveryVisible = true, errorRes = null) }

    fun closeRecovery() = _state.update { it.copy(recoveryVisible = false, errorRes = null) }

    fun recover(recoveryKey: String, newPassword: CharArray) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, errorRes = null) }

        viewModelScope.launch {
            handle(graph.keyManager.unlockWithRecoveryKey(recoveryKey, newPassword))
        }
    }

    /** Cipher آماده برای باز کردن deviceWrap؛ null یعنی بیومتریک در دسترس نیست. */
    suspend fun biometricUnwrapCipher(): Cipher? {
        val nonce = graph.keyManager.deviceWrapNonce() ?: return null
        return runCatching { graph.keystoreGateway.cipherForUnwrap(nonce) }.getOrNull()
    }

    fun unlockWithCipher(cipher: Cipher) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            handle(graph.keyManager.unlockWithDeviceCipher(cipher))
        }
    }

    // ------------------------------------------------------------------

    private fun handle(result: UnlockResult) {
        when (result) {
            is UnlockResult.Success -> _state.update {
                it.copy(busy = false, errorRes = null, retryAfterMillis = 0L, recoveryVisible = false)
            }

            is UnlockResult.WrongPassword -> {
                _state.update { it.copy(busy = false, errorRes = com.vulta.app.R.string.err_wrong_password) }
                startCountdown(result.retryAfterMillis)
            }

            is UnlockResult.WrongRecoveryKey -> {
                _state.update { it.copy(busy = false, errorRes = com.vulta.app.R.string.err_recovery_invalid) }
                startCountdown(result.retryAfterMillis)
            }

            is UnlockResult.TooManyAttempts -> {
                _state.update { it.copy(busy = false, errorRes = com.vulta.app.R.string.err_locked_out) }
                startCountdown(result.retryAfterMillis)
            }

            is UnlockResult.Failure -> _state.update {
                it.copy(busy = false, errorRes = result.error.messageRes)
            }
        }
    }

    private fun startCountdown(millis: Long) {
        countdown?.cancel()
        if (millis <= 0L) {
            _state.update { it.copy(retryAfterMillis = 0L) }
            return
        }
        countdown = viewModelScope.launch {
            var remaining = millis
            _state.update { it.copy(retryAfterMillis = remaining) }
            while (remaining > 0L) {
                delay(TICK_MS)
                remaining = (remaining - TICK_MS).coerceAtLeast(0L)
                _state.update { it.copy(retryAfterMillis = remaining) }
            }
        }
    }

    override fun onCleared() {
        countdown?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TICK_MS = 250L
    }
}
