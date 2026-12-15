package com.vulta.app.ui.screens.item

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.security.PasswordGenerator
import com.vulta.app.core.util.Logx
import com.vulta.app.data.db.entity.CategoryEntity
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.model.payload.CustomField
import com.vulta.app.data.model.payload.ItemPayload
import com.vulta.app.ui.util.messageRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** نتیجه‌ی ذخیره: موفق (با شناسه) یا ناموفق (رشته‌ی خطا). */
sealed interface SaveOutcome {
    data class Saved(val itemId: String) : SaveOutcome
    data class Failed(val messageRes: Int) : SaveOutcome
}

/**
 * ویرایشگر آیتم — یک payload واحد، فیلدهای هر نوع فقط «نمایش» می‌شوند.
 *
 * تصمیم مهم: payload **آزاد** است (`docs/08` §۷٫۹)؛ تغییر نوع آیتم وسط کار
 * فیلدهای نوع قبلی را دور نمی‌ریزد، فقط دیگر نمایششان نمی‌دهد. برای همین
 * [ItemPayload] همیشه کامل نگه داشته می‌شود و فقط فیلدهای همان نوع در فرم
 * ویرایش می‌شوند.
 */
class ItemEditorViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as VultaApplication).graph

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val categories: StateFlow<List<CategoryEntity>> = graph.vaultSession.state
        .flatMapLatest { sessionState ->
            val vaultId = (sessionState as? com.vulta.app.core.session.SessionState.Unlocked)?.vaultId
            if (vaultId == null) {
                kotlinx.coroutines.flow.flowOf(emptyList<com.vulta.app.data.db.entity.CategoryEntity>())
            } else {
                graph.categoryRepository.observe(vaultId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var loadedItemId: String? = null

    /** بارگذاری برای ویرایش، یا آماده‌سازی فرم خالی برای نوع داده‌شده. */
    fun prepare(itemId: String?, initialType: ItemType, initialPassword: String? = null) {
        if (itemId == null) {
            if (loadedItemId == NO_ITEM) return
            loadedItemId = NO_ITEM
            _state.value = EditorState(
                type = initialType,
                // رمز پیش‌پر فقط برای آیتم جدید و فقط یک‌بار؛ در وضعیت ذخیره نمی‌شود
                payload = if (initialPassword.isNullOrEmpty()) {
                    ItemPayload()
                } else {
                    ItemPayload(password = initialPassword)
                },
                loaded = true
            )
            return
        }
        if (loadedItemId == itemId) return
        loadedItemId = itemId

        viewModelScope.launch {
            val item = runCatching { graph.vaultRepository.getById(itemId) }.getOrNull()
            if (item == null) {
                _state.update { it.copy(loaded = true, notFound = true) }
                return@launch
            }
            _state.value = EditorState(
                itemId = item.id,
                type = item.type,
                originalType = item.type,
                payload = item.payload,
                categoryId = item.categoryId,
                tagNames = item.tags.map { it.name },
                favorite = item.favorite,
                loaded = true,
                dirty = false
            )
        }
    }

    // ------------------------------------------------------------------
    // تغییر فیلدها
    // ------------------------------------------------------------------

    private fun edit(block: (ItemPayload) -> ItemPayload) {
        _state.update { it.copy(payload = block(it.payload), dirty = true, errorRes = null) }
    }

    fun setTitle(value: String) = edit { it.copy(title = value) }
    fun setUsername(value: String) = edit { it.copy(username = value.ifEmpty { null }) }
    fun setPassword(value: String) = edit { it.copy(password = value.ifEmpty { null }) }
    fun setUrl(value: String) = edit { it.copy(url = value.ifEmpty { null }) }
    fun setEmail(value: String) = edit { it.copy(email = value.ifEmpty { null }) }
    fun setPhone(value: String) = edit { it.copy(phone = value.ifEmpty { null }) }
    fun setNotes(value: String) = edit { it.copy(notes = value.ifEmpty { null }) }

    fun setField(update: (ItemPayload) -> ItemPayload) = edit(update)

    fun setType(type: ItemType) {
        _state.update { it.copy(type = type, dirty = true) }
    }

    fun setCategory(categoryId: String?) {
        _state.update { it.copy(categoryId = categoryId, dirty = true) }
    }

    fun setTags(raw: String) {
        val names = raw.split(',', '،')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_TAGS)
        _state.update { it.copy(tagNames = names, dirty = true) }
    }

    fun toggleFavorite() = _state.update { it.copy(favorite = !it.favorite, dirty = true) }

    fun addCustomField() {
        _state.update {
            it.copy(
                payload = it.payload.copy(
                    customFields = it.payload.customFields + CustomField(label = "", value = "")
                ),
                dirty = true
            )
        }
    }

    fun updateCustomField(index: Int, label: String? = null, value: String? = null, sensitive: Boolean? = null) {
        _state.update { state ->
            val fields = state.payload.customFields.toMutableList()
            val current = fields.getOrNull(index) ?: return@update state
            fields[index] = current.copy(
                label = label ?: current.label,
                value = value ?: current.value,
                sensitive = sensitive ?: current.sensitive
            )
            state.copy(payload = state.payload.copy(customFields = fields), dirty = true)
        }
    }

    fun removeCustomField(index: Int) {
        _state.update { state ->
            val fields = state.payload.customFields.toMutableList()
            if (index !in fields.indices) return@update state
            fields.removeAt(index)
            state.copy(payload = state.payload.copy(customFields = fields), dirty = true)
        }
    }

    /** تولید رمز و گذاشتن در فیلد — همان مقدار داخل فرم قابل ویرایش می‌ماند. */
    fun generatePassword() {
        val generated = PasswordGenerator.generate(length = 20)
        edit { it.copy(password = generated) }
    }

    fun clearError() = _state.update { it.copy(errorRes = null) }

    // ------------------------------------------------------------------
    // ذخیره
    // ------------------------------------------------------------------

    fun save(onSaved: (SaveOutcome) -> Unit) {
        val snapshot = _state.value
        if (!snapshot.canSave || snapshot.saving) return

        _state.update { it.copy(saving = true, errorRes = null) }

        viewModelScope.launch {
            val result = runCatching {
                val vaultId = graph.vaultSession.currentVaultId()
                    ?: error("locked")
                val payload = snapshot.payload.copy(
                    title = snapshot.payload.title.trim(),
                    customFields = snapshot.payload.customFields
                        .filter { it.label.isNotBlank() || it.value.isNotBlank() }
                )

                val existingId = snapshot.itemId
                if (existingId == null) {
                    graph.vaultRepository.createItem(
                        vaultId = vaultId,
                        type = snapshot.type,
                        payload = payload,
                        categoryId = snapshot.categoryId,
                        tagNames = snapshot.tagNames,
                        favorite = snapshot.favorite
                    )
                } else {
                    graph.vaultRepository.updateItem(
                        itemId = existingId,
                        payload = payload,
                        categoryId = snapshot.categoryId,
                        tagNames = snapshot.tagNames,
                        favorite = snapshot.favorite
                    )
                    existingId
                }
            }

            result.onSuccess { itemId ->
                _state.update { it.copy(saving = false, dirty = false) }
                onSaved(SaveOutcome.Saved(itemId))
            }.onFailure { error ->
                Logx.e("item_save", error::class.simpleName ?: "unknown")
                val res = (error as? com.vulta.app.core.VaultError)?.messageRes
                    ?: com.vulta.app.R.string.err_crypto
                _state.update { it.copy(saving = false, errorRes = res) }
                onSaved(SaveOutcome.Failed(res))
            }
        }
    }

    private companion object {
        const val NO_ITEM = "-"
        const val MAX_TAGS = 12
    }
}

data class EditorState(
    val itemId: String? = null,
    val type: ItemType = ItemType.WEBSITE,
    /** نوع اصلی هنگام بارگذاری — برای هشدار «تغییر نوع». */
    val originalType: ItemType? = null,
    val payload: ItemPayload = ItemPayload(),
    val categoryId: String? = null,
    val tagNames: List<String> = emptyList(),
    val favorite: Boolean = false,
    val loaded: Boolean = false,
    val notFound: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val errorRes: Int? = null
) {
    val isNew: Boolean get() = itemId == null
    val canSave: Boolean get() = loaded && !notFound && payload.title.isNotBlank()

    /** کاربر وسط کار نوع را عوض کرده؟ (فیلدهای قبلی حفظ می‌شوند، فقط پنهان) */
    val typeChangedHint: Boolean get() = originalType != null && originalType != type
}
