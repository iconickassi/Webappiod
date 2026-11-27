package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

enum class PlatformFontOption(val displayName: String, val tagline: String, val cssFallback: String) {
    SPACE_GROTESK("Space Grotesk", "Geometric Cyber-Industrial", "'Space Grotesk', system-ui, sans-serif"),
    INTER("Inter", "Enterprise Precision Sans", "'Inter', system-ui, sans-serif"),
    OUTFIT("Outfit", "Modern Product Studio", "'Outfit', system-ui, sans-serif"),
    PLUS_JAKARTA("Plus Jakarta Sans", "Editorial Clean UI", "'Plus Jakarta Sans', system-ui, sans-serif"),
    JETBRAINS_MONO("JetBrains Mono", "Full Terminal Monospace", "'JetBrains Mono', ui-monospace, monospace")
}

enum class CornerStyleOption(val displayName: String, val smallDp: Int, val mediumDp: Int, val largeDp: Int) {
    SHARP("Sharp", 4, 6, 8),
    BALANCED("Balanced", 8, 12, 16),
    ROUNDED("Rounded", 12, 18, 24)
}

/**
 * 5-slot full-spectrum platform color customization + typography & geometry tokens.
 */
data class DesignCustomization(
    val primaryHex: String = "#10E89A",
    val secondaryHex: String = "#38BDF8",
    val canvasHex: String = "#07090D",
    val surfaceHex: String = "#121924",
    val accentHex: String = "#F59E0B",
    val fontOption: PlatformFontOption = PlatformFontOption.SPACE_GROTESK,
    val cornerStyle: CornerStyleOption = CornerStyleOption.BALANCED
) {
    val primaryColor: Color get() = parseHexColor(primaryHex, SovereignEmerald)
    val secondaryColor: Color get() = parseHexColor(secondaryHex, ElectricCyan)
    val canvasColor: Color get() = parseHexColor(canvasHex, ObsidianCanvas)
    val surfaceColor: Color get() = parseHexColor(surfaceHex, ObsidianSurfaceContainer)
    val accentColor: Color get() = parseHexColor(accentHex, AmberSignal)

    companion object {
        val presets: List<Pair<String, DesignCustomization>> = listOf(
            "Obsidian Emerald" to DesignCustomization(
                primaryHex = "#10E89A",
                secondaryHex = "#38BDF8",
                canvasHex = "#07090D",
                surfaceHex = "#121924",
                accentHex = "#F59E0B",
                fontOption = PlatformFontOption.SPACE_GROTESK
            ),
            "Antigravity Cobalt" to DesignCustomization(
                primaryHex = "#6366F1",
                secondaryHex = "#22D3EE",
                canvasHex = "#060814",
                surfaceHex = "#11162B",
                accentHex = "#F472B6",
                fontOption = PlatformFontOption.OUTFIT
            ),
            "v0 Carbon" to DesignCustomization(
                primaryHex = "#FAFAFA",
                secondaryHex = "#A1A1AA",
                canvasHex = "#09090B",
                surfaceHex = "#18181B",
                accentHex = "#3B82F6",
                fontOption = PlatformFontOption.INTER
            ),
            "Solar Crimson" to DesignCustomization(
                primaryHex = "#FF4D6D",
                secondaryHex = "#FFB703",
                canvasHex = "#0D070A",
                surfaceHex = "#1B1117",
                accentHex = "#00F5D4",
                fontOption = PlatformFontOption.PLUS_JAKARTA
            ),
            "Aurora Daylight" to DesignCustomization(
                primaryHex = "#059669",
                secondaryHex = "#0284C7",
                canvasHex = "#F1F5F9",
                surfaceHex = "#FFFFFF",
                accentHex = "#D97706",
                fontOption = PlatformFontOption.INTER
            )
        )

        fun parseHexColor(hex: String, fallback: Color): Color {
            val cleaned = hex.trim().removePrefix("#")
            if (cleaned.length != 6 && cleaned.length != 8) return fallback
            return runCatching {
                val parsed = cleaned.toLong(16)
                if (cleaned.length == 6) Color(parsed or 0xFF000000L) else Color(parsed)
            }.getOrDefault(fallback)
        }

        fun colorToHex(color: Color): String {
            val rgb = color.toArgb() and 0xFFFFFF
            return String.format("#%06X", rgb)
        }

        fun contrastingInkFor(background: Color): Color {
            return if (background.luminance() > 0.42f) Color(0xFF07090D) else Color(0xFFF1F5F9)
        }

        fun blend(a: Color, b: Color, ratio: Float): Color {
            val t = ratio.coerceIn(0f, 1f)
            return Color(
                red = a.red * (1f - t) + b.red * t,
                green = a.green * (1f - t) + b.green * t,
                blue = a.blue * (1f - t) + b.blue * t,
                alpha = 1f
            )
        }
    }
}
