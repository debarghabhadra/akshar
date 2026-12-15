package com.aksharlens.language.akshara

import java.text.Normalizer

/**
 * Unicode character classes for Devanagari (U+0900–U+097F), as used by the akshara splitter.
 * Pure Kotlin/JDK so it runs in JVM unit tests.
 */
internal object Devanagari {
    const val NUKTA = '\u093C'
    const val HALANT = '\u094D'
    const val ZWNJ = '\u200C'
    const val ZWJ = '\u200D'
    const val LEFT_MATRA = '\u093F' // ि
    const val ANUSVARA = '\u0902' // ं
    const val CHANDRABINDU = '\u0901' // ँ
    const val VISARGA = '\u0903' // ः

    fun isDevanagari(c: Char) = c in '\u0900'..'\u097F' || c in '\uA8E0'..'\uA8FF'

    /** क…ह, the precomposed nukta letters क़…य़ (U+0958–U+095F) and the rarer additions. */
    fun isConsonant(c: Char) = c in '\u0915'..'\u0939' || c in '\u0958'..'\u095F' || c in '\u0978'..'\u097F'

    /** Dependent vowel signs (matras): ा ि ी ु ू ृ ॄ ॅ ॆ े ै ॉ ॊ ो ौ, plus rarer ones. */
    fun isMatra(c: Char) =
        c in '\u093E'..'\u094C' || c == '\u093A' || c == '\u093B' || c == '\u094E' || c == '\u094F' ||
            c in '\u0955'..'\u0957' || c == '\u0962' || c == '\u0963'

    /** Independent vowels: अ आ इ ई उ ऊ ऋ ऌ ऍ ऎ ए ऐ ऑ ऒ ओ औ ॠ ॡ … */
    fun isIndependentVowel(c: Char) =
        c in '\u0904'..'\u0914' || c == '\u0960' || c == '\u0961' || c in '\u0972'..'\u0977'

    /** ऀ ँ ं ः — drawn as small badges. */
    fun isModifier(c: Char) = c in '\u0900'..'\u0903'

    fun isJoiner(c: Char) = c == ZWJ || c == ZWNJ

    /**
     * NFC-normalises, so precomposed nukta letters (ड़ U+095C) become ड + ़ (they are Unicode
     * composition exclusions). This makes OCR output in either form give identical results,
     * and matches the decomposed spelling used in the fakes and docs.
     */
    fun normalise(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)
}
