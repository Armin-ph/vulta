package com.vulta.app.ui.screens.tools.totp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.R
import com.vulta.app.VultaApplication
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.totp.OtpAuthUri
import com.vulta.app.core.totp.TotpEngine
import com.vulta.app.core.util.Logx
import com.vulta.app.data.repo.DecryptedTotp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** یک ردیف احرازگر — کد همین حالا محاسبه شده است. */
data class AuthenticatorRow(
    val id: String,
    val issuer: String,
    val accountName: String,
    /** با فاصله‌ی خوانایی، مثلاً «482 913». */
    val displayCode: String,
    /** بدون فاصله — همان چیزی که کپی/تایپ می‌شود. */
    val rawCode: String,
    val remaining: Int,
    val period: Int
)

data class AuthenticatorUiState(
    val loading: Boolean = true,
    val rows: List<AuthenticatorRow> = emptyList(),
    val busy: Boolean = false,
    /** خطای پایدار صفحه (رشته‌ی ترجمه). */
    val errorRes: Int? = null
)

/**
 * احرازگر TOTP (`docs/08` §۷٫۱۲).
 *
 * نکات طراحی:
 *  • **tick یک‌ثانیه‌ای** فقط تا وقتی ViewModel زنده است (یعنی صفحه روی پشته)
 *    اجرا می‌شود؛ با بازگشت، تایمر هم متوقف می‌شود.
 *  • کد در هر tick برای همهٔ حساب‌ها از نو محاسبه می‌شود (HMAC ارزان است و
 *    کش‌کردن کدِ مبتنی بر زمان فقط منبع باگ است).
 *  • رازها هرگز لاگ نمی‌شوند؛ خطاها فقط نوعشان ثبت می‌شود.
 */
class AuthenticatorViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(AuthenticatorUiState())
    val state: StateFlow<AuthenticatorUiState> = _state.asStateFlow()

    /** ساعتِ درونی صفحه — هر ثانیه یک بار. */
    private val ticker: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val accounts: Flow<List<DecryptedTotp>> = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                flowOf(emptyList())
            } else {
                graph.totpRepository.observe(vaultId)
                    .catch { error ->
                        Logx.e("totp_list", error::class.simpleName ?: "unknown")
                        emit(emptyList())
                    }
            }
        }

    init {
        viewModelScope.launch {
            combine(accounts, ticker) { list, now ->
                list.map { account -> toRow(account, now) }
            }.collect { rows ->
                _state.update { it.copy(loading = false, rows = rows) }
            }
        }
    }

    private fun toRow(account: DecryptedTotp, now: Long): AuthenticatorRow {
        val config = TotpEngine.Config(
            digits = account.digits,
            period = account.period,
            algorithm = TotpEngine.Algorithm.fromName(account.algorithm)
        )
        val raw = runCatching {
            TotpEngine.code(account.secretBase32, now, config)
        }.getOrElse {
            Logx.e("totp_code", it::class.simpleName ?: "unknown")
            ""
        }
        return AuthenticatorRow(
            id = account.id,
            issuer = account.issuer,
            accountName = account.accountName,
            displayCode = if (raw.isEmpty()) "———" else TotpEngine.formatForDisplay(raw),
            rawCode = raw,
            remaining = TotpEngine.remainingSeconds(now, account.period),
            period = account.period
        )
    }

    // ------------------------------------------------------------------
    // افزودن
    // ------------------------------------------------------------------

    /** افزودن دستی. `secretInput` می‌تواند فاصله/خط‌تیره داشته باشد. */
    fun addManual(
        issuer: String,
        accountName: String,
        secretInput: String,
        digits: Int = TotpEngine.DEFAULT_DIGITS,
        period: Int = TotpEngine.DEFAULT_PERIOD,
        algorithm: TotpEngine.Algorithm = TotpEngine.Algorithm.SHA1,
        onDone: (Boolean) -> Unit
    ) {
        val secret = OtpAuthUri.normalizeSecret(secretInput)
        if (secret == null) {
            _state.update { it.copy(errorRes = R.string.totp_error_secret) }
            onDone(false)
            return
        }
        if (issuer.isBlank() && accountName.isBlank()) {
            _state.update { it.copy(errorRes = R.string.totp_error_name) }
            onDone(false)
            return
        }
        save(
            issuer = issuer.trim().ifEmpty { accountName.trim() },
            accountName = accountName.trim().ifEmpty { issuer.trim() },
            secret = secret,
            digits = digits,
            period = period,
            algorithm = algorithm,
            onDone = onDone
        )
    }

    /** افزودن از نتیجه‌ی اسکن QR (یا متن otpauth که کاربر پیست کرده). */
    fun addFromUri(raw: String, onDone: (Boolean) -> Unit) {
        when (val parsed = OtpAuthUri.parse(raw)) {
            is OtpAuthUri.Result.Ok -> {
                val data = parsed.parsed
                save(
                    issuer = data.issuer,
                    accountName = data.accountName,
                    secret = data.secretBase32,
                    digits = data.digits,
                    period = data.period,
                    algorithm = data.algorithm,
                    onDone = onDone
                )
            }

            is OtpAuthUri.Result.Invalid -> {
                val res = when (parsed.reason) {
                    OtpAuthUri.Reason.UNSUPPORTED_TYPE -> R.string.totp_error_type
                    OtpAuthUri.Reason.MISSING_SECRET -> R.string.totp_error_secret
                    OtpAuthUri.Reason.BAD_SECRET -> R.string.totp_error_secret
                    OtpAuthUri.Reason.MISSING_LABEL -> R.string.totp_error_name
                    OtpAuthUri.Reason.NOT_OTPAUTH -> R.string.totp_error_qr
                }
                _state.update { it.copy(errorRes = res) }
                onDone(false)
            }
        }
    }

    private fun save(
        issuer: String,
        accountName: String,
        secret: String,
        digits: Int,
        period: Int,
        algorithm: TotpEngine.Algorithm,
        onDone: (Boolean) -> Unit
    ) {
        val vaultId = graph.vaultSession.currentVaultId()
        if (vaultId == null) {
            _state.update { it.copy(errorRes = R.string.err_locked) }
            onDone(false)
            return
        }
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            runCatching {
                graph.totpRepository.save(
                    vaultId = vaultId,
                    itemId = null,
                    issuer = issuer,
                    accountName = accountName,
                    secretBase32 = secret,
                    digits = digits.coerceIn(4, 10),
                    period = period.coerceIn(10, 120),
                    algorithm = algorithm.name
                )
            }.onSuccess {
                _state.update { it.copy(busy = false) }
                onDone(true)
            }.onFailure { error ->
                Logx.e("totp_save", error::class.simpleName ?: "unknown")
                _state.update { it.copy(busy = false, errorRes = R.string.err_crypto) }
                onDone(false)
            }
        }
    }

    // ------------------------------------------------------------------
    // حذف و کپی
    // ------------------------------------------------------------------

    fun delete(id: String) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { graph.totpRepository.delete(id) }
                .onSuccess { _state.update { it.copy(busy = false) } }
                .onFailure { error ->
                    Logx.e("totp_delete", error::class.simpleName ?: "unknown")
                    _state.update { it.copy(busy = false, errorRes = R.string.err_crypto) }
                }
        }
    }

    /** کپی کد — با همان پاک‌سازی ۳۰ ثانیه‌ای. */
    fun copyCode(row: AuthenticatorRow): Boolean {
        if (row.rawCode.isEmpty()) return false
        return graph.clipboardGuard.copySensitive("otp", row.rawCode)
    }

    fun clearError() = _state.update { it.copy(errorRes = null) }
}
