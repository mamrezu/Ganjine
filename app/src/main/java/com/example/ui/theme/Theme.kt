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

private val LightColors = lightColorScheme(
    primary = PersianTeal,
    onPrimary = Color.White,
    primaryContainer = SeafoamContainer,
    onPrimaryContainer = PersianTealDark,
    secondary = AntiqueGold,
    onSecondary = Color.White,
    secondaryContainer = GoldCream,
    onSecondaryContainer = GoldInk,
    tertiary = ReviewAmber,
    onTertiary = Color.White,
    tertiaryContainer = ReviewAmberContainer,
    onTertiaryContainer = Color(0xFF4A1D0D),
    background = ParchmentBg,
    onBackground = InkPrimary,
    surface = AlabasterCard,
    onSurface = InkPrimary,
    surfaceVariant = WarmSand,
    onSurfaceVariant = InkMuted,
    outline = ParchmentOutline,
    outlineVariant = Color(0xFFE6DDCC),
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerRedContainer,
    onErrorContainer = Color(0xFF5D1313),
)

private val DarkColors = darkColorScheme(
    primary = DarkTealPrimary,
    onPrimary = PersianTealDark,
    primaryContainer = Color(0xFF1A4F4A),
    onPrimaryContainer = SeafoamContainer,
    secondary = DarkGoldSecondary,
    onSecondary = GoldInk,
    secondaryContainer = Color(0xFF4C3914),
    onSecondaryContainer = GoldCream,
    tertiary = DarkReviewText,
    onTertiary = Color(0xFF4A1D0D),
    tertiaryContainer = DarkReviewContainer,
    onTertiaryContainer = DarkReviewText,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF263B37),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF7D2221),
    onErrorContainer = Color(0xFFFFDAD6),
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    // Enforce RTL layout direction across the entire Persian UI
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
