package com.vulta.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import com.vulta.app.ui.theme.vultaSoftShadow

/** آواتار گرد — حرف اول عنوان روی گرادیان. */
@Composable
fun LetterAvatar(
    letter: String,
    brush: Brush,
    modifier: Modifier = Modifier,
    size: Int = 44
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(brush),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter.take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
    }
}

/** براش آواتار بر اساس نوع آیتیتم — هر گروه رنگ خودش را دارد. */
@Composable
fun avatarBrush(type: com.vulta.app.data.model.ItemType): Brush {
    val colors = VultaTheme.colors
    return when (type) {
        com.vulta.app.data.model.ItemType.WEBSITE,
        com.vulta.app.data.model.ItemType.SOCIAL -> Brush.linearGradient(
            listOf(colors.gradientStart, colors.gradientEnd)
        )

        com.vulta.app.data.model.ItemType.BANKING,
        com.vulta.app.data.model.ItemType.LICENSE -> Brush.linearGradient(
            listOf(colors.amber, colors.gradientEnd)
        )

        com.vulta.app.data.model.ItemType.IDENTITY,
        com.vulta.app.data.model.ItemType.EMAIL -> Brush.linearGradient(
            listOf(colors.mint, colors.mintDeep)
        )

        com.vulta.app.data.model.ItemType.NOTE -> Brush.linearGradient(
            listOf(colors.primary, colors.mintDeep)
        )

        com.vulta.app.data.model.ItemType.SERVER,
        com.vulta.app.data.model.ItemType.SSH_FTP -> Brush.linearGradient(
            listOf(colors.mintDeep, colors.gradientStart)
        )

        com.vulta.app.data.model.ItemType.WIFI,
        com.vulta.app.data.model.ItemType.API_KEY,
        com.vulta.app.data.model.ItemType.CUSTOM -> Brush.linearGradient(
            listOf(colors.gradientStart, colors.mint)
        )
    }
}

/**
 * ردیف آیتم گاوصندوق.
 * حالت‌ها: normal / selected / trashed — از طریق [trashed] و [selected].
 */
@Composable
fun VaultRow(
    title: String,
    subtitle: String?,
    type: com.vulta.app.data.model.ItemType,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    trashed: Boolean = false
) {
    val colors = VultaTheme.colors
    val shape = RoundedCornerShape(VultaRadius.m)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VultaSize.listRow)
            .vultaSoftShadow(shape, elevation = 6.dp)
            .clip(shape)
            .background(
                when {
                    selected -> colors.primary.copy(alpha = 0.10f)
                    trashed -> colors.surfaceSunken
                    else -> colors.surface
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = VultaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LetterAvatar(letter = title, brush = avatarBrush(type))

        Spacer(Modifier.width(VultaSpacing.m))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (trashed) colors.textSecondary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        androidx.compose.material3.IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = if (favorite) colors.star else colors.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }

        androidx.compose.material3.IconButton(onClick = onMenu) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * ردیف فیلد در جزئیات/ویرایش: آیکون + برچسب + مقدار + کپی (+ چشم برای رمز).
 */
@Composable
fun FieldRow(
    icon: ImageVector,
    label: String,
    value: String,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    onToggleReveal: (() -> Unit)? = null,
    monospace: Boolean = false,
    emptyText: String? = null
) {
    val colors = VultaTheme.colors
    val display = if (value.isEmpty()) (emptyText ?: "—") else if (masked) "•".repeat(10) else value

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VultaSize.listRow + 8.dp)
            .padding(horizontal = VultaSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(VultaSpacing.m))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = display,
                style = if (monospace) {
                    MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = if (value.isEmpty()) colors.textTertiary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (onToggleReveal != null) {
            androidx.compose.material3.IconButton(onClick = onToggleReveal) {
                Icon(
                    imageVector = if (masked) {
                        Icons.Rounded.Visibility
                    } else {
                        Icons.Rounded.VisibilityOff
                    },
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        androidx.compose.material3.IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
