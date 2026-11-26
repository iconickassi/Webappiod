package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AegisDarkColorScheme = darkColorScheme(
    primary = SovereignEmerald,
    onPrimary = OnSovereignEmerald,
    primaryContainer = SovereignEmeraldContainer,
    onPrimaryContainer = SovereignEmerald,
    secondary = ElectricCyan,
    onSecondary = OnElectricCyan,
    secondaryContainer = ElectricCyanContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = AmberSignal,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberSignal,
    error = CrimsonLock,
    onError = InkPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonLock,
    background = ObsidianCanvas,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle
)

private val ColorTokenLightEmeraldBg = androidx.compose.ui.graphics.Color(0xFFD1FAE5)

private val AegisLightColorScheme = lightColorScheme(
    primary = LightEmeraldPrimary,
    onPrimary = LightSurface,
    primaryContainer = ColorTokenLightEmeraldBg,
    onPrimaryContainer = LightEmeraldPrimary,
    secondary = LightCyanSecondary,
    onSecondary = LightSurface,
    background = LightCanvas,
    onBackground = LightInkPrimary,
    surface = LightSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightInkSecondary,
    outline = LightBorder,
    error = CrimsonLock,
    onError = LightSurface
)

val AegisShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun AegisIdeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AegisDarkColorScheme else AegisLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AegisTypography,
        shapes = AegisShapes,
        content = content
    )
}
