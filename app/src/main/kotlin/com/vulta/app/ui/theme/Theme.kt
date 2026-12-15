package com.vulta.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalVultaColors = staticCompositionLocalOf { DarkVultaColors }

/**
 * دسترسی به توکن‌های اختصاصی برند: `VultaTheme.colors.primary`
 * (MaterialTheme.colorScheme فقط نقش‌های استاندارد را دارد.)
 */
@Immutable
object VultaTheme {
    val colors: VultaColors
        @Composable get() = LocalVultaColors.current
}

private fun darkScheme(c: VultaColors) = darkColorScheme(
    primary = c.primary,
    onPrimary = c.textPrimary,
    primaryContainer = c.primaryPressed,
    onPrimaryContainer = c.textPrimary,
    secondary = c.accent,
    onSecondary = c.textPrimary,
    tertiary = c.mint,
    onTertiary = c.bg,
    background = c.bg,
    onBackground = c.textPrimary,
    surface = c.surface,
    onSurface = c.textPrimary,
    surfaceVariant = c.surfaceHigh,
    onSurfaceVariant = c.textSecondary,
    surfaceTint = c.primary,
    inverseSurface = c.surfaceHigh,
    inverseOnSurface = c.textPrimary,
    error = c.coral,
    onError = c.bg,
    outline = c.border,
    outlineVariant = c.border,
    scrim = c.scrim,
    surfaceBright = c.surfaceHigh,
    surfaceDim = c.bg,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.surfaceHigh,
    surfaceContainerLow = c.bgElevated,
    surfaceContainerLowest = c.bg
)

private fun lightScheme(c: VultaColors) = lightColorScheme(
    primary = c.primary,
    onPrimary = c.textPrimary,
    primaryContainer = c.primaryPressed,
    onPrimaryContainer = c.textPrimary,
    secondary = c.accent,
    onSecondary = c.textPrimary,
    tertiary = c.mint,
    onTertiary = c.textPrimary,
    background = c.bg,
    onBackground = c.textPrimary,
    surface = c.surface,
    onSurface = c.textPrimary,
    surfaceVariant = c.surfaceHigh,
    onSurfaceVariant = c.textSecondary,
    surfaceTint = c.primary,
    inverseSurface = c.textPrimary,
    inverseOnSurface = c.surface,
    error = c.coral,
    onError = c.textPrimary,
    outline = c.border,
    outlineVariant = c.border,
    scrim = c.scrim,
    surfaceBright = c.surface,
    surfaceDim = c.surfaceHigh,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.bgElevated,
    surfaceContainerLow = c.bg,
    surfaceContainerLowest = c.bg
)

@Composable
fun VultaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkVultaColors else LightVultaColors

    CompositionLocalProvider(LocalVultaColors provides colors) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkScheme(colors) else lightScheme(colors),
            typography = VultaTypography,
            shapes = VultaShapes,
            content = content
        )
    }
}
