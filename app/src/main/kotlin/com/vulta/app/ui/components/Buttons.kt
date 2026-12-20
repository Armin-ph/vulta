package com.vulta.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * دکمه‌ها — سه نوع طبق `docs/08` §۵.
 *
 * قواعد:
 *  • Primary = گرادیان برند + متن سفید (تنها اکشن اصلی هر صفحه).
 *  • Secondary = سطح + حاشیه (اکشن‌های موازی).
 *  • Ghost = فقط متن primary (اکشن‌های کم‌اهمیت).
 *  • حالت loading: اسپینر جای آیکون، متن می‌ماند، کلیک غیرفعال.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val colors = VultaTheme.colors
    val active = enabled && !loading
    val brush = if (active) {
        Brush.horizontalGradient(listOf(colors.gradientStart, colors.gradientEnd))
    } else {
        Brush.horizontalGradient(listOf(colors.surfaceHigh, colors.surfaceHigh))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VultaSize.primaryButtonHeight)
            .clip(RoundedCornerShape(VultaRadius.s))
            .background(brush)
            .clickable(enabled = active, onClick = onClick)
            .padding(horizontal = VultaSpacing.l),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(Modifier.width(VultaSpacing.s))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) Color.White else colors.textTertiary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(VultaSpacing.s))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = if (active) Color.White else colors.textTertiary
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    /** رنگ اختیاری آیکون — پیش‌فرض همان رنگ متن. */
    iconTint: Color? = null
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VultaSize.secondaryButtonHeight)
            .clip(RoundedCornerShape(VultaRadius.s))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(VultaRadius.s))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = VultaSpacing.l),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: if (enabled) colors.textPrimary else colors.textTertiary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(VultaSpacing.s))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) colors.textPrimary else colors.textTertiary
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(VultaRadius.s))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) colors.primary else colors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(VultaSpacing.s))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) colors.primary else colors.textTertiary
        )
    }
}

/** دکمه‌ی آیکونی گرد — برای اکشن‌های نوار بالا و ردیف‌ها. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    enabled: Boolean = true
) {
    val colors = VultaTheme.colors
    Box(
        modifier = modifier
            .size(VultaSize.touchTarget)
            .clip(RoundedCornerShape(VultaRadius.pill))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: if (enabled) colors.textSecondary else colors.textTertiary,
            modifier = Modifier.size(22.dp)
        )
    }
}
