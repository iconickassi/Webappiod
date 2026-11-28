package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject

enum class PlatformFontOption(val displayName: String, val tagline: String, val cssFallback: String) {
    TIMES_NEW_ROMAN(
        "Times New Roman (Tinos)",
        "Classic Roman editorial serif",
        "'Tinos', 'Times New Roman', Times, serif"
    ),
    EB_GARAMOND(
        "EB Garamond",
        "Timeless old-style book serif",
        "'EB Garamond', Garamond, Georgia, serif"
    ),
    PLAYFAIR_DISPLAY(
        "Playfair Display",
        "High-contrast luxury editorial serif",
        "'Playfair Display', Georgia, serif"
    ),
    LIBRE_BASKERVILLE(
        "Libre Baskerville",
        "Crisp classic print Roman serif",
        "'Libre Baskerville', Baskerville, 'Times New Roman', serif"
    ),
    LORA(
        "Lora Serif",
        "Refined literary calligraphic serif",
        "'Lora', Georgia, serif"
    ),
    CINZEL(
        "Cinzel Roman",
        "Classic engraved Roman capitals",
        "'Cinzel', 'Times New Roman', serif"
    )
}

enum class CornerStyleOption(val displayName: String, val smallDp: Int, val mediumDp: Int, val largeDp: Int) {
    SHARP("Sharp", 4, 6, 8),
    BALANCED("Balanced", 8, 12, 16),
    ROUNDED("Rounded", 12, 18, 24)
}

/**
 * 5-slot full-spectrum platform color customization + classic Roman serif typography (11sp default) & geometry tokens.
 */
data class DesignCustomization(
    val primaryHex: String = "#E5E7EB",
    val secondaryHex: String = "#9CA3AF",
    val canvasHex: String = "#0B0D10",
    val surfaceHex: String = "#14171D",
    val accentHex: String = "#D1D5DB",
    val fontOption: PlatformFontOption = PlatformFontOption.TIMES_NEW_ROMAN,
    val cornerStyle: CornerStyleOption = CornerStyleOption.ROUNDED,
    val fontSizeSp: Int = 11
) {
    val primaryColor: Color get() = parseHexColor(primaryHex, Color(0xFFE5E7EB))
    val secondaryColor: Color get() = parseHexColor(secondaryHex, Color(0xFF9CA3AF))
    val canvasColor: Color get() = parseHexColor(canvasHex, Color(0xFF0B0D10))
    val surfaceColor: Color get() = parseHexColor(surfaceHex, Color(0xFF14171D))
    val accentColor: Color get() = parseHexColor(accentHex, Color(0xFFD1D5DB))

    fun toJsonString(): String = JSONObject()
        .put("primaryHex", primaryHex)
        .put("secondaryHex", secondaryHex)
        .put("canvasHex", canvasHex)
        .put("surfaceHex", surfaceHex)
        .put("accentHex", accentHex)
        .put("fontOption", fontOption.name)
        .put("cornerStyle", cornerStyle.name)
        .put("fontSizeSp", fontSizeSp)
        .toString()

    companion object {
        const val CUSTOM_PRESET_SLOT_COUNT = 4

        fun fromJsonString(raw: String?): DesignCustomization? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val fontOpt = PlatformFontOption.entries.find { it.name == obj.optString("fontOption") }
                    ?: PlatformFontOption.TIMES_NEW_ROMAN
                val corner = CornerStyleOption.entries.find { it.name == obj.optString("cornerStyle") }
                    ?: CornerStyleOption.ROUNDED
                DesignCustomization(
                    primaryHex = normalizeHexOrDefault(obj.optString("primaryHex"), "#E5E7EB"),
                    secondaryHex = normalizeHexOrDefault(obj.optString("secondaryHex"), "#9CA3AF"),
                    canvasHex = normalizeHexOrDefault(obj.optString("canvasHex"), "#0B0D10"),
                    surfaceHex = normalizeHexOrDefault(obj.optString("surfaceHex"), "#14171D"),
                    accentHex = normalizeHexOrDefault(obj.optString("accentHex"), "#D1D5DB"),
                    fontOption = fontOpt,
                    cornerStyle = corner,
                    fontSizeSp = obj.optInt("fontSizeSp", 11).coerceIn(9, 18)
                )
            }.getOrNull()
        }

        fun normalizeHexOrDefault(raw: String, fallback: String): String {
            val cleaned = raw.trim().removePrefix("#").uppercase()
            return if (Regex("^[0-9A-F]{6}$").matches(cleaned)) "#$cleaned" else fallback
        }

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

/**
 * User-fillable custom color & font preset slot (4 empty slots by default for user's own palettes).
 */
data class CustomColorPresetSlot(
    val slotIndex: Int, // 0..3 -> Slot 1..4
    val name: String = "",
    val design: DesignCustomization? = null
) {
    val isEmpty: Boolean get() = design == null
    val displayTitle: String get() = name.ifBlank { "Preset ${slotIndex + 1}" }

    fun toJsonString(): String {
        val obj = JSONObject()
            .put("slotIndex", slotIndex)
            .put("name", name)
        if (design != null) {
            obj.put("design", JSONObject(design.toJsonString()))
        }
        return obj.toString()
    }

    companion object {
        fun emptySlots(): List<CustomColorPresetSlot> =
            (0 until DesignCustomization.CUSTOM_PRESET_SLOT_COUNT).map { CustomColorPresetSlot(slotIndex = it) }

        fun fromJsonString(slotIndex: Int, raw: String?): CustomColorPresetSlot {
            if (raw.isNullOrBlank()) return CustomColorPresetSlot(slotIndex = slotIndex)
            return runCatching {
                val obj = JSONObject(raw)
                val name = obj.optString("name", "").trim()
                val designObj = obj.optJSONObject("design")
                val parsedDesign = if (designObj != null) DesignCustomization.fromJsonString(designObj.toString()) else null
                CustomColorPresetSlot(
                    slotIndex = slotIndex,
                    name = name,
                    design = parsedDesign
                )
            }.getOrDefault(CustomColorPresetSlot(slotIndex = slotIndex))
        }
    }
}
