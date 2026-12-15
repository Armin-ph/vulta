package com.vulta.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.ui.components.QuickTile
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.ScoreGauge
import com.vulta.app.ui.components.SectionHeader
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * صفحه‌ی خانه — کارت امتیاز امنیت + کاشی‌های دسترسی سریع.
 *
 * هیچ داده‌ای اینجا رمزگشایی-محور نمایش داده نمی‌شود جز شمارش‌ها؛ خودِ لیست در
 * تب Vault است. دلیل: صفحه‌ی خانه باید ارزان باز شود.
 */
@Composable
fun HomeScreen(
    onOpenVault: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenBackup: () -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: HomeViewModel = viewModel()
    val state by vm.ui.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VultaSpacing.screenHorizontal)
    ) {
        Spacer(Modifier.height(VultaSpacing.m))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(VultaSpacing.s))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary
                )
            }
            RoundIconButton(
                icon = Icons.Rounded.Lock,
                contentDescription = stringResource(R.string.home_lock_now),
                onClick = onLockNow,
                tint = colors.textSecondary
            )
            RoundIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.tab_settings),
                onClick = onOpenSettings
            )
        }

        Spacer(Modifier.height(VultaSpacing.l))

        // کارت امتیاز امنیت
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VultaRadius.l))
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.gradientStart.copy(alpha = 0.18f),
                            colors.gradientEnd.copy(alpha = 0.14f)
                        )
                    )
                )
                .padding(VultaSpacing.l)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_score_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Spacer(Modifier.height(VultaSpacing.xs))
                    Text(
                        text = scoreLabel(state.score),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(VultaSpacing.xs))
                    Text(
                        text = stringResource(R.string.home_items_count, state.totalItems),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary
                    )
                }
            }

            Spacer(Modifier.height(VultaSpacing.s))

            ScoreGauge(score = state.score)
        }

        if (state.needsAttention > 0) {
            Spacer(Modifier.height(VultaSpacing.m))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VultaRadius.s))
                    .background(colors.amber.copy(alpha = 0.14f))
                    .padding(VultaSpacing.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = colors.amber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(VultaSpacing.s))
                Text(
                    text = stringResource(R.string.home_needs_attention, state.needsAttention),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.security_fix),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(VultaRadius.pill))
                        .background(colors.primary.copy(alpha = 0.12f))
                        .clickable(onClick = onOpenSecurity)
                        .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.xs)
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.xl))

        SectionHeader(title = stringResource(R.string.home_quick_access))

        Spacer(Modifier.height(VultaSpacing.m))

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m)) {
            QuickTile(
                icon = Icons.Rounded.Key,
                title = stringResource(R.string.home_tile_vault),
                subtitle = stringResource(R.string.home_items_count, state.totalItems),
                tint = colors.primary,
                onClick = onOpenVault,
                modifier = Modifier.weight(1f)
            )
            QuickTile(
                icon = Icons.Rounded.Sync,
                title = stringResource(R.string.home_tile_sync),
                subtitle = stringResource(R.string.home_soon),
                tint = colors.gradientEnd,
                onClick = onOpenTools,
                enabled = false,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(VultaSpacing.m))

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m)) {
            QuickTile(
                icon = Icons.Rounded.Backup,
                title = stringResource(R.string.home_tile_backup),
                subtitle = stringResource(R.string.backup_tile_sub),
                tint = colors.mint,
                onClick = onOpenBackup,
                modifier = Modifier.weight(1f)
            )
            QuickTile(
                icon = Icons.Rounded.Security,
                title = stringResource(R.string.home_tile_security),
                subtitle = if (state.score == null) {
                    stringResource(R.string.security_tile_sub)
                } else {
                    stringResource(R.string.home_score_short, state.score ?: 0)
                },
                tint = colors.amber,
                onClick = onOpenSecurity,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(VultaSpacing.m))

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m)) {
            QuickTile(
                icon = Icons.Rounded.Stars,
                title = stringResource(R.string.home_tile_tools),
                subtitle = stringResource(R.string.tools_generator),
                tint = colors.primary,
                onClick = onOpenTools,
                modifier = Modifier.weight(1f)
            )
            QuickTile(
                icon = Icons.Rounded.Pin,
                title = stringResource(R.string.home_tile_totp),
                subtitle = stringResource(R.string.tools_totp),
                tint = colors.gradientEnd,
                onClick = onOpenTools,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(VultaSpacing.xl))

        // کارت وضعیت قفل
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VultaRadius.m))
                .background(colors.surface)
                .padding(VultaSpacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = colors.mint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(VultaSpacing.s))
            Text(
                text = stringResource(R.string.home_unlocked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(VultaSpacing.xxl))
    }
}

@Composable
private fun scoreLabel(score: Int?): String = when {
    score == null -> stringResource(R.string.home_score_empty)
    score >= 90 -> stringResource(R.string.home_score_excellent)
    score >= 70 -> stringResource(R.string.home_score_good)
    score >= 40 -> stringResource(R.string.home_score_fair)
    else -> stringResource(R.string.home_score_poor)
}
