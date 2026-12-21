package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val RitaLightColorScheme = lightColorScheme(
    primary = RitaTealPrimary,
    onPrimary = Color.White,
    primaryContainer = RitaTealContainer,
    onPrimaryContainer = RitaOnTealContainer,
    secondary = RitaEmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = RitaEmeraldContainer,
    onSecondaryContainer = RitaOnEmeraldContainer,
    tertiary = RitaGoldAccent,
    onTertiary = Color.White,
    tertiaryContainer = RitaGoldContainer,
    error = RitaDanger,
    onError = Color.White,
    errorContainer = RitaDangerContainer,
    background = RitaBackgroundLight,
    onBackground = RitaTextPrimaryLight,
    surface = RitaSurfaceLight,
    onSurface = RitaTextPrimaryLight,
    surfaceVariant = RitaSurfaceVariantLight,
    onSurfaceVariant = RitaTextSecondaryLight,
    outline = RitaOutlineLight
)

private val RitaDarkColorScheme = darkColorScheme(
    primary = RitaTealLight,
    onPrimary = RitaOnTealContainer,
    primaryContainer = RitaTealDark,
    onPrimaryContainer = Color.White,
    secondary = RitaEmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF0E4738),
    onSecondaryContainer = RitaEmeraldContainer,
    tertiary = RitaGoldAccent,
    onTertiary = Color.Black,
    error = Color(0xFFFF7B7B),
    onError = Color(0xFF3F0000),
    background = RitaBackgroundDark,
    onBackground = RitaTextPrimaryDark,
    surface = RitaSurfaceDark,
    onSurface = RitaTextPrimaryDark,
    surfaceVariant = RitaSurfaceVariantDark,
    onSurfaceVariant = RitaTextSecondaryDark,
    outline = RitaOutlineDark
)

val RitaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RitaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RitaDarkColorScheme else RitaLightColorScheme

    // Force Persian RTL across the entire application
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RitaTypography,
            shapes = RitaShapes,
            content = content
        )
    }
}
