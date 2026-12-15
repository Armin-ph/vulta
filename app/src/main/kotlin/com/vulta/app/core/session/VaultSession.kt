package com.vulta.app.core.session

import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.util.Logx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * نشست باز بودن گاوصندوق.
 *
 * این تنها جایی در برنامه است که DEK به‌صورت خام (در حافظه) نگه‌داری می‌شود.
 * قواعد:
 *  • DEK هرگز در `SavedStateHandle`، فایل یا DataStore نوشته نمی‌شود.
 *  • `lock()` کل بافر را صفر می‌کند.
 *  • دسترسی به DEK فقط `internal` است تا از لایه‌ی UI قابل خواندن نباشد.
 */
class VaultSession {

    private val monitor = Any()
    private var dek: ByteArray? = null
    private var vaultId: String? = null

    private val _state = MutableStateFlow<SessionState>(SessionState.Locked)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    val isUnlocked: Boolean
        get() = _state.value is SessionState.Unlocked

    fun unlock(vaultId: String, dek: ByteArray) {
        require(dek.size == SecretBytes.KEY_SIZE) { "invalid DEK length" }
        synchronized(monitor) {
            this.dek?.let { SecretBytes.wipe(it) }
            this.dek = dek.copyOf()
            this.vaultId = vaultId
        }
        _state.value = SessionState.Unlocked(vaultId = vaultId, unlockedAt = System.currentTimeMillis())
        Logx.d("session_unlocked")
    }

    fun lock() {
        synchronized(monitor) {
            SecretBytes.wipe(dek)
            dek = null
        }
        _state.value = SessionState.Locked
        Logx.d("session_locked")
    }

    /** شناسه‌ی گاوصندوق باز (یا null). */
    fun currentVaultId(): String? = synchronized(monitor) { vaultId }

    /**
     * کلید داده برای عملیات رمزنگاری.
     *
     * @throws VaultError.Locked اگر نشست قفل باشد.
     */
    internal fun requireDek(): ByteArray =
        synchronized(monitor) { dek?.copyOf() } ?: throw VaultError.Locked()
}

sealed interface SessionState {
    data object Locked : SessionState
    data object Unlocking : SessionState
    data class Unlocked(val vaultId: String, val unlockedAt: Long) : SessionState
    data object Locking : SessionState
}
