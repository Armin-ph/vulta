package com.vulta.app.ui.screens.vault

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.util.Logx
import com.vulta.app.core.util.PersianText
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.model.payload.SortKey
import com.vulta.app.data.repo.DecryptedItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** فیلتر نوع آیتم؛ `null` = همه. */
data class VaultFilter(val type: ItemType? = null)

/** ترتیب لیست. */
enum class VaultSort { NAME, NEWEST, OLDEST }

data class VaultUiState(
    val loading: Boolean = true,
    val query: String = "",
    val filter: VaultFilter = VaultFilter(),
    val sort: VaultSort = VaultSort.NAME,
    val items: List<DecryptedItem> = emptyList(),
    val totalCount: Int = 0,
    val favoritesOnly: Boolean = false
)

/**
 * لیست گاوصندوق.
 *
 * جستجو در حافظه انجام می‌شود، نه در SQL: عنوان‌ها رمزنگاری‌شده‌اند و `docs/03`
 * صریح گفته جستجو در RAM. تطبیق با [PersianText] انجام می‌شود تا «ي/ك» عربی،
 * نیم‌فاصله، اعراب و ارقام فارسی هم پیدا شوند (معیار پذیرش فاز ۵).
 */
class VaultListViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(VaultFilter())
    private val favoritesOnly = MutableStateFlow(false)
    private val sort = MutableStateFlow(VaultSort.NAME)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val items: StateFlow<List<DecryptedItem>?> = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                flowOf(null)
            } else {
                graph.vaultRepository.observeItems(vaultId)
                    .catch { error ->
                        Logx.e("vault", error::class.simpleName ?: "unknown")
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ui: StateFlow<VaultUiState> = combine(
        items,
        query,
        filter,
        favoritesOnly,
        sort
    ) { all, q, f, favOnly, order ->
        if (all == null) {
            return@combine VaultUiState(
                loading = true,
                query = q,
                filter = f,
                sort = order,
                favoritesOnly = favOnly
            )
        }

        val byType = f.type?.let { filterByType(all, it) } ?: all
        val byFav = if (favOnly) byType.filter { it.favorite } else byType

        val needle = q.trim()
        val filtered = if (needle.isEmpty()) {
            byFav
        } else {
            byFav.filter { item ->
                PersianText.contains(item.payload.title, needle) ||
                    PersianText.contains(item.payload.username, needle) ||
                    PersianText.contains(item.payload.url, needle) ||
                    PersianText.contains(item.payload.email, needle)
            }
        }

        val sorted = when (order) {
            VaultSort.NAME -> filtered.sortedBy { SortKey.of(it.payload.title) }
            VaultSort.NEWEST -> filtered.sortedByDescending { it.updatedAt }
            VaultSort.OLDEST -> filtered.sortedBy { it.updatedAt }
        }

        VaultUiState(
            loading = false,
            query = q,
            filter = f,
            sort = order,
            items = sorted,
            totalCount = all.size,
            favoritesOnly = favOnly
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultUiState())

    fun setQuery(value: String) = query.update { value }

    fun setType(type: ItemType?) = filter.update { VaultFilter(type) }

    fun setSort(order: VaultSort) = sort.update { order }

    fun toggleFavoritesOnly() = favoritesOnly.update { !it }

    fun toggleFavorite(item: DecryptedItem) {
        val vaultId = graph.vaultSession.currentVaultId() ?: return
        viewModelScope.launch {
            runCatching {
                graph.vaultRepository.setFavorite(item.id, !item.favorite)
                graph.activityRepository.log(
                    vaultId = vaultId,
                    event = if (item.favorite) "ITEM_UNFAVORITED" else "ITEM_FAVORITED",
                    itemId = item.id
                )
            }.onFailure { error ->
                Logx.e("vault", error::class.simpleName ?: "unknown")
            }
        }
    }

    fun trash(item: DecryptedItem) {
        val vaultId = graph.vaultSession.currentVaultId() ?: return
        viewModelScope.launch {
            runCatching {
                graph.vaultRepository.trash(item.id)
                graph.activityRepository.log(vaultId, "ITEM_TRASHED", item.id)
            }.onFailure { error ->
                Logx.e("vault", error::class.simpleName ?: "unknown")
            }
        }
    }

    /** دسته‌بندی برخی انواع در یک فیلتر (مثلاً «سرور و SSH»). */
    private fun filterByType(items: List<DecryptedItem>, type: ItemType): List<DecryptedItem> =
        when (type) {
            ItemType.SSH_FTP -> items.filter {
                it.type == ItemType.SSH_FTP || it.type == ItemType.SERVER
            }

            else -> items.filter { it.type == type }
        }
}
