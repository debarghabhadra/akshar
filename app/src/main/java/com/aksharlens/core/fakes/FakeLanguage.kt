package com.aksharlens.core.fakes

import com.aksharlens.core.contracts.AksharaParts
import com.aksharlens.core.contracts.AksharaSplitter
import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.EnglishSyllableSplitter
import com.aksharlens.core.contracts.Glyph
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.Syllable
import com.aksharlens.core.contracts.WordDecoder

/**
 * Canned decoder for the demo words, plus a naive fallback (one block per character).
 * Good enough for Tracks A and C to build UI. Track B replaces it with the real engine.
 */
class FakeWordDecoder : WordDecoder {
    override fun decode(word: String): DecodedWord {
        val clean = word.trim().trimEnd('।', '.', ',', '?', '!')
        CANNED[clean]?.let { return it }
        val isHindi = clean.any { it in 'ऀ'..'ॿ' }
        val lang = if (isHindi) Lang.HINDI else Lang.ENGLISH
        val syllables = clean.mapIndexed { i, c ->
            val role = if (isHindi) ColourRole.CONSONANT else ColourRole.LATIN_SYLLABLE
            Syllable(c.toString(), c.toString(), listOf(Glyph(c.toString(), role, i, i, i)), i)
        }
        return DecodedWord(clean, lang, syllables, emptyList(), clean.toList().joinToString(" • "))
    }

    companion object {
        /** किताब -> क ि | त ा | ब  (ि is written at index 0 but spoken at index 1). */
        val KITAAB = DecodedWord(
            original = "किताब",
            lang = Lang.HINDI,
            syllables = listOf(
                Syllable(
                    "कि", "ki",
                    listOf(
                        Glyph("क", ColourRole.CONSONANT, writtenIndex = 1, spokenIndex = 0, colourSlot = 0),
                        Glyph("ि", ColourRole.MATRA, writtenIndex = 0, spokenIndex = 1, colourSlot = 0),
                    ),
                    0,
                ),
                Syllable(
                    "ता", "taa",
                    listOf(
                        Glyph("त", ColourRole.CONSONANT, 2, 2, 1),
                        Glyph("ा", ColourRole.MATRA, 3, 3, 1),
                    ),
                    1,
                ),
                Syllable("ब", "b", listOf(Glyph("ब", ColourRole.CONSONANT, 4, 4, 2)), 2),
            ),
            aksharas = listOf(
                AksharaParts("कि", "क", "ि", null, hasLeftMatra = true, romanized = "ki"),
                AksharaParts("ता", "त", "ा", null, romanized = "taa"),
                AksharaParts("ब", "ब", null, null, romanized = "b"),
            ),
            phoneticGuide = "ki • taa • b",
        )

        val PADH = DecodedWord(
            original = "पढ़",
            lang = Lang.HINDI,
            syllables = listOf(
                Syllable("प", "pa", listOf(Glyph("प", ColourRole.CONSONANT, 0, 0, 0)), 0),
                Syllable("ढ़", "dh", listOf(Glyph("ढ़", ColourRole.CONSONANT, 1, 1, 1)), 1),
            ),
            aksharas = listOf(
                AksharaParts("प", "प", null, null, romanized = "pa"),
                AksharaParts("ढ़", "ढ़", null, null, romanized = "dh"),
            ),
            phoneticGuide = "pa • dh",
        )

        val BOOK = DecodedWord(
            original = "book",
            lang = Lang.ENGLISH,
            syllables = listOf(Syllable("book", "book", listOf(Glyph("book", ColourRole.LATIN_SYLLABLE, 0, 0, 0)), 0)),
            aksharas = emptyList(),
            phoneticGuide = "book",
        )

        val CANNED: Map<String, DecodedWord> = mapOf("किताब" to KITAAB, "पढ़" to PADH, "book" to BOOK)
    }
}

class FakeAksharaSplitter : AksharaSplitter {
    override fun split(word: String): List<AksharaParts> =
        FakeWordDecoder.CANNED[word]?.aksharas
            ?: word.map { AksharaParts(it.toString(), it.toString(), null, null) }
}

class FakeEnglishSyllableSplitter : EnglishSyllableSplitter {
    override fun split(word: String): List<String> = listOf(word)
}
