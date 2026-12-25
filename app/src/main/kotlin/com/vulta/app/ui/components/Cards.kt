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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import com.vulta.app.ui.theme.vultaSoftShadow

/** کارت پایه‌ی سطح — تنها شکل مجاز کارت در پروژه. */
@Composable
fun VultaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val colors = VultaTheme.colors
    val shape = RoundedCornerShape(VultaRadius.m)
    val base = modifier
        .fillMaxWidth()
        .vultaSoftShadow(shape, elevation = 10.dp)
        .clip(shape)
        .background(colors.surface)
        .border(1.dp, colors.border, shape)

    Column(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base
    ) {
        content()
    }
}

/**
 * کارت ۲ ستونه‌ی صفحه اصلی — آیکون در دایره‌ی رنگ‌ملایم، عنوان، زیرعنوان.
 * `enabled=false` یعنی «به‌زودی» (فاز بعد) — با رنگ خنثی، نه مخفی.
 * `showChevron` فلش انتهای کارت را اضافه می‌کند (AutoMirrored → در RTL خودش
 * به چپ آینه می‌شود).
 */
@Composable
fun QuickTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showChevron: Boolean = false
) {
    val colors = VultaTheme.colors
    val shape = RoundedCornerShape(VultaRadius.m)

    Row(
        modifier = modifier
            .vultaSoftShadow(shape, elevation = 8.dp)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(VultaSpacing.l),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(VultaSpacing.s)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (enabled) tint.copy(alpha = 0.16f) else colors.surfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) tint else colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) colors.textPrimary else colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (showChevron) {
            Spacer(Modifier.size(VultaSpacing.s))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (enabled) colors.textTertiary else colors.textTertiary.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** عنوان بخش + اکشن «همه» در سمت مقابل. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 18.dp)
                .clip(RoundedCornerShape(VultaRadius.pill))
                .background(Brush.verticalGradient(listOf(colors.gradientStart, colors.gradientEnd)))
        )
        Spacer(Modifier.size(VultaSpacing.s))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (actionText != null && onAction != null) {
            GhostButton(text = actionText, onClick = onAction)
        }
    }
}

/** شدت یک پیام هشدار — رنگ جعبه را تعیین می‌کند. */
enum class NoticeSeverity { INFO, WARNING, CRITICAL }

/**
 * جعبهٔ پیام رنگی برای هشدارها — جای متن ساده‌ی رنگی.
 * پس‌زمینه و قاب با همان رنگ شدت (زرد هشدار، قرمز بحرانی، آبی اطلاع).
 */
@Composable
fun NoticeBox(
    text: String,
    severity: NoticeSeverity,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val colors = VultaTheme.colors
    val tint = when (severity) {
        NoticeSeverity.INFO -> colors.primary
        NoticeSeverity.WARNING -> colors.amber
        NoticeSeverity.CRITICAL -> colors.coral
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.m))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(VultaRadius.m))
            .padding(VultaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon ?: when (severity) {
                NoticeSeverity.INFO -> Icons.Rounded.Info
                NoticeSeverity.WARNING -> Icons.Rounded.WarningAmber
                NoticeSeverity.CRITICAL -> Icons.Rounded.Error
            },
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(VultaSpacing.s))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (severity == NoticeSeverity.INFO) colors.textSecondary else tint
        )
    }
}

/** ردیف اطلاعات ساده (برچسب/مقدار) برای جزئیات و تنظیمات. */
@Composable
fun InfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    /** برچسب کم‌رنگ کنار عنوان — مثلاً «(بزودی)» برای قابلیت‌های غیرفعال. */
    titleTag: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.s))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = VultaSpacing.m, horizontal = VultaSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.size(VultaSpacing.m))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    // fill = false: اگر جا کم آمد، عنوان بشکند نه اینکه تگ را به
                    // ستون چند حرفی له کند (باگ نمایش عمودی «(Soon)» در انگلیسی).
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (titleTag != null) {
                    Text(
                        text = titleTag,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        trailing?.invoke()
    }
}
