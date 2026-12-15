package com.aksharlens.lens.tracking

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.Script
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.fakes.DemoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** TESTING.md §1.3 "WordLocatorTest". */
class WordLocatorTest {
    private val page = DemoPage.page
    private val locator = AboveFingerWordLocator()

    private fun under(w: WordBox, gap: Float = 0.03f) = NPoint(w.box.centerX, w.box.bottom + gap)

    @Test
    fun fingertipUnderEachWordPicksThatWord() {
        for (line in page.lines) for (w in line.words) {
            assertEquals("under ${w.text}", w.id, locator.wordAbove(under(w), page)?.id)
        }
    }

    @Test
    fun betweenTwoLinesPicksTheUpper() {
        val upper = page.lines[1]
        val lower = page.lines[2]
        val y = (upper.box.bottom + lower.box.top) / 2f
        assertEquals(upper.index, locator.lineFor(NPoint(0.5f, y), page)?.index)
    }

    @Test
    fun tipSlightlyIntoTheLineStillMeansThatLine() {
        val line = page.lines[1]
        val y = line.box.bottom - 0.2f * line.box.height
        assertEquals(line.index, locator.lineFor(NPoint(0.5f, y), page)?.index)
    }

    @Test
    fun tipOnTheUpperHalfOfALineMeansTheLineAbove() {
        val line = page.lines[2]
        val y = line.box.top + 0.2f * line.box.height
        assertEquals(page.lines[1].index, locator.lineFor(NPoint(0.5f, y), page)?.index)
    }

    @Test
    fun farBelowAllLinesIsNull() {
        assertNull(locator.wordAbove(NPoint(0.5f, 0.98f), page))
    }

    @Test
    fun aboveTheFirstLineIsNull() {
        assertNull(locator.wordAbove(NPoint(0.5f, 0.05f), page))
    }

    @Test
    fun firstAndLastWordOfALine() {
        val line = page.lines[1]
        val first = line.words.first()
        val last = line.words.last()
        assertEquals(first.id, locator.wordAbove(NPoint(first.box.left - 0.03f, line.box.bottom + 0.02f), page)?.id)
        assertEquals(last.id, locator.wordAbove(NPoint(last.box.right + 0.03f, line.box.bottom + 0.02f), page)?.id)
    }

    @Test
    fun farLeftOfTheLineIsNull() {
        val line = page.lines[1]
        assertNull(locator.wordAbove(NPoint(line.box.left - 0.2f, line.box.bottom + 0.02f), page))
    }

    @Test
    fun gapBetweenWordsPicksTheNearerWord() {
        val words = listOf(
            WordBox(0, "a", NRect(0.10f, 0.40f, 0.20f, 0.45f), 0, Script.LATIN),
            WordBox(1, "b", NRect(0.40f, 0.40f, 0.50f, 0.45f), 0, Script.LATIN),
        )
        val p = PageText(1, listOf(TextLine(0, "a b", NRect(0.10f, 0.40f, 0.50f, 0.45f), words)), 0, 100, 100)
        assertEquals(0, locator.wordAbove(NPoint(0.25f, 0.47f), p)?.id)
        assertEquals(1, locator.wordAbove(NPoint(0.36f, 0.47f), p)?.id)
    }

    @Test
    fun closeLinesPickTheNearestAbove() {
        // Tight line spacing (small print).
        fun line(i: Int, top: Float) = TextLine(
            i, "w$i", NRect(0.1f, top, 0.9f, top + 0.02f),
            listOf(WordBox(i, "w$i", NRect(0.1f, top, 0.9f, top + 0.02f), i, Script.LATIN)),
        )
        val p = PageText(1, listOf(line(0, 0.30f), line(1, 0.33f), line(2, 0.36f)), 0, 100, 100)
        assertEquals(1, locator.lineFor(NPoint(0.5f, 0.355f), p)?.index)
    }
}
