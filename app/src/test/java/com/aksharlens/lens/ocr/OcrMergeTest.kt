package com.aksharlens.lens.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrMergeTest {
    /** One line of words, each 100 px wide, starting at x = 0, between [top] and [top] + 40. */
    private fun line(top: Int, vararg words: String, left: Int = 0) =
        OcrLine(words.mapIndexed { i, w -> OcrWord(w, left + i * 110, top, left + i * 110 + 100, top + 40) })

    private fun text(lines: List<OcrLine>) = lines.map { l -> l.words.joinToString(" ") { it.text } }

    @Test fun hindiOnlyPageNeedsNoEnglishPass() {
        assertFalse(OcrMerge.hasEnglish(listOf(line(0, "मेरा", "नाम"), line(60, "१२", "।"))))
        assertTrue(OcrMerge.hasEnglish(listOf(line(0, "मेरा"), line(60, "The", "dog"))))
    }

    @Test fun englishLineComesFromTheLatinPass() {
        val deva = listOf(line(0, "The", "bog", "ran"))
        val latin = listOf(line(2, "The", "dog", "ran"))
        assertEquals(listOf("The dog ran"), text(OcrMerge.merge(deva, latin)))
    }

    @Test fun hindiLineIsKeptAndLatinJunkOnItIsDropped() {
        val deva = listOf(line(0, "मेरा", "नाम"), line(60, "The", "cat"))
        val latin = listOf(line(0, "Hcrl", "TIH"), line(61, "The", "cat."))
        assertEquals(listOf("मेरा नाम", "The cat."), text(OcrMerge.merge(deva, latin)))
    }

    @Test fun mixedLineStaysFromTheDevanagariPass() {
        val deva = listOf(line(0, "मेरा", "pen"))
        val latin = listOf(line(0, "Hcrl", "pen"))
        assertEquals(listOf("मेरा pen"), text(OcrMerge.merge(deva, latin)))
    }

    @Test fun englishLineTheFirstPassMissedIsAdded() {
        val deva = listOf(line(0, "मेरा", "नाम"))
        val latin = listOf(line(120, "Read", "aloud"))
        assertEquals(listOf("मेरा नाम", "Read aloud"), text(OcrMerge.merge(deva, latin)))
    }

    @Test fun nonEnglishLatinLineIsNotAdded() {
        val deva = listOf(line(0, "The", "dog"))
        val latin = listOf(line(0, "The", "dog"), line(200, "12", "..."))
        assertEquals(listOf("The dog"), text(OcrMerge.merge(deva, latin)))
    }

    @Test fun englishLineWithNoLatinMatchIsKept() {
        val deva = listOf(line(0, "The", "dog"))
        assertEquals(listOf("The dog"), text(OcrMerge.merge(deva, emptyList())))
    }

    @Test fun oneDevanagariLineSplitIntoTwoLatinLinesKeepsBoth() {
        val deva = listOf(line(0, "The", "dog", "ran", "home"))
        val latin = listOf(line(0, "The", "dog"), line(0, "ran", "home", left = 220))
        assertEquals(listOf("The dog", "ran home"), text(OcrMerge.merge(deva, latin)))
    }

    @Test fun linesFarApartAreNotTheSame() {
        assertFalse(OcrMerge.sameLine(line(0, "a"), line(30, "a")))  // 10 of 40 px shared
        assertTrue(OcrMerge.sameLine(line(0, "a"), line(20, "a")))   // half shared
        assertFalse(OcrMerge.sameLine(line(0, "a"), line(0, "a", left = 500)))
    }
}
