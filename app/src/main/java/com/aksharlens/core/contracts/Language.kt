package com.aksharlens.core.contracts

/*
 * Matra engine contracts (Track B implements, Tracks A and C display).
 *
 * Terms
 *  - akshara: orthographic syllable, e.g. "कि", "ता", "ब", "क्ष", "त्रि", "ज्ञा".
 *  - matra: dependent vowel sign, e.g. ि ी ा ु ू े ै ो ौ ृ.
 *  - left matra: ि is WRITTEN before the consonant but SAID after it (Unicode stores it after).
 */

enum class ColourRole {
    /** Single consonant (incl. nukta forms like ड़). */
    CONSONANT,
    /** Consonant cluster joined by halant: क्ष, त्र, ज्ञ, श्र, स्त … shown as ONE block, dashed outline. */
    CONJUNCT,
    /** Dependent vowel sign. Always Soft Coral. */
    MATRA,
    /** Independent vowel letter: अ आ इ ई उ ऊ ए ऐ ओ औ ऋ. */
    INDEPENDENT_VOWEL,
    /** ं ँ ः — small badge. */
    MODIFIER,
    /** Visible halant at word end (e.g. "जगत्"). */
    HALANT,
    /** One English syllable. */
    LATIN_SYLLABLE,
    /** Punctuation such as । , . ? — never coloured, usually dropped. */
    PUNCTUATION,
}

/** Parts of one Devanagari akshara, in Unicode (logical) order. */
data class AksharaParts(
    /** The akshara exactly as written, e.g. "कि". */
    val text: String,
    /** Consonant or conjunct cluster, e.g. "क", "क्ष". Empty for an independent vowel. */
    val consonant: String,
    /** Dependent vowel sign, e.g. "ि", or null for inherent 'a'. */
    val matra: String?,
    /** Independent vowel letter, e.g. "अ", or null. */
    val independentVowel: String?,
    /** ं ँ ः in order. */
    val modifiers: List<String> = emptyList(),
    /** true when [consonant] contains a halant-joined cluster (क्ष, त्र, ज्ञ …). */
    val isConjunct: Boolean = false,
    /** true when [matra] is ि (drawn LEFT of the consonant, spoken AFTER it). */
    val hasLeftMatra: Boolean = false,
    /** Simple romanisation for the phonetic line, e.g. "ki". */
    val romanized: String = "",
)

/**
 * One coloured block in the breakdown popover.
 * Blocks are laid out in [spokenIndex] order. [writtenIndex] is where the glyph sits in print,
 * used to animate a left-side ि from its written position to its spoken position.
 */
data class Glyph(
    val text: String,
    val role: ColourRole,
    val writtenIndex: Int,
    val spokenIndex: Int,
    /** Which akshara / syllable this glyph belongs to; drives the Teal/Amber/Sage cycle. */
    val colourSlot: Int,
) {
    /** Text to draw: a standalone matra is drawn on a dotted circle (◌ि) so it never looks broken. */
    val displayText: String get() = if (role == ColourRole.MATRA) "◌$text" else text
}

data class Syllable(
    val text: String,
    /** e.g. "ki", "taa", "b", "book". */
    val phonetic: String,
    val glyphs: List<Glyph>,
    val colourSlot: Int,
)

data class DecodedWord(
    val original: String,
    val lang: Lang,
    val syllables: List<Syllable>,
    /** Empty for English. */
    val aksharas: List<AksharaParts>,
    /** e.g. "ki • taa • b". */
    val phoneticGuide: String,
) {
    val glyphs: List<Glyph> get() = syllables.flatMap { it.glyphs }.sortedBy { it.spokenIndex }
}

/** Devanagari word -> aksharas. Must handle ि, nukta, conjuncts, modifiers, ZWJ/ZWNJ. */
interface AksharaSplitter {
    fun split(word: String): List<AksharaParts>
}

/** English word -> syllables, e.g. "reading" -> ["read", "ing"]. */
interface EnglishSyllableSplitter {
    fun split(word: String): List<String>
}

/** Entry point used by the lens and other screens: detects script and returns coloured blocks. */
interface WordDecoder {
    fun decode(word: String): DecodedWord
}

/**
 * Frozen colour + motion spec for the matra engine (values from design.md).
 * Colours are ARGB so this file stays Android-free; Track C's theme exposes the same values.
 */
object MatraSpec {
    const val TEAL = 0xFF1D7A74
    const val AMBER = 0xFFF4A236
    const val SAGE = 0xFF4A9E6B
    const val CORAL = 0xFFE87A5D
    const val CHARCOAL = 0xFF1F2933
    const val WHITE = 0xFFFFFFFF

    /** Consonant / syllable blocks cycle through these by [Glyph.colourSlot]. */
    val SLOT_COLOURS: List<Long> = listOf(TEAL, AMBER, SAGE)

    /** Matras are ALWAYS coral so the child learns "coral = vowel sign". */
    const val MATRA_COLOUR = CORAL

    fun colourFor(glyph: Glyph): Long = when (glyph.role) {
        ColourRole.MATRA -> MATRA_COLOUR
        ColourRole.MODIFIER, ColourRole.HALANT -> SAGE
        ColourRole.PUNCTUATION -> CHARCOAL
        else -> SLOT_COLOURS[Math.floorMod(glyph.colourSlot, SLOT_COLOURS.size)]
    }

    const val BLOCK_SIZE_DP = 44
    const val BLOCK_RADIUS_DP = 12
    const val BLOCK_GAP_DP = 8
    const val POPOVER_ENTER_MS = 220
    const val POPOVER_EXIT_MS = 150
    /** ि slides from its written (left) slot to its spoken slot. */
    const val LEFT_MATRA_SLIDE_MS = 400
    /** Blocks appear one after another. */
    const val BLOCK_STAGGER_MS = 60
}
