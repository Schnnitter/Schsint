package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SchsintDarkColorScheme = darkColorScheme(
    primary = CobaltPrimary,
    onPrimary = GraphiteBg,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = TextPrimary,
    secondary = CyanAccent,
    onSecondary = GraphiteBg,
    secondaryContainer = GraphiteSurfaceVariant,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldFound,
    onTertiary = GraphiteBg,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = TextPrimary,
    background = GraphiteBg,
    onBackground = TextPrimary,
    surface = GraphiteSurface,
    onSurface = TextPrimary,
    surfaceVariant = GraphiteSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = GraphiteOutline,
    outlineVariant = GraphiteOutline.copy(alpha = 0.6f),
    error = RoseError,
    onError = GraphiteBg,
    errorContainer = RoseContainer,
    onErrorContainer = RoseError
)

private val SchsintLightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = CobaltContainer,
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    tertiary = EmeraldFound,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    error = RoseError,
    onError = Color.White
)

val SchsintShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SchsintTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SchsintDarkColorScheme else SchsintLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SchsintShapes,
        content = content
    )
}
