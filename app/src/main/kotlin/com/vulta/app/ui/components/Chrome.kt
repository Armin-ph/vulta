package com.vulta.app.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * نوار بالا — بازگشت + عنوان وسط + اکشن‌ها.
 *
 * در RTL، `ArrowBack` خودش آینه می‌شود (AutoMirrored)؛ چیدمان با
 * `LocalLayoutDirection` سازگار است چون از Row معمولی استفاده می‌شود، نه
 * AbsoluteAlignment — پس «شروع» و «پایان» خودکار جابه‌جا می‌شوند.
 */
@Composable
fun VultaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable (() -> Unit)? = null
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                onClick = onBack
            )
        } else {
            Spacer(Modifier.width(VultaSpacing.s))
        }

        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (actions != null) {
            actions()
        } else {
            Spacer(Modifier.width(VultaSpacing.s))
        }
    }
}

/** یک تب نوار پایین. */
data class BottomTab(
    val route: TabRoute,
    val label: String,
    val icon: ImageVector,
    val activeIcon: ImageVector
)

/** چهار تب تثبیت‌شده‌ی `docs/08` §۶٫۱. */
enum class TabRoute { HOME, VAULT, TOOLS, SETTINGS }

/**
 * نوار پایین با pill فعال.
 *
 * نکته‌ی RTL: ترتیب تب‌ها با Row معمولی می‌آید، پس در فارسی «خانه» سمت راست
 * است — همان چیزی که سند §۱۰ می‌خواهد. هیچ offset مطلقی استفاده نمی‌شود.
 */
@Composable
fun VultaBottomBar(
    tabs: List<BottomTab>,
    current: TabRoute,
    onSelect: (TabRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VultaSize.bottomBar)
            .background(colors.bgElevated)
            .padding(horizontal = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == current
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(VultaRadius.m))
                    .clickable { onSelect(tab.route) }
                    .padding(vertical = VultaSpacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(VultaRadius.pill))
                        .background(
                            if (selected) {
                                Brush.horizontalGradient(
                                    listOf(colors.gradientStart, colors.gradientEnd)
                                )
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .padding(horizontal = VultaSpacing.m, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = if (selected) tab.activeIcon else tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) Color.White else colors.textTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) colors.textPrimary else colors.textTertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

/** نوار «قفل شد» — روی محتوا، وقتی نشست در پس‌زمینه بسته شده. */
@Composable
fun LockedBanner(
    text: String,
    actionText: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.s))
            .background(colors.amber.copy(alpha = 0.14f))
            .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = colors.amber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(VultaSpacing.s))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        GhostButton(text = actionText, onClick = onAction)
    }
}

/** دکمه‌ی شناور گرادیانی — با drawCircle، بدون Surface/shadow. */
@Composable
fun GradientFab(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors

    Box(
        modifier = modifier
            .size(60.dp)
            .clip(RoundedCornerShape(VultaRadius.pill))
            .background(Brush.linearGradient(listOf(colors.gradientStart, colors.gradientEnd)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}
