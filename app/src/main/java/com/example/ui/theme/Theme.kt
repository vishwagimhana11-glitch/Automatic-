package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val TubeAgentColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = InkPrimary,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = OnCrimsonContainer,
    secondary = StudioCyan,
    onSecondary = ObsidianCanvas,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = OnCyanContainer,
    tertiary = AmberWarm,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = ObsidianCanvas,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2D3246),
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = ErrorRed,
    onError = ObsidianCanvas,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer,
)

private val TubeAgentShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TubeAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TubeAgentColorScheme,
        typography = TubeAgentTypography,
        shapes = TubeAgentShapes,
        content = content,
    )
}
