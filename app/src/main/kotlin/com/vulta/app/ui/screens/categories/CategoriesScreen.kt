package com.vulta.app.ui.screens.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.data.db.entity.CategoryEntity
import com.vulta.app.ui.components.ConfirmDialog
import com.vulta.app.ui.components.GhostButton
import com.vulta.app.ui.components.VultaTextField
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import com.vulta.app.ui.theme.vultaSoftShadow

/**
 * دسته‌بندی‌ها (`docs/08` §۷٫۱۰) — شبکه‌ی کارت‌ها + ساخت دسته‌ی جدید.
 *
 * دسته‌های سیستمی نشان «قفل» می‌گیرند و حذفشان ممکن نیست (VM هم رد می‌کند؛
 * UI فقط توضیح می‌دهد).
 */
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: CategoriesViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        VultaTopBar(
            title = stringResource(R.string.tools_categories),
            onBack = onBack,
            actions = {
                GhostButton(
                    text = stringResource(R.string.categories_new),
                    onClick = { showCreate = true }
                )
            }
        )

        if (state.errorRes != null) {
            Text(
                text = stringResource(state.errorRes!!),
                color = colors.coral,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = VultaSpacing.screenHorizontal)
            )
            Spacer(Modifier.height(VultaSpacing.s))
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = VultaSpacing.screenHorizontal,
                end = VultaSpacing.screenHorizontal,
                bottom = VultaSpacing.xxl
            ),
            horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m),
            verticalArrangement = Arrangement.spacedBy(VultaSpacing.m),
            modifier = Modifier.fillMaxSize()
        ) {
            items(state.categories, key = { it.id }) { category ->
                CategoryCard(
                    category = category,
                    count = state.counts[category.id] ?: 0,
                    onClick = { editing = category },
                    onDelete = { deleting = category }
                )
            }
        }
    }

    if (showCreate) {
        CategoryDialog(
            title = stringResource(R.string.categories_new),
            initialName = "",
            initialColor = PALETTE.first(),
            onDismiss = { showCreate = false },
            onConfirm = { name, color ->
                vm.create(name, color, "category")
                showCreate = false
            }
        )
    }

    val editingCategory = editing
    if (editingCategory != null) {
        CategoryDialog(
            title = stringResource(R.string.categories_rename),
            initialName = editingCategory.name,
            initialColor = editingCategory.colorHex,
            onDismiss = { editing = null },
            onConfirm = { name, color ->
                vm.rename(editingCategory.id, name)
                vm.clearError()
                editing = null
            }
        )
    }

    val deletingCategory = deleting
    if (deletingCategory != null) {
        ConfirmDialog(
            title = stringResource(R.string.categories_delete_title),
            message = stringResource(R.string.categories_delete_body, deletingCategory.name),
            confirmText = stringResource(R.string.categories_delete),
            dismissText = stringResource(R.string.common_cancel),
            destructive = true,
            onConfirm = {
                vm.delete(deletingCategory)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun CategoryCard(
    category: CategoryEntity,
    count: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = VultaTheme.colors
    val dot = remember(category.colorHex) {
        runCatching { android.graphics.Color.parseColor(category.colorHex) }
            .map { Color(it) }
            .getOrDefault(Color.Gray)
    }

    val shape = RoundedCornerShape(VultaRadius.m)
    Column(
        modifier = Modifier
            .vultaSoftShadow(shape, elevation = 8.dp)
            .clip(shape)
            .background(colors.surface)
            .clickable(onClick = onClick)
            .padding(VultaSpacing.m)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(dot.copy(alpha = 0.85f), colors.gradientEnd.copy(alpha = 0.85f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Rounded.Category,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.size(VultaSpacing.s))
            if (!category.isSystem) {
                androidx.compose.material3.IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = colors.coral,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(VultaSpacing.m))

        Text(
            text = category.name,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1
        )
        Text(
            text = stringResource(R.string.vault_items_count, count),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary
        )
    }
}

@Composable
private fun CategoryDialog(
    title: String,
    initialName: String,
    initialColor: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, color: String) -> Unit
) {
    val colors = VultaTheme.colors
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(text = title, color = colors.textPrimary) },
        text = {
            Column {
                VultaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.categories_name)
                )
                Spacer(Modifier.height(VultaSpacing.m))
                Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    PALETTE.take(6).forEach { hex ->
                        val selected = hex == color
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    runCatching { Color(android.graphics.Color.parseColor(hex)) }
                                        .getOrDefault(colors.primary)
                                )
                                .clickable { color = hex }
                                .padding(if (selected) 3.dp else 0.dp)
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.35f))
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), color) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.common_save), color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

private val PALETTE = listOf(
    "#2E7BFF", "#7C5CFF", "#00A98F", "#E86A6A", "#D99A2B", "#3BAA7A",
    "#9468C9", "#2B8FD9"
)

