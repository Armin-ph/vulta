package com.vulta.app.ui.screens.item

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.security.DomainMatcher
import com.vulta.app.core.util.Logx
import com.vulta.app.data.repo.DecryptedItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** نتیجه‌ی بررسی لینک برای باز کردن. */
sealed interface LinkCheck {
    data class Open(val url: String, val hostDisplay: String) : LinkCheck
    data class Blocked(val scheme: String) : LinkCheck
    data class Suspicious(val url: String, val hostDisplay: String) : LinkCheck
    data object None : LinkCheck
}

data class DetailUiState(
    val loading: Boolean = true,
    val item: DecryptedItem? = null,
    val notFound: Boolean = false,
    /** کلید فیلدهایی که کاربر آشکار کرده (سرنام فیلد، نه مقدار). */
    val revealed: Set<String> = emptySet()
)

/**
 * جزئیات آیتم.
 *
 * دو مسئولیت حساس:
 *  • **آشکارسازی موقت:** هر فیلد جدا آشکار/مخفی می‌شود؛ هیچ‌چیز پیش‌فرض باز
 *    نیست و با `bind` جدید (یا خروج از صفحه) فراموش می‌شود.
 *  • **بررسی لینک:** باز کردن سایت از [DomainMatcher] می‌گذرد؛ دامنه‌ی ناسازگار یا
 *    نویسه‌های هم‌شکل ⇒ تأیید صریح کاربر.
 *
 * چرا یک `MutableStateFlow` و یک job، نه `flatMapLatest` روی دو جریان؟ چون
 * وضعیت «آشکار بودن فیلد» با هر tick دیتابیس نباید بازنویسی شود؛ جدا نگه
 * داشتنشان از همان ابتدا ساده‌تر و کم‌باگ‌تر است.
 */
class ItemDetailViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private val _linkCheck = MutableStateFlow<LinkCheck>(LinkCheck.None)
    val linkCheck: StateFlow<LinkCheck> = _linkCheck.asStateFlow()

    private var watchJob: Job? = null
    private var boundId: String? = null

    fun bind(id: String) {
        if (boundId == id) return
        boundId = id
        watchJob?.cancel()
        _state.value = DetailUiState()
        _linkCheck.value = LinkCheck.None

        watchJob = viewModelScope.launch {
            graph.vaultRepository.observeItem(id)
                .catch { error ->
                    Logx.e("detail", error::class.simpleName ?: "unknown")
                    _state.update { it.copy(loading = false, notFound = true) }
                }
                .collect { item ->
                    _state.update {
                        it.copy(loading = false, item = item, notFound = item == null)
                    }
                }
        }
    }

    fun toggleReveal(fieldKey: String) {
        _state.update { current ->
            val next = if (fieldKey in current.revealed) {
                current.revealed - fieldKey
            } else {
                current.revealed + fieldKey
            }
            current.copy(revealed = next)
        }
    }

    fun toggleFavorite() {
        val item = _state.value.item ?: return
        viewModelScope.launch {
            runCatching { graph.vaultRepository.setFavorite(item.id, !item.favorite) }
                .onFailure { Logx.e("detail_fav", it::class.simpleName ?: "unknown") }
        }
    }

    fun trash(onDone: () -> Unit) {
        val item = _state.value.item ?: return
        val vaultId = graph.vaultSession.currentVaultId()
        viewModelScope.launch {
            runCatching {
                graph.vaultRepository.trash(item.id)
                if (vaultId != null) {
                    graph.activityRepository.log(vaultId, "ITEM_TRASHED", item.id)
                }
            }.onSuccess { onDone() }
                .onFailure { Logx.e("detail_trash", it::class.simpleName ?: "unknown") }
        }
    }

    /**
     * بررسی لینک. `Suspicious` یعنی هاست نویسه‌های هم‌شکل دارد؛ UI باید تأیید
     * بگیرد. `Blocked` یعنی طرح خطرناک است و **هرگز** باز نمی‌شود.
     */
    fun checkLink(rawUrl: String?) {
        when (val target = DomainMatcher.parse(rawUrl)) {
            is DomainMatcher.Target.Empty -> _linkCheck.value = LinkCheck.None

            is DomainMatcher.Target.Blocked ->
                _linkCheck.value = LinkCheck.Blocked(target.scheme)

            is DomainMatcher.Target.Safe -> {
                val display = DomainMatcher.displayHost(target.host)
                _linkCheck.value = if (DomainMatcher.hasSuspiciousCharacters(target.host)) {
                    LinkCheck.Suspicious(target.url, display)
                } else {
                    LinkCheck.Open(target.url, display)
                }
            }
        }
    }

    fun clearLinkCheck() {
        _linkCheck.value = LinkCheck.None
    }

    /** کپی امن؛ `false` یعنی کلیپ‌بورد در دسترس نبود. */
    fun copy(text: String, label: String): Boolean {
        if (text.isEmpty()) return false
        return graph.clipboardGuard.copySensitive(label, text)
    }

    override fun onCleared() {
        watchJob?.cancel()
        super.onCleared()
    }
}
