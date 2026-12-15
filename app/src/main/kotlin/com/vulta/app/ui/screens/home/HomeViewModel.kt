package com.vulta.app.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.security.SecurityAuditor
import com.vulta.app.core.security.SecurityIssue
import com.vulta.app.core.security.SecurityReport
import com.vulta.app.core.security.TotpLink
import com.vulta.app.core.security.WeakPasswordList
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.util.Logx
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.repo.DecryptedItem
import com.vulta.app.data.repo.DecryptedTotp
import com.vulta.app.data.repo.toAuditItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * داده‌ی صفحه اصلی.
 *
 * `vaultId` از نشست می‌آید و ممکن است خالی باشد (مثلاً بلافاصله بعد از قفل) —
 * پس همه‌ی جریان‌ها با `flatMapLatest` روی آن ساخته می‌شوند، نه یک‌بار در init.
 */
data class HomeUiState(
    val loading: Boolean = true,
    val totalItems: Int = 0,
    val weakCount: Int = 0,
    val reusedCount: Int = 0,
    val oldCount: Int = 0,
    val score: Int? = null,
    val byType: Map<ItemType, Int> = emptyMap()
) {
    val needsAttention: Int get() = weakCount + reusedCount + oldCount
}

/**
 * صفحهٔ خانه — ارزان باز می‌شود، ولی عددهایش ساختگی نیست.
 *
 * **تغییر فاز ۷:** شمارش‌ها و امتیاز قبلاً یک نسخهٔ سادهٔ محلی بودند (طول < ۱۰ =
 * ضعیف، ۳۶۵ روز = قدیمی). حالا همان [SecurityAuditor] و [ScoreCalculator] را
 * صدا می‌زند که مرکز امنیت استفاده می‌کند؛ در غیر این صورت خانه «۴۰ رمز ضعیف»
 * می‌گفت و مرکز امنیت «۱۲» — و کاربر حق داشت به هیچ‌کدام اعتماد نکند.
 *
 * `score` فقط وقتی `null` است که هیچ آیتم رمزدار نباشد؛ UI آن را «—» نشان
 * می‌دهد، نه صفر گمراه‌کننده.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    @OptIn(ExperimentalCoroutinesApi::class)
    val ui: StateFlow<HomeUiState> = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                flowOf(HomeUiState(loading = false))
            } else {
                combine(
                    graph.vaultRepository.observeItems(vaultId),
                    graph.vaultRepository.countsByType(vaultId),
                    graph.totpRepository.observe(vaultId)
                ) { items, counts, totp -> Triple(items, counts, totp) }
                    .map { bundle -> toState(bundle.first, bundle.second, bundle.third) }
                    .catch { error ->
                        // خطای رمزگشایی نباید صفحه را بترکاند؛ فقط لاگ و حالت خالی
                        Logx.e("home", error::class.simpleName ?: "unknown")
                        emit(HomeUiState(loading = false))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun toState(
        items: List<DecryptedItem>,
        counts: List<com.vulta.app.data.db.dao.TypeCountRow>,
        totp: List<DecryptedTotp>
    ): HomeUiState {
        val report = audit(items, totp)

        return HomeUiState(
            loading = false,
            totalItems = items.size,
            weakCount = report.count(SecurityIssue.WEAK),
            reusedCount = report.count(SecurityIssue.REUSED),
            oldCount = report.count(SecurityIssue.OLD),
            score = if (report.evaluated == 0) null else report.score,
            byType = counts.associate { ItemType.fromName(it.type) to it.count }
        )
    }

    /** تحلیل با همان قاعده‌های مرکز امنیت؛ خطا → گزارش خالی (نه کرش). */
    private fun audit(items: List<DecryptedItem>, totp: List<DecryptedTotp>): SecurityReport {
        val now = System.currentTimeMillis()
        val dek = runCatching { graph.vaultSession.requireDek() }.getOrNull()
            ?: return SecurityReport.empty(now)

        val salt = try {
            SecurityAuditor.saltFromDek(dek)
        } catch (error: Throwable) {
            Logx.e("home_salt", error::class.simpleName ?: "unknown")
            return SecurityReport.empty(now)
        } finally {
            SecretBytes.wipe(dek)
        }

        val weakList = runCatching { WeakPasswordList.load(getApplication()) }
            .getOrElse { WeakPasswordList.empty() }

        return try {
            SecurityAuditor.audit(
                items = items.map { it.toAuditItem() },
                totpLinks = totp.map { TotpLink(it.itemId, it.issuer, it.accountName) },
                weakPasswords = weakList,
                reuseSalt = salt,
                now = now
            )
        } finally {
            SecretBytes.wipe(salt)
        }
    }
}
