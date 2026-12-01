package com.forge.workout.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = DarkInkPrimary,
    onPrimary = DarkCanvas,
    primaryContainer = DarkAccentTint,
    onPrimaryContainer = DarkOnAccentTint,
    secondary = DarkAccent,
    onSecondary = DarkOnAccent,
    secondaryContainer = DarkAccentTint,
    onSecondaryContainer = DarkOnAccentTint,
    tertiary = DarkAccent,
    onTertiary = DarkOnAccent,
    background = DarkCanvas,
    onBackground = DarkInkPrimary,
    surface = DarkSurfaceSubtle,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLow = DarkCanvas,
    surfaceContainer = DarkSurfaceSubtle,
    surfaceContainerHigh = DarkSurfaceSheet,
    outline = DarkHairline,
    outlineVariant = DarkHairline,
    error = DarkDestructive,
    onError = DarkCanvas,
    errorContainer = DarkDestructiveTint,
    onErrorContainer = DarkDestructive,
)

private val LightColorScheme = lightColorScheme(
    primary = LightInkPrimary,
    onPrimary = LightSurfaceSheet,
    primaryContainer = LightAccentTint,
    onPrimaryContainer = LightOnAccentTint,
    secondary = LightAccent,
    onSecondary = LightOnAccent,
    secondaryContainer = LightAccentTint,
    onSecondaryContainer = LightOnAccentTint,
    tertiary = LightAccent,
    onTertiary = LightOnAccent,
    background = LightCanvas,
    onBackground = LightInkPrimary,
    surface = LightSurfaceSubtle,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightInkSecondary,
    surfaceContainerLow = LightCanvas,
    surfaceContainer = LightSurfaceSubtle,
    surfaceContainerHigh = LightSurfaceSheet,
    outline = LightHairline,
    outlineVariant = LightHairline,
    error = LightDestructive,
    onError = LightSurfaceSheet,
    errorContainer = LightDestructiveTint,
    onErrorContainer = LightDestructive,
)

private val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ForgeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themeColor: ThemeColor = ThemeColor.VIBRANT,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val forgeColors = forgeColorsFor(darkTheme = darkTheme, themeColor = themeColor)
    val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val colorScheme = baseScheme.copy(
        primaryContainer = forgeColors.accentTint,
        onPrimaryContainer = forgeColors.onAccentTint,
        secondary = forgeColors.accent,
        onSecondary = forgeColors.onAccent,
        secondaryContainer = forgeColors.accentTint,
        onSecondaryContainer = forgeColors.onAccentTint,
        tertiary = forgeColors.accent,
        onTertiary = forgeColors.onAccent,
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        val activity = view.context.findActivity()
        DisposableEffect(activity, darkTheme) {
            val componentActivity = activity as? ComponentActivity
            if (componentActivity != null) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                componentActivity.enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }
            onDispose {}
        }
        SideEffect {
            val window = activity?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalForgeColors provides forgeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ForgeTypography,
            shapes = ForgeShapes,
            content = content,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object ForgeThemeTokens {
    val colors: ForgeColors
        @Composable get() = LocalForgeColors.current
}
