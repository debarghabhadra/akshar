package com.aksharlens.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/** OpenDyslexic: heavy, weighted bottoms so letters don't flip. OFL, bundled. Regular and bold only. */
val OpenDyslexic = FontFamily(
    Font(R.font.opendyslexic_400, FontWeight.Normal),
    Font(R.font.opendyslexic_400, FontWeight.Medium),
    Font(R.font.opendyslexic_700, FontWeight.SemiBold),
    Font(R.font.opendyslexic_700, FontWeight.Bold),
)

/** Andika (SIL): made for children learning to read; simple a and g, clear b/d/p/q. Regular and bold only. */
val Andika = FontFamily(
    Font(R.font.andika_400, FontWeight.Normal),
    Font(R.font.andika_400, FontWeight.Medium),
    Font(R.font.andika_700, FontWeight.SemiBold),
    Font(R.font.andika_700, FontWeight.Bold),
)

/** Baloo 2: round and heavy Devanagari, friendly like the English choices. OFL, bundled. */
val Baloo2 = FontFamily(
    Font(R.font.baloo2_400, FontWeight.Normal),
    Font(R.font.baloo2_500, FontWeight.Medium),
    Font(R.font.baloo2_600, FontWeight.SemiBold),
    Font(R.font.baloo2_700, FontWeight.Bold),
)

/** Mukta: open, simple Devanagari with well-separated matras. OFL, bundled. */
val Mukta = FontFamily(
    Font(R.font.mukta_400, FontWeight.Normal),
    Font(R.font.mukta_500, FontWeight.Medium),
    Font(R.font.mukta_600, FontWeight.SemiBold),
    Font(R.font.mukta_700, FontWeight.Bold),
)

/**
 * The family's letter style (onboarding and parent Settings). Only English letters change: Hindi
 * stays in Noto Sans Devanagari, as none of these has Devanagari. [scale] keeps wide fonts inside
 * the same layouts (OpenDyslexic is much wider than Lexend).
 */
object AppFonts {
    var latin: FontFamily by mutableStateOf(Lexend)
        private set
    var scale: Float by mutableStateOf(1f)
        private set
    /** Hindi letters: Noto Sans Devanagari, Baloo 2 or Mukta. */
    var hindi: FontFamily by mutableStateOf(NotoDevanagari)
        private set
    /** "Bigger, roomier Hindi": larger letters and more space between lines. */
    var hindiScale: Float by mutableStateOf(1f)
        private set
    var hindiLineScale: Float by mutableStateOf(1f)
        private set

    fun use(family: FontFamily, sizeScale: Float) { latin = family; scale = sizeScale }
    fun useHindi(family: FontFamily, roomy: Boolean) {
        hindi = family; hindiScale = if (roomy) 1.15f else 1f; hindiLineScale = if (roomy) 1.3f else 1f
    }
}

private fun s(size: Int) = (size * AppFonts.scale).sp
private fun hs(size: Int) = (size * AppFonts.hindiScale).sp
private fun hl(size: Int) = (size * AppFonts.hindiScale * AppFonts.hindiLineScale).sp

private val Tracking = 0.04.em // design.md: 0.04em everywhere

/** Named exactly like design_system_tokens.md so screens can be matched to the spec. */
object AksharType {
    val DisplayReading: TextStyle get() = TextStyle(fontFamily = AppFonts.hindi, fontWeight = FontWeight.Bold, fontSize = hs(32), lineHeight = hl(48), letterSpacing = Tracking)
    val ReadingWord: TextStyle get() = TextStyle(fontFamily = AppFonts.hindi, fontWeight = FontWeight.Bold, fontSize = hs(28), lineHeight = hl(42), letterSpacing = Tracking)
    val HeadlineLg: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.SemiBold, fontSize = s(22), lineHeight = s(33), letterSpacing = Tracking)
    val HeadlineMd: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = s(20), lineHeight = s(30), letterSpacing = Tracking)
    val TitleMd: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.Bold, fontSize = s(18), lineHeight = s(27), letterSpacing = Tracking)
    val TitleSm: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.SemiBold, fontSize = s(16), lineHeight = s(24), letterSpacing = Tracking)
    val BodyMd: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.Normal, fontSize = s(15), lineHeight = s(24), letterSpacing = Tracking)
    val LabelLg: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.Medium, fontSize = s(14), lineHeight = s(21), letterSpacing = Tracking)
    val LabelMd: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.Medium, fontSize = s(13), lineHeight = s(20), letterSpacing = Tracking)
    val LabelSm: TextStyle get() = TextStyle(fontFamily = AppFonts.latin, fontWeight = FontWeight.Medium, fontSize = s(12), lineHeight = s(18), letterSpacing = Tracking)

    /** Hindi helper line under an English one (Ollie bubbles, buttons). Same size as BodyMd. */
    val BodyHindi: TextStyle get() = TextStyle(fontFamily = AppFonts.hindi, fontWeight = FontWeight.Medium, fontSize = hs(15), lineHeight = hl(24), letterSpacing = Tracking)
    /** Small Hindi caption under a label. */
    val LabelHindi: TextStyle get() = TextStyle(fontFamily = AppFonts.hindi, fontWeight = FontWeight.Medium, fontSize = hs(13), lineHeight = hl(20), letterSpacing = Tracking)
    /** Giant letter for Letter Trace (pitch screen). */
    val TraceLetter = TextStyle(fontFamily = Lexend, fontWeight = FontWeight.Normal, fontSize = 140.sp, lineHeight = 160.sp)
}

/** Read in composition, so a font change in Settings restyles the app. */
val AksharMaterialTypography: Typography get() = Typography(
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
