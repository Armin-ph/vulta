package com.vulta.app.ui.screens.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.repo.DecryptedItem
import com.vulta.app.ui.components.ConfirmDialog
import com.vulta.app.ui.components.EmptyState
import com.vulta.app.ui.components.GradientFab
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.SearchField
import com.vulta.app.ui.components.SheetAction
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.VaultRow
import com.vulta.app.ui.components.VultaSheet
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.screens.item.typeLabel
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * تب گاوصندوق — جستجو (با نرمال‌سازی فارسی)، فیلتر نوع، مرتب‌سازی، منوی ردیف.
 *
 * همه‌ی اقدام‌ها واقعی‌اند: ردیف → جزئیات، ویرایش → فرم، سطل → سطل با مهلت ۳۰ روز.
 */
@Composable
fun VaultScreen(
    onOpenItem: (String) -> Unit,
    onEditItem: (String) -> Unit,
    onAddItem: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: VaultListViewModel = viewModel()
    val state by vm.ui.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    var sheetItem by remember { mutableStateOf<DecryptedItem?>(null) }
    var sortSheet by remember { mutableStateOf(false) }
    var confirmTrash by remember { mutableStateOf<DecryptedItem?>(null) }
    var toast by remember { mutableStateOf<Pair<String, ToastKind>?>(null) }

    val untitledText = stringResource(R.string.vault_untitled)
    val trashedText = stringResource(R.string.vault_trashed)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        Column(modifier = Modifier.padding(horizontal = VultaSpacing.screenHorizontal)) {
            Spacer(Modifier.height(VultaSpacing.m))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.vault_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.vault_items_count, state.totalCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary
                    )
                }
                RoundIconButton(
                    icon = Icons.Rounded.Sort,
                    contentDescription = stringResource(R.string.vault_sort),
                    onClick = { sortSheet = true }
                )
                PillChip(
                    text = stringResource(R.string.vault_favorites),
                    selected = state.favoritesOnly,
                    onClick = vm::toggleFavoritesOnly,
                    leadingIcon = Icons.Rounded.Star
                )
            }

            Spacer(Modifier.height(VultaSpacing.m))

            SearchField(
                query = state.query,
                onQueryChange = vm::setQuery,
                placeholder = stringResource(R.string.vault_search)
            )

            Spacer(Modifier.height(VultaSpacing.m))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                item {
                    PillChip(
                        text = stringResource(R.string.vault_filter_all),
                        selected = state.filter.type == null,
                        onClick = { vm.setType(null) }
                    )
                }
                items(FILTER_TYPES) { type ->
                    PillChip(
                        text = typeLabel(type),
                        selected = state.filter.type == type,
                        onClick = { vm.setType(type) }
                    )
                }
            }

            Spacer(Modifier.height(VultaSpacing.m))
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }

                state.totalCount == 0 -> EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = stringResource(R.string.vault_empty_title),
                    message = stringResource(R.string.vault_empty_body),
                    actionText = stringResource(R.string.vault_empty_action),
                    onAction = onAddItem
                )

                state.items.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = stringResource(R.string.vault_no_match_title),
                    message = stringResource(R.string.vault_no_match_body)
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(
                        start = VultaSpacing.screenHorizontal,
                        end = VultaSpacing.screenHorizontal,
                        top = 0.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(VultaSpacing.xs)
                ) {
                    items(state.items, key = { it.id }) { item ->
                        VaultRow(
                            title = item.payload.title.ifBlank { untitledText },
                            subtitle = item.payload.username ?: item.payload.url,
                            type = item.type,
                            favorite = item.favorite,
                            onClick = { onOpenItem(item.id) },
                            onToggleFavorite = { vm.toggleFavorite(item) },
                            onMenu = { sheetItem = item }
                        )
                    }
                }
            }

            GradientFab(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.vault_add),
                onClick = onAddItem,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(VultaSpacing.l)
                    .padding(bottom = VultaSpacing.s)
            )

            VultaToast(
                message = toast?.first,
                kind = toast?.second ?: ToastKind.INFO,
                onDismissed = { toast = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = VultaSpacing.xxl)
            )
        }
    }

    if (sortSheet) {
        VultaSheet(
            title = stringResource(R.string.vault_sort),
            onDismiss = { sortSheet = false }
        ) {
            SheetAction(
                icon = Icons.Rounded.Sort,
                text = stringResource(R.string.vault_sort_name),
                onClick = {
                    vm.setSort(VaultSort.NAME)
                    sortSheet = false
                }
            )
            SheetAction(
                icon = Icons.Rounded.Sort,
                text = stringResource(R.string.vault_sort_newest),
                onClick = {
                    vm.setSort(VaultSort.NEWEST)
                    sortSheet = false
                }
            )
            SheetAction(
                icon = Icons.Rounded.Sort,
                text = stringResource(R.string.vault_sort_oldest),
                onClick = {
                    vm.setSort(VaultSort.OLDEST)
                    sortSheet = false
                }
            )
        }
    }

    val currentItem = sheetItem
    if (currentItem != null) {
        VultaSheet(
            title = currentItem.payload.title.ifBlank { untitledText },
            onDismiss = { sheetItem = null }
        ) {
            SheetAction(
                icon = Icons.Rounded.Edit,
                text = stringResource(R.string.vault_action_edit),
                onClick = {
                    sheetItem = null
                    onEditItem(currentItem.id)
                }
            )
            SheetAction(
                icon = Icons.Rounded.Star,
                text = if (currentItem.favorite) {
                    stringResource(R.string.vault_action_unfavorite)
                } else {
                    stringResource(R.string.vault_action_favorite)
                },
                onClick = {
                    vm.toggleFavorite(currentItem)
                    sheetItem = null
                }
            )
            SheetAction(
                icon = Icons.Rounded.DeleteOutline,
                text = stringResource(R.string.vault_action_trash),
                destructive = true,
                onClick = {
                    sheetItem = null
                    confirmTrash = currentItem
                }
            )
        }
    }

    val trashing = confirmTrash
    if (trashing != null) {
        ConfirmDialog(
            title = stringResource(R.string.vault_trash_confirm_title),
            message = stringResource(R.string.vault_trash_confirm_body),
            confirmText = stringResource(R.string.vault_action_trash),
            dismissText = stringResource(R.string.common_cancel),
            destructive = true,
            onConfirm = {
                vm.trash(trashing)
                confirmTrash = null
                toast = trashedText to ToastKind.SUCCESS
            },
            onDismiss = { confirmTrash = null }
        )
    }
}

private val FILTER_TYPES = listOf(
    ItemType.WEBSITE,
    ItemType.EMAIL,
    ItemType.SOCIAL,
    ItemType.BANKING,
    ItemType.SERVER,
    ItemType.WIFI,
    ItemType.NOTE,
    ItemType.IDENTITY
)
