package com.vulta.app.ui.screens.trash

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.util.Logx
import com.vulta.app.data.repo.TrashedItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrashUiState(
    val loading: Boolean = true,
    val items: List<TrashedItem> = emptyList(),
    val busy: Boolean = false
)

/**
 * سطل — بازگردانی، حذف دائمی، خالی‌کردن.
 *
 * قاعده‌ی زمان: هر آیتم `purgeAfter` دارد (۳۰ روز از حذف). `purgeDue` در
 * پاک‌سازی خودکار پس‌زمینه هم صدا زده می‌شود (فاز ۱۱)؛ اینجا فقط دستی.
 */
class TrashViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(TrashUiState())
    val state: StateFlow<TrashUiState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val source = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                flowOf(emptyList<TrashedItem>())
            } else {
                graph.vaultRepository.observeTrashed(vaultId)
                    .catch { error ->
                        Logx.e("trash", error::class.simpleName ?: "unknown")
                        emit(emptyList())
                    }
                    .map { it }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            source.collect { items ->
                _state.update { it.copy(loading = false, items = items) }
            }
        }
    }

    fun restore(item: TrashedItem) {
        _state.update { it.copy(busy = true) }
        val vaultId = graph.vaultSession.currentVaultId()
        viewModelScope.launch {
            runCatching {
                graph.vaultRepository.restore(item.id)
                if (vaultId != null) graph.activityRepository.log(vaultId, "ITEM_RESTORED", item.id)
            }.onSuccess {
                _state.update { it.copy(busy = false) }
            }.onFailure { error ->
                Logx.e("trash_restore", error::class.simpleName ?: "unknown")
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun purge(item: TrashedItem) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { graph.vaultRepository.purge(item.id) }
                .onSuccess { _state.update { it.copy(busy = false) } }
                .onFailure { error ->
                    Logx.e("trash_purge", error::class.simpleName ?: "unknown")
                    _state.update { it.copy(busy = false) }
                }
        }
    }

    fun purgeAll() {
        val current = _state.value.items
        if (current.isEmpty()) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            current.forEach { item ->
                runCatching { graph.vaultRepository.purge(item.id) }
                    .onFailure { Logx.e("trash_purge_all", it::class.simpleName ?: "unknown") }
            }
            _state.update { it.copy(busy = false) }
        }
    }
}
