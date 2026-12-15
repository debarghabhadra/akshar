package com.aksharlens.lens.ocr

import com.aksharlens.core.contracts.Script
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPageBuilderTest {
    private fun w(t: String, l: Int, top: Int, r: Int, b: Int) = OcrWord(t, l, top, r, b)

    @Test
    fun linesAreSortedTopToBottomAndWordsLeftToRight() {
        val lines = listOf(
            OcrLine(listOf(w("book.", 500, 400, 640, 440), w("The", 100, 400, 200, 440))),
            OcrLine(listOf(w("वह", 100, 200, 180, 250), w("किताब", 200, 200, 360, 250))),
        )
        val page = OcrPageBuilder.build(7, lines, 1000, 2000, 123)
        assertEquals(listOf("वह किताब", "The book."), page.lines.map { it.text })
        assertEquals(listOf(0, 1), page.lines.map { it.index })
        assertEquals(listOf(0, 1, 2, 3), page.words.map { it.id })
        assertEquals(1, page.words[3].lineIndex)
        assertEquals(1000, page.imageWidth)
        assertEquals(123, page.recognizedAtMs)
    }

    @Test
    fun boxesAreNormalised() {
        val page = OcrPageBuilder.build(1, listOf(OcrLine(listOf(w("घर", 100, 200, 300, 400)))), 1000, 2000, 0)
        val b = page.words.single().box
        assertEquals(0.1f, b.left, 1e-6f)
        assertEquals(0.1f, b.top, 1e-6f)
        assertEquals(0.3f, b.right, 1e-6f)
        assertEquals(0.2f, b.bottom, 1e-6f)
        assertEquals(b, page.lines.single().box)
    }

    @Test
    fun blankAndDegenerateWordsAreDropped() {
        val page = OcrPageBuilder.build(
            1,
            listOf(OcrLine(listOf(w(" ", 0, 0, 10, 10), w("x", 5, 5, 5, 9))), OcrLine(emptyList())),
            100, 100, 0,
        )
        assertTrue(page.isEmpty)
    }

    @Test
    fun scriptPerWord() {
        assertEquals(Script.DEVANAGARI, OcrPageBuilder.scriptOf("पढ़"))
        assertEquals(Script.LATIN, OcrPageBuilder.scriptOf("book."))
        assertEquals(Script.MIXED, OcrPageBuilder.scriptOf("aक"))
        assertEquals(Script.UNKNOWN, OcrPageBuilder.scriptOf("123।"))
    }
}
