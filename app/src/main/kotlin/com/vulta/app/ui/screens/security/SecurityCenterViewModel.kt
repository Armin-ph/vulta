package com.vulta.app.ui.screens.security

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.security.SecurityAuditor
import com.vulta.app.core.security.SecurityFinding
import com.vulta.app.core.security.SecurityIssue
import com.vulta.app.core.security.SecurityReport
import com.vulta.app.core.security.ScoreCalculator
import com.vulta.app.core.security.TotpLink
import com.vulta.app.core.security.WeakPasswordList
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.util.Logx
import com.vulta.app.data.repo.DecryptedItem
import com.vulta.app.data.repo.DecryptedTotp
import com.vulta.app.data.repo.toAuditItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** وضعیت صفحهٔ مرکز امنیت. فیلتر `null` یعنی «همه». */
data class SecurityUiState(
    val loading: Boolean = true,
    val report: SecurityReport = SecurityReport.empty(),
    val filter: SecurityIssue? = null,
    /** اندازهٔ لیست رمزهای رایج — اگر کمتر از انتظار بود، هشدار نشان می‌دهیم. */
    val weakListSize: Int = 0
) {
    val band: ScoreCalculator.Band
        get() = ScoreCalculator.band(report.score, report.evaluated)

    /** ردیف‌های قابل نمایش: بدون فیلتر فقط مشکل‌دارها، با فیلتر همان دسته. */
    val visible: List<SecurityFinding>
        get() {
            val active = filter
            return if (active == null) {
                report.findings.filter { it.issues.isNotEmpty() }
            } else {
                report.with(active)
            }
        }
}

/**
 * مرکز امنیت (`docs/08` §۷٫۱۳ و `FR-SEC-01..07`).
 *
 * مسیر کار: نشست → vaultId → (آیتم‌ها + حساب‌های TOTP + tick به‌روزرسانی) →
 * [SecurityAuditor]. تحلیل روی جریان است، پس هر تغییری در گاوصندوق نتیجه را
 * تازه می‌کند بدون اینکه کاربر دکمه بزند.
 *
 * نکتهٔ امنیتی: salt تشخیص تکرار از **DEK همین گاوصندوق** مشتق می‌شود و بلافاصله
 * پاک می‌شود؛ هیچ‌جای زنجیرهٔ ذخیره‌سازی نمی‌رود.
 */
class SecurityCenterViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    /** هر افزایش، تحلیل را دوباره اجرا می‌کند. */
    private val refreshTick = MutableStateFlow(0)

    private val local = MutableStateFlow(SecurityUiState())

    val state: StateFlow<SecurityUiState> = local

    @OptIn(ExperimentalCoroutinesApi::class)
    private val auditFlow: kotlinx.coroutines.flow.Flow<SecurityReport> = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                flowOf(SecurityReport.empty())
            } else {
                combine(
                    graph.vaultRepository.observeItems(vaultId),
                    graph.totpRepository.observe(vaultId),
                    refreshTick
                ) { items, totp, _ ->
                    AnalysisInput(items, totp, System.currentTimeMillis())
                }
                    .map { input -> buildReport(input) }
                    .catch { error ->
                        Logx.e("security_audit", error::class.simpleName ?: "unknown")
                        emit(SecurityReport.empty())
                    }
            }
        }

    init {
        // گزارش تازه وضعیت را به‌روز می‌کند ولی فیلتر انتخاب‌شدهٔ کاربر را نگه می‌دارد
        viewModelScope.launch {
            auditFlow.collect { report ->
                local.update { it.copy(loading = false, report = report) }
            }
        }
    }

    private data class AnalysisInput(
        val items: List<DecryptedItem>,
        val totp: List<DecryptedTotp>,
        val now: Long
    )

    private fun buildReport(input: AnalysisInput): SecurityReport {
        val weakList = runCatching { WeakPasswordList.load(getApplication()) }
            .getOrElse { WeakPasswordList.empty() }
        local.update { it.copy(weakListSize = weakList.size) }

        val salt = reuseSalt() ?: return SecurityReport.empty(input.now)

        return try {
            SecurityAuditor.audit(
                items = input.items.map { it.toAuditItem() },
                totpLinks = input.totp.map { TotpLink(it.itemId, it.issuer, it.accountName) },
                weakPasswords = weakList,
                reuseSalt = salt,
                now = input.now
            )
        } finally {
            SecretBytes.wipe(salt)
        }
    }

    /**
     * salt تشخیص تکرار از DEK.
     *
     * `Hkdf.derive` خودِ `ikm` را پاک نمی‌کند، پس کپی DEK را جدا پاک می‌کنیم.
     * قفل بودن → `null` (نه استثنا) تا صفحه بترکاند نشود.
     */
    private fun reuseSalt(): ByteArray? {
        val dek = runCatching { graph.vaultSession.requireDek() }.getOrNull() ?: return null
        return try {
            SecurityAuditor.saltFromDek(dek)
        } catch (error: Throwable) {
            Logx.e("security_salt", error::class.simpleName ?: "unknown")
            null
        } finally {
            SecretBytes.wipe(dek)
        }
    }

    // ------------------------------------------------------------------

    fun setFilter(issue: SecurityIssue?) = local.update { it.copy(filter = issue) }

    fun refresh() {
        local.update { it.copy(loading = true) }
        refreshTick.update { it + 1 }
    }
}
