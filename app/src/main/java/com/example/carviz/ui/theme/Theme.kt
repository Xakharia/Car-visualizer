package com.example.carviz.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CarVizColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = NeonCyanDark,
    primaryContainer = CockpitSurfaceHigh,
    onPrimaryContainer = NeonCyan,
    secondary = NeonMagenta,
    onSecondary = NeonMagentaDark,
    secondaryContainer = CockpitSurfaceHigh,
    onSecondaryContainer = NeonMagenta,
    tertiary = ElectricViolet,
    onTertiary = TextPrimary,
    background = MidnightVoid,
    onBackground = TextPrimary,
    surface = CockpitSurface,
    onSurface = TextPrimary,
    surfaceVariant = CockpitSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = CockpitOutline,
    outlineVariant = CockpitOutline,
    error = ErrorCoral,
    onError = MidnightVoid,
)

private val CarVizShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun CarVisualizerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CarVizColorScheme,
        typography = CarVizTypography,
        shapes = CarVizShapes,
        content = content,
    )
}
