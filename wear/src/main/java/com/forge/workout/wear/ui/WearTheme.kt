package com.forge.workout.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

@Immutable
data class WearPalette(
    val background: Color = Color(0xFF000000),
    val surface: Color = Color(0xFF1A1A1A),
    val surfaceElevated: Color = Color(0xFF252525),
    val border: Color = Color(0xFF333333),
    val inkPrimary: Color = Color(0xFFF5F4F0),
    val inkSecondary: Color = Color(0xFFA6A39C),
    val accent: Color,
    val onAccent: Color,
    val accentTint: Color,
    val onAccentTint: Color,
    val success: Color = Color(0xFF34D399),
    val onSuccess: Color = Color(0xFF042419),
    val successTint: Color = Color(0xFF0D2E23),
)

fun wearPaletteFor(themeColorName: String): WearPalette = when (themeColorName.uppercase()) {
    "COBALT" -> WearPalette(
        accent = Color(0xFF3B82F6),
        onAccent = Color(0xFFFFFFFF),
        accentTint = Color(0xFF162338),
        onAccentTint = Color(0xFF93C5FD),
    )
    "CYAN" -> WearPalette(
        accent = Color(0xFF06B6D4),
        onAccent = Color(0xFF041D24),
        accentTint = Color(0xFF0D2B33),
        onAccentTint = Color(0xFF67E8F9),
    )
    "VIOLET" -> WearPalette(
        accent = Color(0xFFA855F7),
        onAccent = Color(0xFFFFFFFF),
        accentTint = Color(0xFF2C1642),
        onAccentTint = Color(0xFFD8B4FE),
    )
    "ROSE" -> WearPalette(
        accent = Color(0xFFF43F5E),
        onAccent = Color(0xFFFFFFFF),
        accentTint = Color(0xFF3A121D),
        onAccentTint = Color(0xFFFDA4AF),
    )
    else -> WearPalette( // VIBRANT default
        accent = Color(0xFFFB923C),
        onAccent = Color(0xFF1C0C02),
        accentTint = Color(0xFF351D0E),
        onAccentTint = Color(0xFFFDBA74),
    )
}

val LocalWearPalette = staticCompositionLocalOf { wearPaletteFor("VIBRANT") }

@Composable
fun ForgeWearTheme(
    themeColorName: String,
    content: @Composable () -> Unit,
) {
    val palette = remember(themeColorName) { wearPaletteFor(themeColorName) }
    val colorScheme = remember(palette) {
        ColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentTint,
            onPrimaryContainer = palette.onAccentTint,
            secondary = palette.surfaceElevated,
            onSecondary = palette.inkPrimary,
            background = palette.background,
            onBackground = palette.inkPrimary,
            surfaceContainer = palette.surface,
            onSurface = palette.inkPrimary,
            onSurfaceVariant = palette.inkSecondary,
        )
    }
    CompositionLocalProvider(LocalWearPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
