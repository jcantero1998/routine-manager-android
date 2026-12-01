package com.forge.workout.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.forge.workout.domain.model.ThemeColor

// Warm Monolith — Light Palette (Warm Paper & Ink, Kinetic Cobalt Accent)
val LightCanvas = Color(0xFFFAF9F7)
val LightSurfaceSubtle = Color(0xFFF1EFEA)
val LightSurfaceSheet = Color(0xFFFFFFFF)
val LightHairline = Color(0xFFE6E3DC)
val LightCardBorder = Color(0xFFE6E3DC)
val LightInkPrimary = Color(0xFF161615)
val LightInkSecondary = Color(0xFF6E6C66)
val LightInkMuted = Color(0xFF9C9991)
val LightAccent = Color(0xFF2563EB)
val LightOnAccent = Color(0xFFFFFFFF)
val LightAccentTint = Color(0xFFEAF1FF)
val LightOnAccentTint = Color(0xFF1D4ED8)
val LightDestructive = Color(0xFFDC2626)
val LightDestructiveTint = Color(0xFFFEE2E2)
val LightSuccess = Color(0xFF047857)
val LightSuccessTint = Color(0xFFECFDF5)

// Warm Monolith — Dark Palette (Matte Charcoal & Chalk, Luminous Cobalt Accent)
val DarkCanvas = Color(0xFF0E0E0E)
val DarkSurfaceSubtle = Color(0xFF1A1A1A)
val DarkSurfaceSheet = Color(0xFF222222)
val DarkHairline = Color(0xFF262626)
val DarkCardBorder = Color(0xFF262626)
val DarkInkPrimary = Color(0xFFF5F4F0)
val DarkInkSecondary = Color(0xFF93908A)
val DarkInkMuted = Color(0xFF63605B)
val DarkAccent = Color(0xFF60A5FA)
val DarkOnAccent = Color(0xFF0A1424)
val DarkAccentTint = Color(0xFF162338)
val DarkOnAccentTint = Color(0xFF93C5FD)
val DarkDestructive = Color(0xFFF87171)
val DarkDestructiveTint = Color(0xFF3A1719)
val DarkSuccess = Color(0xFF34D399)
val DarkSuccessTint = Color(0xFF0D2E23)

@Immutable
data class ForgeColors(
    val isDark: Boolean,
    val canvas: Color,
    val surfaceSubtle: Color,
    val surfaceSheet: Color,
    val hairline: Color,
    val cardBorder: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentSecondary: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onAccent: Color,
    val accentTint: Color,
    val onAccentTint: Color,
    val success: Color,
    val successTint: Color,
    val destructive: Color,
    val destructiveTint: Color,
    val heatLevel0: Color,
    val heatLevel1: Color,
    val heatLevel2: Color,
    val heatLevel3: Color,
    val heatLevel4: Color,
)

val DarkForgeColors = ForgeColors(
    isDark = true,
    canvas = DarkCanvas,
    surfaceSubtle = DarkSurfaceSubtle,
    surfaceSheet = DarkSurfaceSheet,
    hairline = DarkHairline,
    cardBorder = DarkCardBorder,
    inkPrimary = DarkInkPrimary,
    inkSecondary = DarkInkSecondary,
    inkMuted = DarkInkMuted,
    accent = DarkAccent,
    accentSecondary = Color(0xFF818CF8),
    heroStart = Color(0xFF1E3A8A),
    heroEnd = Color(0xFF2563EB),
    onAccent = DarkOnAccent,
    accentTint = DarkAccentTint,
    onAccentTint = DarkOnAccentTint,
    success = DarkSuccess,
    successTint = DarkSuccessTint,
    destructive = DarkDestructive,
    destructiveTint = DarkDestructiveTint,
    heatLevel0 = DarkSurfaceSubtle,
    heatLevel1 = Color(0xFF17253D),
    heatLevel2 = Color(0xFF1E3A63),
    heatLevel3 = Color(0xFF315FA3),
    heatLevel4 = DarkAccent,
)

val LightForgeColors = ForgeColors(
    isDark = false,
    canvas = LightCanvas,
    surfaceSubtle = LightSurfaceSubtle,
    surfaceSheet = LightSurfaceSheet,
    hairline = LightHairline,
    cardBorder = LightCardBorder,
    inkPrimary = LightInkPrimary,
    inkSecondary = LightInkSecondary,
    inkMuted = LightInkMuted,
    accent = LightAccent,
    accentSecondary = Color(0xFF6366F1),
    heroStart = Color(0xFF1D4ED8),
    heroEnd = Color(0xFF2563EB),
    onAccent = LightOnAccent,
    accentTint = LightAccentTint,
    onAccentTint = LightOnAccentTint,
    success = LightSuccess,
    successTint = LightSuccessTint,
    destructive = LightDestructive,
    destructiveTint = LightDestructiveTint,
    heatLevel0 = LightSurfaceSubtle,
    heatLevel1 = Color(0xFFDBEAFE),
    heatLevel2 = Color(0xFF93C5FD),
    heatLevel3 = Color(0xFF3B82F6),
    heatLevel4 = LightAccent,
)

val LocalForgeColors = staticCompositionLocalOf {
    forgeColorsFor(darkTheme = false, themeColor = ThemeColor.VIBRANT)
}

fun forgeColorsFor(darkTheme: Boolean, themeColor: ThemeColor): ForgeColors {
    val base = if (darkTheme) DarkForgeColors else LightForgeColors
    return when (themeColor) {
        ThemeColor.COBALT -> base
        ThemeColor.VIBRANT -> if (darkTheme) {
            base.copy(
                accent = Color(0xFFFB923C),
                accentSecondary = Color(0xFFFDA4AF),
                heroStart = Color(0xFF9A3412),
                heroEnd = Color(0xFFC2410C),
                onAccent = Color(0xFF231002),
                accentTint = Color(0xFF351D0E),
                onAccentTint = Color(0xFFFDBA74),
                heatLevel1 = Color(0xFF331D0D),
                heatLevel2 = Color(0xFF7C2D12),
                heatLevel3 = Color(0xFFC2410C),
                heatLevel4 = Color(0xFFFB923C),
            )
        } else {
            base.copy(
                accent = Color(0xFFC2410C),
                accentSecondary = Color(0xFFE11D48),
                heroStart = Color(0xFF9A3412),
                heroEnd = Color(0xFFC2410C),
                onAccent = Color(0xFFFFFFFF),
                accentTint = Color(0xFFFFF1E6),
                onAccentTint = Color(0xFF9A3412),
                heatLevel1 = Color(0xFFFFEDD5),
                heatLevel2 = Color(0xFFFDBA74),
                heatLevel3 = Color(0xFFFB923C),
                heatLevel4 = Color(0xFFC2410C),
            )
        }
        ThemeColor.CYAN -> if (darkTheme) {
            base.copy(
                accent = Color(0xFF22D3EE),
                accentSecondary = Color(0xFF38BDF8),
                heroStart = Color(0xFF155E75),
                heroEnd = Color(0xFF0891B2),
                onAccent = Color(0xFF041D24),
                accentTint = Color(0xFF0D2B33),
                onAccentTint = Color(0xFF67E8F9),
                heatLevel1 = Color(0xFF0D2B33),
                heatLevel2 = Color(0xFF155E75),
                heatLevel3 = Color(0xFF0891B2),
                heatLevel4 = Color(0xFF22D3EE),
            )
        } else {
            base.copy(
                accent = Color(0xFF0891B2),
                accentSecondary = Color(0xFF0EA5E9),
                heroStart = Color(0xFF0E7490),
                heroEnd = Color(0xFF06B6D4),
                onAccent = Color(0xFFFFFFFF),
                accentTint = Color(0xFFE6FAFE),
                onAccentTint = Color(0xFF0E7490),
                heatLevel1 = Color(0xFFCFFAFE),
                heatLevel2 = Color(0xFF67E8F9),
                heatLevel3 = Color(0xFF06B6D4),
                heatLevel4 = Color(0xFF0891B2),
            )
        }
        ThemeColor.VIOLET -> if (darkTheme) {
            base.copy(
                accent = Color(0xFFC084FC),
                accentSecondary = Color(0xFFF472B6),
                heroStart = Color(0xFF581C87),
                heroEnd = Color(0xFF7E22CE),
                onAccent = Color(0xFF1F0A33),
                accentTint = Color(0xFF2C1642),
                onAccentTint = Color(0xFFD8B4FE),
                heatLevel1 = Color(0xFF2C1642),
                heatLevel2 = Color(0xFF6B21A8),
                heatLevel3 = Color(0xFF9333EA),
                heatLevel4 = Color(0xFFC084FC),
            )
        } else {
            base.copy(
                accent = Color(0xFF9333EA),
                accentSecondary = Color(0xFFEC4899),
                heroStart = Color(0xFF7E22CE),
                heroEnd = Color(0xFF9333EA),
                onAccent = Color(0xFFFFFFFF),
                accentTint = Color(0xFFF5ECFF),
                onAccentTint = Color(0xFF7E22CE),
                heatLevel1 = Color(0xFFF3E8FF),
                heatLevel2 = Color(0xFFD8B4FE),
                heatLevel3 = Color(0xFFA855F7),
                heatLevel4 = Color(0xFF9333EA),
            )
        }
        ThemeColor.ROSE -> if (darkTheme) {
            base.copy(
                accent = Color(0xFFFB7185),
                accentSecondary = Color(0xFFFB923C),
                heroStart = Color(0xFF881337),
                heroEnd = Color(0xFFBE123C),
                onAccent = Color(0xFF2B0610),
                accentTint = Color(0xFF3A121D),
                onAccentTint = Color(0xFFFDA4AF),
                heatLevel1 = Color(0xFF3A121D),
                heatLevel2 = Color(0xFF9F1239),
                heatLevel3 = Color(0xFFE11D48),
                heatLevel4 = Color(0xFFFB7185),
            )
        } else {
            base.copy(
                accent = Color(0xFFE11D48),
                accentSecondary = Color(0xFFF97316),
                heroStart = Color(0xFFBE123C),
                heroEnd = Color(0xFFE11D48),
                onAccent = Color(0xFFFFFFFF),
                accentTint = Color(0xFFFFEBEF),
                onAccentTint = Color(0xFFBE123C),
                heatLevel1 = Color(0xFFFFE4E6),
                heatLevel2 = Color(0xFFFDA4AF),
                heatLevel3 = Color(0xFFF43F5E),
                heatLevel4 = Color(0xFFE11D48),
            )
        }
    }
}
