package com.vulta.app.ui.screens.home

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.ui.components.CryptoWalletSheet
import com.vulta.app.ui.components.DONITO_URL
import com.vulta.app.ui.components.QuickTile
import com.vulta.app.ui.components.ScoreGaugeHero
import com.vulta.app.ui.components.SectionHeader
import com.vulta.app.ui.components.SupportBanner
import com.vulta.app.ui.components.UpcomingFeature
import com.vulta.app.ui.components.openExternal
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import com.vulta.app.ui.theme.vultaSoftShadow

/**
 * صفحه‌ی خانه — بازطراحی مدرن: کارت Hero امتیاز امنیت، بنر هشدار، دسترسی سریع
 * شش‌کارته و بنر حمایت.
 *
 * هیچ داده‌ای اینجا رمزگشایی-محور نمایش داده نمی‌شود جز شمارش‌ها؛ خودِ لیست در
 * تب Vault است. دلیل: صفحه‌ی خانه باید ارزان باز شود. امتیاز/تعدادها از
 * [HomeViewModel] می‌آیند — همان SecurityAuditor مرکز امنیت، نه عدد محلی.
 */
@Composable
fun HomeScreen(
    onOpenVault: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAuthenticator: () -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: HomeViewModel = viewModel()
    val state by vm.ui.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors
    val context = LocalContext.current
    var showWalletSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VultaSpacing.screenHorizontal)
    ) {
        Spacer(Modifier.height(VultaSpacing.m))

        HomeHeader(
            onLockNow = onLockNow,
            onOpenSettings = onOpenSettings
        )

        Spacer(Modifier.height(VultaSpacing.l))

        ScoreHeroCard(
            score = state.score,
            statusLabel = scoreLabel(state.score),
            itemsText = stringResource(R.string.home_items_count, state.totalItems),
            onOpen = onOpenSecurity
        )

        Spacer(Modifier.height(VultaSpacing.m))

        AttentionBanner(
            count = state.needsAttention,
            onFix = onOpenSecurity
        )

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
                showChevron = true,
                modifier = Modifier.weight(1f)
            )
            UpcomingFeature(modifier = Modifier.weight(1f)) {
                QuickTile(
                    icon = Icons.Rounded.Sync,
                    title = stringResource(R.string.home_tile_sync),
                    subtitle = stringResource(R.string.home_soon),
                    tint = colors.gradientEnd,
                    onClick = onOpenTools,
                    enabled = false,
                    showChevron = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.m))

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m)) {
            QuickTile(
                icon = Icons.Rounded.Backup,
                title = stringResource(R.string.home_tile_backup),
                subtitle = stringResource(R.string.backup_tile_sub),
                tint = colors.mint,
                onClick = onOpenBackup,
                showChevron = true,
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
                showChevron = true,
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
                showChevron = true,
                modifier = Modifier.weight(1f)
            )
            QuickTile(
                icon = Icons.Rounded.Pin,
                title = stringResource(R.string.home_tile_totp),
                subtitle = stringResource(R.string.tools_totp),
                tint = colors.gradientEnd,
                onClick = onOpenAuthenticator,
                showChevron = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(VultaSpacing.l))

        SupportBanner(
            onRial = { openExternal(context, DONITO_URL) },
            onCrypto = { showWalletSheet = true }
        )

        Spacer(Modifier.height(VultaSpacing.m))

        // کارت وضعیت قفل
        val lockShape = RoundedCornerShape(VultaRadius.m)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .vultaSoftShadow(lockShape, elevation = 8.dp)
                .clip(lockShape)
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

    if (showWalletSheet) {
        CryptoWalletSheet(
            onDismiss = { showWalletSheet = false },
            onCopied = {
                showWalletSheet = false
                Toast.makeText(context, R.string.support_wallet_copied, Toast.LENGTH_SHORT).show()
            }
        )
    }
}

/** سربرگ: لوگوی شفاف اپ (سپر+قفل) + نام/زیرعنوان + قفل و تنظیمات در دایره‌های سفید. */
@Composable
private fun HomeHeader(
    onLockNow: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = VultaTheme.colors

    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.ic_logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(52.dp)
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
        HeaderCircleButton(
            icon = Icons.Rounded.Lock,
            contentDescription = stringResource(R.string.home_lock_now),
            onClick = onLockNow,
            tint = colors.textSecondary
        )
        Spacer(Modifier.width(VultaSpacing.s))
        HeaderCircleButton(
            icon = Icons.Rounded.Settings,
            contentDescription = stringResource(R.string.tab_settings),
            onClick = onOpenSettings,
            tint = colors.textSecondary
        )
    }
}

/** دکمه‌ی آیکونی دایره‌ای سربرگ — دایره با clip/background، نه Surface/shadow. */
@Composable
private fun HeaderCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color
) {
    val colors = VultaTheme.colors
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(colors.bgElevated)
            .border(1.dp, colors.border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * کارت Hero امتیاز امنیت — گرادیان برند، متن سفید، گیج نیم‌دایره‌ای واقعی
 * ([ScoreGaugeHero]) و فلش ورود به مرکز امنیت. کل کارت لمس‌پذیر است.
 */
@Composable
private fun ScoreHeroCard(
    score: Int?,
    statusLabel: String,
    itemsText: String,
    onOpen: () -> Unit
) {
    val colors = VultaTheme.colors
    val heroShape = RoundedCornerShape(VultaRadius.l)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .vultaSoftShadow(heroShape, elevation = 16.dp)
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    listOf(colors.gradientStart, colors.gradientEnd)
                )
            )
            .clickable(onClick = onOpen)
            .padding(VultaSpacing.l)
    ) {
        // نشان آبی تزئینی — پشت محتوا، کم‌رنگ
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.12f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(110.dp)
        )

        Column {
            Text(
                text = stringResource(R.string.home_score_title),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(VultaSpacing.xs))
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Spacer(Modifier.height(VultaSpacing.xs))
            Text(
                text = itemsText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(VultaSpacing.s))
            ScoreGaugeHero(score = score)
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * بنر هشدار امنیتی — با موردِ نیازمند توجه: پس‌زمینه کهربایی + دکمهٔ «اصلاح».
 * بدون مورد: حالت مثبت سبز، بدون دکمه. تعداد از داده‌ی واقعی می‌آید.
 */
@Composable
private fun AttentionBanner(
    count: Int,
    onFix: () -> Unit
) {
    val colors = VultaTheme.colors
    val alert = count > 0
    val accent = if (alert) colors.amber else colors.mint
    val bannerShape = RoundedCornerShape(VultaRadius.m)
    // پس‌زمینه‌ی مات (رنگ ترکیبی با bg) تا سایه‌ی پشتش از داخل کارت دیده نشود
    // — با پس‌زمینه‌ی نیمه‌شفاف، سایه از پشت و به‌صورت یک نوار روشن/تیره وسط کارت پیدا می‌شد.
    val bannerBg = lerp(colors.bg, accent, 0.16f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .vultaSoftShadow(bannerShape, elevation = 8.dp)
            .clip(bannerShape)
            .background(bannerBg)
            .border(1.dp, accent.copy(alpha = 0.35f), bannerShape)
            .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (alert) Icons.Rounded.Bolt else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(VultaSpacing.s))
        Text(
            text = if (alert) {
                stringResource(R.string.home_needs_attention, count)
            } else {
                stringResource(R.string.home_all_clear)
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        if (alert) {
            Text(
                text = stringResource(R.string.security_fix),
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(VultaRadius.pill))
                    .background(colors.primary.copy(alpha = 0.14f))
                    .clickable(onClick = onFix)
                    .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.xs)
            )
        }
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
