package com.vulta.app.ui.screens.trash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.data.repo.TrashedItem
import com.vulta.app.ui.components.ConfirmDialog
import com.vulta.app.ui.components.EmptyState
import com.vulta.app.ui.components.GhostButton
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.screens.item.typeLabel
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import com.vulta.app.ui.theme.vultaSoftShadow

/**
 * سطل (`docs/08` §۷٫۱۹).
 *
 * هر ردیف می‌گوید چند روز مانده؛ حذف دائمی **همیشه** تأیید می‌گیرد (برگشت‌ناپذیر).
 */
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: TrashViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    var confirmingPurge by remember { mutableStateOf<TrashedItem?>(null) }
    var confirmingEmpty by remember { mutableStateOf(false) }

    val emptyTrashLabel = stringResource(R.string.trash_empty_action)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        VultaTopBar(
            title = stringResource(R.string.tools_trash),
            subtitle = if (state.items.isEmpty()) {
                null
            } else {
                stringResource(R.string.trash_count, state.items.size)
            },
            onBack = onBack,
            actions = {
                if (state.items.isNotEmpty()) {
                    GhostButton(
                        text = emptyTrashLabel,
                        onClick = { confirmingEmpty = true },
                        enabled = !state.busy
                    )
                }
            }
        )

        when {
            state.loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.primary)
            }

            state.items.isEmpty() -> EmptyState(
                icon = Icons.Rounded.DeleteOutline,
                title = stringResource(R.string.trash_empty_title),
                message = stringResource(R.string.trash_empty_body)
            )

            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = VultaSpacing.screenHorizontal,
                    end = VultaSpacing.screenHorizontal,
                    bottom = VultaSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(VultaSpacing.s)
            ) {
                items(state.items, key = { it.id }) { item ->
                    TrashRow(
                        item = item,
                        busy = state.busy,
                        onRestore = { vm.restore(item) },
                        onPurge = { confirmingPurge = item }
                    )
                }
            }
        }
    }

    val purging = confirmingPurge
    if (purging != null) {
        ConfirmDialog(
            title = stringResource(R.string.trash_purge_title),
            message = stringResource(R.string.trash_purge_body),
            confirmText = stringResource(R.string.trash_purge),
            dismissText = stringResource(R.string.common_cancel),
            destructive = true,
            onConfirm = {
                vm.purge(purging)
                confirmingPurge = null
            },
            onDismiss = { confirmingPurge = null }
        )
    }

    if (confirmingEmpty) {
        ConfirmDialog(
            title = stringResource(R.string.trash_empty_confirm_title),
            message = stringResource(R.string.trash_empty_confirm_body, state.items.size),
            confirmText = stringResource(R.string.trash_empty_confirm),
            dismissText = stringResource(R.string.common_cancel),
            destructive = true,
            onConfirm = {
                vm.purgeAll()
                confirmingEmpty = false
            },
            onDismiss = { confirmingEmpty = false }
        )
    }
}

@Composable
private fun TrashRow(
    item: TrashedItem,
    busy: Boolean,
    onRestore: () -> Unit,
    onPurge: () -> Unit
) {
    val colors = VultaTheme.colors
    val daysLeft = item.daysLeft()

    val shape = RoundedCornerShape(VultaRadius.m)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vultaSoftShadow(shape, elevation = 6.dp)
            .clip(shape)
            .background(colors.surface)
            .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.payload.title.ifBlank { stringResource(R.string.vault_untitled) },
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = typeLabel(item.type),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary
            )
            Text(
                text = stringResource(R.string.trash_days_left, daysLeft),
                style = MaterialTheme.typography.labelSmall,
                color = if (daysLeft <= 3) colors.coral else colors.textTertiary
            )
        }

        RoundIconButton(
            icon = Icons.Rounded.Restore,
            contentDescription = stringResource(R.string.trash_restore),
            onClick = onRestore,
            tint = colors.mint,
            enabled = !busy
        )
        RoundIconButton(
            icon = Icons.Rounded.DeleteForever,
            contentDescription = stringResource(R.string.trash_purge),
            onClick = onPurge,
            tint = colors.coral,
            enabled = !busy
        )
    }
}

