package com.boardified.printing.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val BrandMagenta = Color(0xFFF01E82)
val BrandPurple = Color(0xFF872DDC)
val BrandBlue = Color(0xFF244EDC)
val BrandInk = Color(0xFF0B1020)
val BrandMist = Color(0xFFF7F4FF)

val SuccessGreen = Color(0xFF1B7F4B)
val WarningAmber = Color(0xFFB26A00)
val DangerRed = Color(0xFFB3261E)

val BrandGradientColors = listOf(BrandMagenta, BrandPurple, BrandBlue)

val BrandBrush: Brush = Brush.linearGradient(BrandGradientColors)

fun brandBrushHorizontal(): Brush = Brush.horizontalGradient(BrandGradientColors)

val LightColors = lightColorScheme(
    primary = Color(0xFF6E2BD9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE0FF),
    onPrimaryContainer = Color(0xFF250059),
    secondary = Color(0xFFC2185B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF3E0021),
    tertiary = BrandBlue,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDDE3FF),
    onTertiaryContainer = Color(0xFF00164E),
    background = Color(0xFFFCF9FF),
    onBackground = Color(0xFF1B1B22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B22),
    surfaceVariant = Color(0xFFF1EBFA),
    onSurfaceVariant = Color(0xFF4A4458),
    surfaceContainer = Color(0xFFF6F2FC),
    surfaceContainerHigh = Color(0xFFF0EAF8),
    outline = Color(0xFFCFC7DA),
    outlineVariant = Color(0xFFE4DDF0),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    inverseSurface = Color(0xFF302E38),
    inverseOnSurface = Color(0xFFF4EEFA)
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFCFA9FF),
    onPrimary = Color(0xFF2A0A52),
    primaryContainer = Color(0xFF4A1F86),
    onPrimaryContainer = Color(0xFFEDE0FF),
    secondary = Color(0xFFFFB1C8),
    onSecondary = Color(0xFF5C0A2A),
    secondaryContainer = Color(0xFF7A2346),
    onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFFB6C4FF),
    onTertiary = Color(0xFF002366),
    tertiaryContainer = Color(0xFF123C8C),
    onTertiaryContainer = Color(0xFFDDE3FF),
    background = Color(0xFF0E0B14),
    onBackground = Color(0xFFE8E1F0),
    surface = Color(0xFF14101C),
    onSurface = Color(0xFFE8E1F0),
    surfaceVariant = Color(0xFF241E2E),
    onSurfaceVariant = Color(0xFFC9C0D8),
    surfaceContainer = Color(0xFF191423),
    surfaceContainerHigh = Color(0xFF211B2C),
    outline = Color(0xFF4A4358),
    outlineVariant = Color(0xFF332C42),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE8E1F0),
    inverseOnSurface = Color(0xFF302E38)
)
