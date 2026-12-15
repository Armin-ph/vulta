package com.vulta.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * توکن‌های رنگ Vulta.
 *
 * هیچ‌جای پروژه رنگ ثابت (`Color(0xFF…)`) نوشته نمی‌شود؛ فقط از این توکن‌ها
 * یا `MaterialTheme.colorScheme` استفاده می‌شود.
 * مرجع: docs/08-UIUX-Design-Spec.md بخش ۲
 */
@Immutable
data class VultaColors(
    val isDark: Boolean,

    // سطوح
    val bg: Color,
    val bgElevated: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceSunken: Color,
    val border: Color,

    // برند
    val primary: Color,
    val primaryPressed: Color,
    val accent: Color,
    val gradientStart: Color,
    val gradientEnd: Color,

    // وضعیت
    val mint: Color,
    val mintDeep: Color,
    val amber: Color,
    val coral: Color,

    // متن
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,

    // متفرقه
    val star: Color,
    val scrim: Color
)

val DarkVultaColors = VultaColors(
    isDark = true,
    bg = Color(0xFF080B1A),
    bgElevated = Color(0xFF0C1128),
    surface = Color(0xFF111633),
    surfaceHigh = Color(0xFF171E3F),
    surfaceSunken = Color(0xFF0A0E22),
    border = Color(0x732A3358),
    primary = Color(0xFF2F6BFF),
    primaryPressed = Color(0xFF2456D6),
    accent = Color(0xFF7C5CFF),
    gradientStart = Color(0xFF2F6BFF),
    gradientEnd = Color(0xFF7C5CFF),
    mint = Color(0xFF34D399),
    mintDeep = Color(0xFF0E9F76),
    amber = Color(0xFFFBBF24),
    coral = Color(0xFFF87171),
    textPrimary = Color(0xFFF4F7FF),
    textSecondary = Color(0xFF99A3C7),
    textTertiary = Color(0xFF66709B),
    star = Color(0xFFFFD166),
    scrim = Color(0x99000000)
)

val LightVultaColors = VultaColors(
    isDark = false,
    bg = Color(0xFFF4F6FC),
    bgElevated = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEEF1FA),
    surfaceSunken = Color(0xFFE8ECF7),
    border = Color(0xFFDDE3F2),
    primary = Color(0xFF2458E6),
    primaryPressed = Color(0xFF1B47C4),
    accent = Color(0xFF6D4AFF),
    gradientStart = Color(0xFF2458E6),
    gradientEnd = Color(0xFF6D4AFF),
    mint = Color(0xFF0EA47A),
    mintDeep = Color(0xFF0B8A66),
    amber = Color(0xFFC27400),
    coral = Color(0xFFDC2626),
    textPrimary = Color(0xFF0F1533),
    textSecondary = Color(0xFF5B6789),
    textTertiary = Color(0xFF8892B0),
    star = Color(0xFFE0A100),
    scrim = Color(0x66000000)
)
