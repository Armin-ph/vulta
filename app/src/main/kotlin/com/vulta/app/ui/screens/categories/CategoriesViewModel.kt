package com.vulta.app.ui.screens.categories

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.util.Logx
import com.vulta.app.data.db.entity.CategoryEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoriesUiState(
    val loading: Boolean = true,
    val categories: List<CategoryEntity> = emptyList(),
    /** تعداد آیتم‌های هر دسته (فقط زنده‌ها). */
    val counts: Map<String, Int> = emptyMap(),
    val busy: Boolean = false,
    val errorRes: Int? = null
)

/**
 * دسته‌بندی‌ها — شبکه + ساخت/تغییرنام/حذف.
 *
 * دسته‌های سیستمی (`isSystem`) قابل حذف نیستند (بذر اولیه‌ی گاوصندوق‌اند؛
 * حذفشان آیتم‌های دسته‌بندی‌شده را بی‌صاحب می‌کند بدون اینکه چیزی بپرسد).
 */
class CategoriesViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(CategoriesUiState())
    val state: StateFlow<CategoriesUiState> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val source = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                flowOf(emptyList<CategoryEntity>() to emptyMap<String, Int>())
            } else {
                combine(
                    graph.categoryRepository.observe(vaultId),
                    graph.vaultRepository.observeItems(vaultId)
                ) { categories, items ->
                    val counts = items.groupingBy { it.categoryId ?: "" }.eachCount()
                    categories to counts
                }
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList<CategoryEntity>() to emptyMap()
        )

    init {
        viewModelScope.launch {
            source.collect { (categories, counts) ->
                _state.update {
                    it.copy(loading = false, categories = categories, counts = counts)
                }
            }
        }
    }

    fun create(name: String, colorHex: String, iconKey: String) {
        val vaultId = graph.vaultSession.currentVaultId() ?: return
        val clean = name.trim()
        if (clean.isEmpty()) return

        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            runCatching {
                graph.categoryRepository.create(vaultId, clean, colorHex, iconKey)
                graph.activityRepository.log(vaultId, "CATEGORY_CREATED")
            }.onSuccess {
                _state.update { it.copy(busy = false) }
            }.onFailure { error ->
                Logx.e("category_create", error::class.simpleName ?: "unknown")
                _state.update { it.copy(busy = false, errorRes = com.vulta.app.R.string.err_storage) }
            }
        }
    }

    fun rename(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            runCatching { graph.categoryRepository.rename(id, clean) }
                .onSuccess { _state.update { it.copy(busy = false) } }
                .onFailure { error ->
                    Logx.e("category_rename", error::class.simpleName ?: "unknown")
                    _state.update {
                        it.copy(busy = false, errorRes = com.vulta.app.R.string.err_storage)
                    }
                }
        }
    }

    fun delete(category: CategoryEntity) {
        if (category.isSystem) {
            _state.update { it.copy(errorRes = com.vulta.app.R.string.categories_system_locked) }
            return
        }
        _state.update { it.copy(busy = true, errorRes = null) }
        viewModelScope.launch {
            runCatching { graph.categoryRepository.delete(category.id) }
                .onSuccess { _state.update { it.copy(busy = false) } }
                .onFailure { error ->
                    Logx.e("category_delete", error::class.simpleName ?: "unknown")
                    _state.update {
                        it.copy(busy = false, errorRes = com.vulta.app.R.string.err_storage)
                    }
                }
        }
    }

    fun clearError() = _state.update { it.copy(errorRes = null) }
}
