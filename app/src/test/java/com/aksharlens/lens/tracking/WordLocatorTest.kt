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

    /** Line and word boxes measured on Prabhat's phone photos of a worksheet (2026-12-15). */
    private fun worksheet(gardening: Float, eat: Float, express: Float, h: Float): PageText {
        var id = 0
        fun line(i: Int, top: Float, words: List<Pair<String, Pair<Float, Float>>>): TextLine {
            val ws = words.map { (t, x) -> WordBox(id++, t, NRect(x.first, top, x.second, top + h), i, Script.LATIN) }
            return TextLine(i, ws.joinToString(" ") { it.text }, NRect(ws.first().box.left, top, ws.last().box.right, top + h), ws)
        }
        return PageText(
            1,
            listOf(
                line(0, gardening, listOf("Try" to (0.32f to 0.36f), "gardening" to (0.37f to 0.43f))),
                line(1, eat, listOf("Eat" to (0.30f to 0.33f), "healthy" to (0.34f to 0.40f), "and" to (0.41f to 0.44f), "stay" to (0.42f to 0.47f), "hydrated" to (0.48f to 0.55f))),
                line(2, express, listOf("Express" to (0.31f to 0.38f), "gratitude" to (0.39f to 0.46f), "to" to (0.47f to 0.49f), "your" to (0.50f to 0.53f), "parents" to (0.54f to 0.60f))),
            ),
            0, 3468, 4624,
        )
    }

    @Test
    fun realPhotoNailJustBelowTheWordReadsIt() {
        // Photo 1: the nail's edge just under "hydrated", already touching the next line's top.
        val p = worksheet(0.396f, 0.411f, 0.435f, 0.014f)
        assertEquals("hydrated", locator.wordAbove(NPoint(0.50f, 0.432f), p)?.text)
    }

    @Test
    fun realPhotoNailOnTheWordReadsIt() {
        // Photo 2: the nail rests on "hydrated" itself (covering its lower half).
        val p = worksheet(0.429f, 0.444f, 0.466f, 0.013f)
        assertEquals("hydrated", locator.wordAbove(NPoint(0.52f, 0.448f), p)?.text)
    }
}
