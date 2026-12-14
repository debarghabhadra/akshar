package com.aksharlens.language.matra

import com.aksharlens.core.contracts.AksharaParts
import com.aksharlens.core.contracts.AksharaSplitter
import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.EnglishSyllableSplitter
import com.aksharlens.core.contracts.Glyph
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.Syllable
import com.aksharlens.core.contracts.WordDecoder
import com.aksharlens.language.akshara.DevanagariAksharaSplitter
import com.aksharlens.language.syllable.HeuristicEnglishSyllableSplitter
import java.text.Normalizer

/**
 * Real [WordDecoder] (TASKS B4): detects the script and builds the coloured blocks.
 *
 * Hindi: one [Syllable] per akshara, colourSlot = akshara index (Teal / Amber / Sage cycle).
 * Inside an akshara the glyphs are, in spoken order:
 *   consonant or conjunct (CONSONANT / CONJUNCT) or independent vowel (INDEPENDENT_VOWEL),
 *   then the matra (MATRA), then each of ं ँ ः (MODIFIER).
 * A left ि is written first, so its writtenIndex is the consonant's and the consonant moves one
 * to the right; spokenIndex keeps consonant-then-matra. A final halant akshara such as "त्" is one
 * HALANT block. Indexes run across the whole word, so किताब equals FakeWordDecoder.KITAAB.
 *
 * English: one LATIN_SYLLABLE glyph per syllable, phonetic = the syllable in lower case.
 */
class MatraWordDecoder(
    private val aksharaSplitter: AksharaSplitter = DevanagariAksharaSplitter(),
    private val syllableSplitter: EnglishSyllableSplitter = HeuristicEnglishSyllableSplitter(),
) : WordDecoder {

    override fun decode(word: String): DecodedWord {
        val clean = cleanWord(word)
        return if (isDevanagari(clean)) decodeHindi(clean) else decodeEnglish(clean)
    }

    private fun decodeHindi(clean: String): DecodedWord {
        val aksharas = aksharaSplitter.split(clean)
        var index = 0
        val syllables = aksharas.mapIndexed { slot, a ->
            val glyphs = glyphsFor(a, startIndex = index, slot = slot)
            index += glyphs.size
            Syllable(a.text, a.romanized, glyphs, slot)
        }
        return DecodedWord(
            original = clean,
            lang = Lang.HINDI,
            syllables = syllables,
            aksharas = aksharas,
            phoneticGuide = aksharas.joinToString(SEPARATOR) { it.romanized },
        )
    }

    private fun decodeEnglish(clean: String): DecodedWord {
        val parts = syllableSplitter.split(clean)
        val syllables = parts.mapIndexed { i, p ->
            Syllable(p, p.lowercase(), listOf(Glyph(p, ColourRole.LATIN_SYLLABLE, i, i, i)), i)
        }
        return DecodedWord(clean, Lang.ENGLISH, syllables, emptyList(), syllables.joinToString(SEPARATOR) { it.phonetic })
    }

    companion object {
        const val SEPARATOR = " • "

        fun glyphsFor(a: AksharaParts, startIndex: Int, slot: Int): List<Glyph> {
            // Spoken order first.
            data class G(val text: String, val role: ColourRole)
            val spoken = mutableListOf<G>()
            when {
                a.independentVowel != null -> spoken += G(a.independentVowel!!, ColourRole.INDEPENDENT_VOWEL)
                a.consonant.endsWith(HALANT) -> spoken += G(a.consonant, ColourRole.HALANT)
                a.consonant.isNotEmpty() ->
                    spoken += G(a.consonant, if (a.isConjunct) ColourRole.CONJUNCT else ColourRole.CONSONANT)
            }
            a.matra?.let { spoken += G(it, ColourRole.MATRA) }
            a.modifiers.forEach { spoken += G(it, ColourRole.MODIFIER) }

            return spoken.mapIndexed { i, g ->
                val written = when {
                    !a.hasLeftMatra -> i
                    g.role == ColourRole.MATRA -> 0 // ि drawn first
                    i == 0 -> 1 // consonant moves right of it
                    else -> i
                }
                Glyph(g.text, g.role, writtenIndex = startIndex + written, spokenIndex = startIndex + i, colourSlot = slot)
            }
        }

        /** Trims spaces, dandas, quotes and punctuation from both ends; drops ZWJ/ZWNJ; NFC. */
        fun cleanWord(word: String): String {
            val n = Normalizer.normalize(word, Normalizer.Form.NFC).replace(ZWJ, "").replace(ZWNJ, "")
            return n.trim { !it.isLetter() && !isDevanagariMark(it) }
        }

        fun isDevanagari(s: String) = s.any { it in '\u0900'..'\u097F' }

        private fun isDevanagariMark(c: Char) =
            c in '\u0900'..'\u0963' && c !in '\u0964'..'\u0965' // letters + signs, not । ॥

        private const val HALANT = '\u094D'
        private const val ZWJ = "\u200D"
        private const val ZWNJ = "\u200C"
    }
}
