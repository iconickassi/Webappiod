package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

fun buildDynamicColorScheme(design: DesignCustomization): ColorScheme {
    val primary = design.primaryColor
    val secondary = design.secondaryColor
    val canvas = design.canvasColor
    val surface = design.surfaceColor
    val accent = design.accentColor

    val isLight = canvas.luminance() > 0.45f
    val onCanvas = DesignCustomization.contrastingInkFor(canvas)
    val onSurface = DesignCustomization.contrastingInkFor(surface)
    val onSurfaceVariant = DesignCustomization.blend(onSurface, surface, 0.36f)
    val onPrimary = DesignCustomization.contrastingInkFor(primary)
    val onSecondary = DesignCustomization.contrastingInkFor(secondary)
    val onAccent = DesignCustomization.contrastingInkFor(accent)

    val primaryContainer = DesignCustomization.blend(surface, primary, if (isLight) 0.16f else 0.22f)
    val secondaryContainer = DesignCustomization.blend(surface, secondary, if (isLight) 0.16f else 0.22f)
    val tertiaryContainer = DesignCustomization.blend(surface, accent, if (isLight) 0.16f else 0.22f)

    val surfaceLow = DesignCustomization.blend(canvas, surface, 0.55f)
    val surfaceHigh = DesignCustomization.blend(surface, onSurface, if (isLight) 0.05f else 0.08f)
    val surfaceHighest = DesignCustomization.blend(surface, onSurface, if (isLight) 0.10f else 0.14f)
    val outline = DesignCustomization.blend(surface, onSurface, if (isLight) 0.22f else 0.18f)
    val outlineVariant = DesignCustomization.blend(surface, onSurface, if (isLight) 0.12f else 0.10f)

    return if (isLight) {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = secondary,
            tertiary = accent,
            onTertiary = onAccent,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = accent,
            error = CrimsonLock,
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = CrimsonLock,
            background = canvas,
            onBackground = onCanvas,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = canvas,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            outline = outline,
            outlineVariant = outlineVariant
        )
    } else {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = secondary,
            tertiary = accent,
            onTertiary = onAccent,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = accent,
            error = CrimsonLock,
            onError = Color.White,
            errorContainer = CrimsonContainer,
            onErrorContainer = CrimsonLock,
            background = canvas,
            onBackground = onCanvas,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = canvas,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            outline = outline,
            outlineVariant = outlineVariant
        )
    }
}

fun buildDynamicShapes(cornerStyle: CornerStyleOption): Shapes = Shapes(
    extraSmall = RoundedCornerShape((cornerStyle.smallDp / 2).dp),
    small = RoundedCornerShape(cornerStyle.smallDp.dp),
    medium = RoundedCornerShape(cornerStyle.mediumDp.dp),
    large = RoundedCornerShape(cornerStyle.largeDp.dp),
    extraLarge = RoundedCornerShape((cornerStyle.largeDp + 6).dp)
)

@Composable
fun AegisIdeTheme(
    design: DesignCustomization = DesignCustomization(),
    content: @Composable () -> Unit
) {
    val colorScheme = remember(design) { buildDynamicColorScheme(design) }
    val typography = remember(design.fontOption, design.fontSizeSp) {
        buildAegisTypography(design.fontOption, design.fontSizeSp)
    }
    val shapes = remember(design.cornerStyle) { buildDynamicShapes(design.cornerStyle) }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = shapes,
        content = content
    )
}
