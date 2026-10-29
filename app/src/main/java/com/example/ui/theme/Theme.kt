package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class NovaThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF281E4A),
    onPrimaryContainer = Color(0xFFDDD6FE),
    secondary = NovaIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF1E2246),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = NovaCyan,
    onTertiary = Color(0xFF082F49),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainer = DarkSurfaceContainer,
    outline = DarkOutline,
    error = NovaDanger,
    onError = Color.White
)

private val NovaAmoledColorScheme = darkColorScheme(
    primary = NovaVioletLight,
    onPrimary = Color(0xFF170B3B),
    primaryContainer = Color(0xFF1E1538),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = NovaIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF141730),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = NovaCyan,
    onTertiary = Color(0xFF082F49),
    background = AmoledBackground,
    onBackground = Color(0xFFF9FAFB),
    surface = AmoledSurface,
    onSurface = Color(0xFFF9FAFB),
    surfaceVariant = AmoledSurfaceElevated,
    onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainer = AmoledSurfaceContainer,
    outline = AmoledOutline,
    error = NovaDanger,
    onError = Color.White
)

private val NovaLightColorScheme = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF4F46E5),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainer = LightSurfaceContainer,
    outline = LightOutline,
    error = Color(0xFFDC2626),
    onError = Color.White
)

val NovaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NovaTheme(
    themeMode: NovaThemeMode = NovaThemeMode.AMOLED,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        NovaThemeMode.SYSTEM -> systemDark
        NovaThemeMode.LIGHT -> false
        NovaThemeMode.DARK, NovaThemeMode.AMOLED -> true
    }

    val colorScheme = when (themeMode) {
        NovaThemeMode.LIGHT -> NovaLightColorScheme
        NovaThemeMode.DARK -> NovaDarkColorScheme
        NovaThemeMode.AMOLED -> NovaAmoledColorScheme
        NovaThemeMode.SYSTEM -> if (systemDark) NovaDarkColorScheme else NovaLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = NovaShapes,
        content = content
    )
}
