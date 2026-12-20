package com.nelovime.alternativesky.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.kyant.backdrop.backdrops.LayerBackdrop

val LocalSkyPalette = staticCompositionLocalOf { DeepPurpleDarkPalette }
val LocalGlassOpacity = staticCompositionLocalOf { 0.50f }
val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }
val LocalNeonAccentsEnabled = staticCompositionLocalOf { false }
val LocalSkyBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }
val LocalIsTablet = staticCompositionLocalOf { false }
val LocalNewYearMode = staticCompositionLocalOf { false }

@Composable
fun AlternativeSkyTheme(
    darkTheme: Boolean = true,
    useDynamicColors: Boolean = false,
    liquidGlassEnabled: Boolean = true,
    neonAccentsEnabled: Boolean = false,
    glassOpacity: Float = 0.50f,
    isTablet: Boolean = false,
    newYearMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val basePalette = if (darkTheme) DeepPurpleDarkPalette else SoftLavenderLightPalette

    val dynamicScheme = if (useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    // Material You harmonizes UI controls & subtle glass tint with wallpaper without
    // turning the sky canvas brownish-grey or ruining contrast on maps.
    val palette = if (dynamicScheme != null) {
        val accentTone = dynamicScheme.primary
        val accentDeep = lerp(dynamicScheme.primary, dynamicScheme.tertiary, 0.35f)
        basePalette.copy(
            canvasSecondary = lerp(basePalette.canvasSecondary, dynamicScheme.surfaceContainerHigh, 0.24f),
            glassSurface = lerp(basePalette.glassSurface, dynamicScheme.surfaceContainerHighest, 0.26f),
            glassSurfaceStrong = lerp(basePalette.glassSurfaceStrong, dynamicScheme.surfaceContainerHighest, 0.34f),
            glassBorder = lerp(basePalette.glassBorder, accentTone, 0.72f),
            accent = accentTone,
            accentStrong = if (darkTheme) lerp(accentTone, Color.White, 0.08f) else accentDeep,
            accentSoft = lerp(basePalette.accentSoft, dynamicScheme.primaryContainer, 0.45f),
            neonViolet = accentTone,
            neonCyan = dynamicScheme.tertiary
        )
    } else {
        basePalette
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.canvas,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentStrong,
            secondaryContainer = palette.accentSoft,
            background = palette.canvas,
            surface = palette.glassSurface,
            surfaceContainer = palette.canvasSecondary,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.statusCritical
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentStrong,
            secondaryContainer = palette.accentSoft,
            background = palette.canvas,
            surface = palette.glassSurface,
            surfaceContainer = palette.canvasSecondary,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            error = palette.statusCritical
        )
    }

    CompositionLocalProvider(
        LocalSkyPalette provides palette,
        LocalGlassOpacity provides glassOpacity.coerceIn(0.20f, 0.90f),
        LocalLiquidGlassEnabled provides liquidGlassEnabled,
        LocalNeonAccentsEnabled provides neonAccentsEnabled,
        LocalIsTablet provides isTablet,
        LocalNewYearMode provides newYearMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AlternativeSkyTypography,
            content = content
        )
    }
}
