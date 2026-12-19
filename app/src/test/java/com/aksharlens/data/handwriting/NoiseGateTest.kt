package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoiseGateTest {
    private fun w(text: String, p: Double = 0.95) =
        ReadWord(text, text.map { ReadLetter(it, p, 0.0) }, p, p >= LineAssembler.SURE_P, 0, 10)

    private fun line(ink: Double, vararg words: ReadWord, paper: Double = 235.0) = NoiseGate.Line(ink, paper, words.toList())

    @Test fun realLinesAreKept() {
        val lines = listOf(
            line(45.0, w("i"), w("liek"), w("goeng", 0.8), w("to", 0.7)),
            line(52.0, w("my"), w("mathar"), w("likez", 0.6)),
        )
        assertEquals(lines.map { it.words }, NoiseGate.filter(lines))
    }

    @Test fun faintLinesAreShadowsNotWriting() {
        // a shadow or the paper's edge, read as "cyai" and "ismmt": grey, not ink
        val kept = NoiseGate.filter(listOf(
            line(73.0, w("i"), w("liek"), w("goeng")),
            line(72.0, w("my"), w("mathar"), w("likez")),
            line(159.0, w("cyai", 0.66)),
            line(167.0, w("ismmt", 0.31), w("oo", 0.4)),
        ))
        assertEquals(3, kept[0].size); assertEquals(3, kept[1].size)
        assertTrue(kept[2].isEmpty()); assertTrue(kept[3].isEmpty())
    }

    @Test fun pencilPagesKeepTheirLinesWhenPrintIsDarker() {
        // a typed heading in black over a page written in grey pencil: the pencil lines stay
        val kept = NoiseGate.filter(listOf(
            line(10.0, w("student"), w("girl")),
            line(110.0, w("the"), w("cat"), w("in")),
            line(118.0, w("was"), w("sad")),
            line(105.0, w("the"), w("hat"), w("flew")),
        ))
        assertTrue(kept.all { it.isNotEmpty() })
    }

    @Test fun aLoneUnsureMarkIsDropped() {
        val kept = NoiseGate.filter(listOf(
            line(45.0, w("i"), w("like"), w("dogs")),
            line(60.0, w("i", 0.57)),   // a stray stroke at the page edge
            line(50.0, w("zoo", 0.6)),  // three letters: a real short line stays
            line(50.0, w("ok")),        // read with confidence: stays
        ))
        assertTrue(kept[1].isEmpty())
        assertEquals(listOf("zoo"), kept[2].map { it.literal })
        assertEquals(listOf("ok"), kept[3].map { it.literal })
    }

    @Test fun lowContrastPagesAreLeftAlone() {
        val lines = listOf(line(200.0, w("a"), w("b")), line(225.0, w("c"), w("d")))
        assertEquals(lines.map { it.words }, NoiseGate.filter(lines))
        assertTrue(NoiseGate.filter(emptyList()).isEmpty())
    }

    @Test fun inkAndPaperAreThePercentiles() {
        val px = ByteArray(1000) { if (it < 50) 40 else (230).toByte() }
        val (ink, paper) = NoiseGate.inkAndPaper(px)
        assertEquals(40.0, ink, 0.0); assertEquals(230.0, paper, 0.0)
    }
}
