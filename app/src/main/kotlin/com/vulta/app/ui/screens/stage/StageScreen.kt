package com.vulta.app.ui.screens.stage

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vulta.app.BuildConfig
import com.vulta.app.R
import com.vulta.app.data.prefs.AppLanguage
import com.vulta.app.data.prefs.AppSettings
import com.vulta.app.data.prefs.ThemeMode
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * صفحه موقت مرحله ۰.
 *
 * هدفش این است که اسکلت پروژه روی دستگاه «دیده شود»: توکن‌های رنگ، تایپوگرافی
 * فارسی، گرادیان برند، و دو کنترل واقعی (تم و زبان) که روی DataStore ذخیره می‌شوند.
 * در فاز ۵ جای این صفحه را Dashboard می‌گیرد.
 */
@Composable
fun StageScreen(
    settings: AppSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.bg, colors.bgElevated, colors.bg)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VultaSpacing.screenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(VultaSpacing.xxxl))

            BrandMark()

            Spacer(Modifier.height(VultaSpacing.l))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(VultaSpacing.xs))
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(Modifier.height(VultaSpacing.xxl))

            StageCard()

            Spacer(Modifier.height(VultaSpacing.l))

            SettingsCard(
                settings = settings,
                onThemeChange = onThemeChange,
                onLanguageChange = onLanguageChange
            )

            Spacer(Modifier.height(VultaSpacing.l))

            NextStepsCard()

            Spacer(Modifier.height(VultaSpacing.xxl))

            Text(
                text = stringResource(R.string.stage_footer, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(VultaSpacing.xxl))
        }
    }
}

@Composable
private fun BrandMark() {
    val colors = VultaTheme.colors

    Box(
        modifier = Modifier
            .size(VultaSize.logo)
            .clip(RoundedCornerShape(VultaRadius.xl))
            .background(
                Brush.linearGradient(listOf(colors.gradientStart, colors.gradientEnd))
            )
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(26.dp))
        ) {
            Image(
                painter = painterResource(R.drawable.ic_brand),
                contentDescription = stringResource(R.string.cd_app_logo),
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun StageCard() {
    val colors = VultaTheme.colors

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.l))
            .background(
                Brush.linearGradient(listOf(colors.gradientStart, colors.gradientEnd))
            )
            .padding(VultaSpacing.xl)
    ) {
        Column {
            Text(
                text = stringResource(R.string.stage_badge),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary.copy(alpha = 0.75f),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.textPrimary.copy(alpha = 0.16f))
                    .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.xs)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            Text(
                text = stringResource(R.string.stage_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(VultaSpacing.s))
            Text(
                text = stringResource(R.string.stage_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun SettingsCard(
    settings: AppSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit
) {
    val colors = VultaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.m))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(VultaRadius.m))
            .padding(VultaSpacing.l)
    ) {
        Text(
            text = stringResource(R.string.stage_theme),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textTertiary
        )
        Spacer(Modifier.height(VultaSpacing.s))
        SegmentRow(
            options = listOf(
                ThemeMode.SYSTEM to stringResource(R.string.stage_theme_system),
                ThemeMode.DARK to stringResource(R.string.stage_theme_dark),
                ThemeMode.LIGHT to stringResource(R.string.stage_theme_light)
            ),
            selected = settings.themeMode,
            onSelect = onThemeChange
        )

        Spacer(Modifier.height(VultaSpacing.l))

        Text(
            text = stringResource(R.string.stage_language),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textTertiary
        )
        Spacer(Modifier.height(VultaSpacing.s))
        SegmentRow(
            options = listOf(
                AppLanguage.SYSTEM to stringResource(R.string.stage_language_system),
                AppLanguage.FA to stringResource(R.string.stage_language_fa),
                AppLanguage.EN to stringResource(R.string.stage_language_en)
            ),
            selected = settings.language,
            onSelect = onLanguageChange
        )
    }
}

@Composable
private fun <T> SegmentRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val colors = VultaTheme.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(VultaSize.secondaryButtonHeight)
                    .clip(RoundedCornerShape(VultaRadius.s))
                    .then(
                        if (isSelected) {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    listOf(colors.gradientStart, colors.gradientEnd)
                                )
                            )
                        } else {
                            Modifier.background(colors.surfaceSunken)
                        }
                    )
                    .clickable(enabled = !isSelected) { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NextStepsCard() {
    val colors = VultaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.m))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(VultaRadius.m))
            .padding(VultaSpacing.l)
    ) {
        Text(
            text = stringResource(R.string.stage_next_title),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(VultaSpacing.m))

        listOf(
            R.string.stage_next_1,
            R.string.stage_next_2,
            R.string.stage_next_3,
            R.string.stage_next_4
        ).forEachIndexed { index, textRes ->
            if (index > 0) Spacer(Modifier.height(VultaSpacing.m))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                )
                Spacer(Modifier.size(VultaSpacing.m))
                Text(
                    text = stringResource(textRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}
