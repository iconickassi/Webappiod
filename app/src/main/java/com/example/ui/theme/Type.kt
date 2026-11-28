package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val TimesNewRomanFontFamily = FontFamily(
    Font(R.font.tinos, FontWeight.Normal),
    Font(R.font.tinos, FontWeight.Medium),
    Font(R.font.tinos, FontWeight.SemiBold),
    Font(R.font.tinos, FontWeight.Bold)
)

val EbGaramondFontFamily = FontFamily(
    Font(R.font.eb_garamond, FontWeight.Normal),
    Font(R.font.eb_garamond, FontWeight.Medium),
    Font(R.font.eb_garamond, FontWeight.SemiBold),
    Font(R.font.eb_garamond, FontWeight.Bold)
)

val PlayfairDisplayFontFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold)
)

val LibreBaskervilleFontFamily = FontFamily(
    Font(R.font.libre_baskerville, FontWeight.Normal),
    Font(R.font.libre_baskerville, FontWeight.Medium),
    Font(R.font.libre_baskerville, FontWeight.SemiBold),
    Font(R.font.libre_baskerville, FontWeight.Bold)
)

val LoraFontFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal),
    Font(R.font.lora, FontWeight.Medium),
    Font(R.font.lora, FontWeight.SemiBold),
    Font(R.font.lora, FontWeight.Bold)
)

val CinzelFontFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.Normal),
    Font(R.font.cinzel, FontWeight.Medium),
    Font(R.font.cinzel, FontWeight.SemiBold),
    Font(R.font.cinzel, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

fun fontFamilyFor(option: PlatformFontOption): FontFamily = when (option) {
    PlatformFontOption.TIMES_NEW_ROMAN -> TimesNewRomanFontFamily
    PlatformFontOption.EB_GARAMOND -> EbGaramondFontFamily
    PlatformFontOption.PLAYFAIR_DISPLAY -> PlayfairDisplayFontFamily
    PlatformFontOption.LIBRE_BASKERVILLE -> LibreBaskervilleFontFamily
    PlatformFontOption.LORA -> LoraFontFamily
    PlatformFontOption.CINZEL -> CinzelFontFamily
}

/**
 * Uniform 11sp typography scale applying the user's selected Times New Roman / Roman serif font
 * across every display, headline, title, body, and label token in the app.
 */
fun buildAegisTypography(
    option: PlatformFontOption,
    fontSizeSp: Int = 11
): Typography {
    val chosenFamily = fontFamilyFor(option)
    val sz = fontSizeSp.coerceIn(9, 18).sp
    val lh = (fontSizeSp.coerceIn(9, 18) + 4).sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Bold,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = 0.sp
        ),
        displayMedium = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Bold,
            fontSize = sz,
            lineHeight = lh
        ),
        displaySmall = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Bold,
            fontSize = sz,
            lineHeight = lh
        ),
        headlineLarge = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Bold,
            fontSize = sz,
            lineHeight = lh
        ),
        headlineMedium = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = sz,
            lineHeight = lh
        ),
        headlineSmall = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = sz,
            lineHeight = lh
        ),
        titleLarge = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = sz,
            lineHeight = lh
        ),
        titleMedium = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = 0.1.sp
        ),
        titleSmall = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = 0.15.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Normal,
            fontSize = sz,
            lineHeight = lh
        ),
        bodyMedium = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Normal,
            fontSize = sz,
            lineHeight = lh
        ),
        bodySmall = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Normal,
            fontSize = sz,
            lineHeight = lh
        ),
        labelLarge = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = 0.2.sp
        ),
        labelMedium = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Medium,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = 0.25.sp
        ),
        labelSmall = TextStyle(
            fontFamily = chosenFamily,
            fontWeight = FontWeight.Medium,
            fontSize = sz,
            lineHeight = lh,
            letterSpacing = 0.3.sp
        )
    )
}

val AegisTypography: Typography = buildAegisTypography(PlatformFontOption.TIMES_NEW_ROMAN, fontSizeSp = 11)

fun codeEditorTextStyle(fontSizeSp: Int): TextStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = fontSizeSp.sp,
    lineHeight = (fontSizeSp * 1.45f).sp,
    letterSpacing = 0.sp
)
