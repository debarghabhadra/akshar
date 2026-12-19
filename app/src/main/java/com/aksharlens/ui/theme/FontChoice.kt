package com.aksharlens.ui.theme

import androidx.compose.ui.text.font.FontFamily
import com.aksharlens.data.settings.AppFont
import com.aksharlens.data.settings.HindiFont

/** The family and size step for each letter style. OpenDyslexic is drawn smaller so screens still fit. */
fun AppFont?.family(): FontFamily = when (this) {
    AppFont.OPEN_DYSLEXIC -> OpenDyslexic
    AppFont.ANDIKA -> Andika
    AppFont.LEXEND, null -> Lexend
}

fun AppFont?.sizeScale(): Float = when (this) {
    AppFont.OPEN_DYSLEXIC -> 0.88f
    AppFont.ANDIKA -> 1.05f
    AppFont.LEXEND, null -> 1f
}

/** What the family sees on the choice cards. */
fun AppFont.displayName(): String = when (this) {
    AppFont.LEXEND -> "Lexend"
    AppFont.OPEN_DYSLEXIC -> "OpenDyslexic"
    AppFont.ANDIKA -> "Andika"
}

fun applyAppFont(f: AppFont?) = AppFonts.use(f.family(), f.sizeScale())

fun HindiFont?.family(): FontFamily = when (this) {
    HindiFont.BALOO -> Baloo2
    HindiFont.MUKTA -> Mukta
    HindiFont.NOTO, null -> NotoDevanagari
}

fun HindiFont.displayName(): String = when (this) {
    HindiFont.NOTO -> "Noto Sans"
    HindiFont.BALOO -> "Baloo 2"
    HindiFont.MUKTA -> "Mukta"
}

fun applyHindiFont(f: HindiFont?, roomy: Boolean) = AppFonts.useHindi(f.family(), roomy)
