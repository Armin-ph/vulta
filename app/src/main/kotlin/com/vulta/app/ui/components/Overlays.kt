@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vulta.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.delay

/** شیت پایین با دسته‌گیر و شعاع بالا. */
@Composable
fun VultaSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val colors = VultaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = VultaRadius.xl, topEnd = VultaRadius.xl),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = VultaSpacing.m, bottom = VultaSpacing.s)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(VultaRadius.pill))
                    .background(colors.border)
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = VultaSpacing.l)
                .padding(bottom = VultaSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(VultaSpacing.s)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(VultaSpacing.xs))
            content()
        }
    }
}

/** یک ردیف داخل شیت/منو. */
@Composable
fun SheetAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false
) {
    val colors = VultaTheme.colors
    val tint = if (destructive) colors.coral else colors.textPrimary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(VultaRadius.s))
            .clickable(onClick = onClick)
            .padding(horizontal = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(VultaSpacing.m))
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

/**
 * دیالوگ تأیید — دکمه‌ی خطر coral، بقیه خنثی.
 * برای عملیات برگشت‌ناپذیر (حذف دائمی، پاک‌سازی) استفاده شود.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String,
    destructive: Boolean = false
) {
    val colors = VultaTheme.colors

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(text = title, color = colors.textPrimary) },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    color = if (destructive) colors.coral else colors.primary
                )
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(text = dismissText, color = colors.textSecondary)
            }
        }
    )
}

/** حالت خالی: دایره‌ی گرادیانی + عنوان + توضیح + دکمه. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = VultaTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = VultaSpacing.xl, vertical = VultaSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.gradientStart.copy(alpha = 0.20f),
                            colors.gradientEnd.copy(alpha = 0.20f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(Modifier.height(VultaSpacing.l))

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(VultaSpacing.xs))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(VultaSpacing.l))
            PrimaryButton(
                text = actionText,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(0.7f)
            )
        }
    }
}

enum class ToastKind { SUCCESS, ERROR, INFO }

/**
 * توست شناور pill.
 *
 * `message == null` یعنی مخفی. خودش پس از [durationMillis] پاک می‌شود تا هر
 * صفحه مجبور نباشد تایمر نگه دارد.
 */
@Composable
fun VultaToast(
    message: String?,
    kind: ToastKind,
    modifier: Modifier = Modifier,
    durationMillis: Long = 2_200L,
    onDismissed: () -> Unit = {}
) {
    val colors = VultaTheme.colors
    var visible by remember(message) { mutableStateOf(message != null) }

    LaunchedEffect(message) {
        if (message != null) {
            visible = true
            delay(durationMillis)
            visible = false
            onDismissed()
        }
    }

    if (!visible || message == null) return

    val tint = when (kind) {
        ToastKind.SUCCESS -> colors.mint
        ToastKind.ERROR -> colors.coral
        ToastKind.INFO -> colors.primary
    }
    val icon = when (kind) {
        ToastKind.SUCCESS -> Icons.Rounded.CheckCircle
        ToastKind.ERROR -> Icons.Rounded.ErrorOutline
        ToastKind.INFO -> Icons.Rounded.Info
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(VultaRadius.pill))
            .background(colors.surfaceHigh)
            .border(1.dp, colors.border, RoundedCornerShape(VultaRadius.pill))
            .padding(horizontal = VultaSpacing.l, vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(VultaSpacing.s))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
    }
}
