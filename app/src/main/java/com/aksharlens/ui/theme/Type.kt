package com.aksharlens.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.aksharlens.R

// Fonts are bundled (res/font) so the app never fetches anything at runtime. One fixed-weight file per
// weight, cut from the variable fonts with fontTools (varLib.instancer). A single variable file with
// FontVariation settings rendered every weight as Regular on Debargha's phone, so bold text looked thin.

/** Lexend: open-aperture, dyslexia-friendly Latin. */
val Lexend = FontFamily(
    Font(R.font.lexend_400, FontWeight.Normal),
    Font(R.font.lexend_500, FontWeight.Medium),
    Font(R.font.lexend_600, FontWeight.SemiBold),
    Font(R.font.lexend_700, FontWeight.Bold),
)

/** Noto Sans Devanagari: clean matra separation. */
val NotoDevanagari = FontFamily(
    Font(R.font.noto_devanagari_400, FontWeight.Normal),
    Font(R.font.noto_devanagari_500, FontWeight.Medium),
    Font(R.font.noto_devanagari_600, FontWeight.SemiBold),
    Font(R.font.noto_devanagari_700, FontWeight.Bold),
)

private val Tracking = 0.04.em // design.md: 0.04em everywhere

/** Named exactly like design_system_tokens.md so screens can be matched to the spec. */
object AksharType {
    val DisplayReading = TextStyle(fontFamily = NotoDevanagari, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 48.sp, letterSpacing = Tracking)
    val ReadingWord = TextStyle(fontFamily = NotoDevanagari, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 42.sp, letterSpacing = Tracking)
    val HeadlineLg = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 33.sp, letterSpacing = Tracking)
    val HeadlineMd = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp, letterSpacing = Tracking)
    val TitleMd = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 27.sp, letterSpacing = Tracking)
    val TitleSm = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = Tracking)
    val BodyMd = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp, letterSpacing = Tracking)
    val LabelLg = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = Tracking)
    val LabelMd = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 20.sp, letterSpacing = Tracking)
    val LabelSm = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = Tracking)

    /** Hindi helper line under an English one (Ollie bubbles, buttons). Same size as BodyMd. */
    val BodyHindi = TextStyle(fontFamily = NotoDevanagari, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 24.sp, letterSpacing = Tracking)
    /** Small Hindi caption under a label. */
    val LabelHindi = TextStyle(fontFamily = NotoDevanagari, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 20.sp, letterSpacing = Tracking)
    /** Giant letter for Letter Trace (pitch screen). */
    val TraceLetter = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Normal, fontSize = 140.sp, lineHeight = 160.sp)
}

val AksharMaterialTypography = Typography(
    displaySmall = AksharType.DisplayReading,
    headlineLarge = AksharType.HeadlineLg,
    headlineMedium = AksharType.HeadlineMd,
    titleLarge = AksharType.TitleMd,
    titleMedium = AksharType.TitleSm,
    bodyLarge = AksharType.BodyMd,
    bodyMedium = AksharType.BodyMd,
    labelLarge = AksharType.LabelLg,
    labelMedium = AksharType.LabelMd,
    labelSmall = AksharType.LabelSm,
)
