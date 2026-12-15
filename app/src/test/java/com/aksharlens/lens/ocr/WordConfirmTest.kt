package com.aksharlens.lens.ocr

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.Script
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordConfirmTest {
    private val dict by lazy { EnglishWords.parse(File("src/main/assets/dict/en_words.txt").readText()) }
    private val locator = AboveFingerWordLocator()

    @Test
    fun bundledListKnowsTextbookWordsAndNotFragments() {
        assertTrue(dict.size > 100_000)
        for (w in listOf("hydrated", "personal", "detect", "company", "celebrity", "party", "with", "going")) {
            assertTrue(w, dict.contains(w))
        }
        for (w in listOf("etect", "ydrated", "ersonal", "tect", "")) assertFalse(w, dict.contains(w))
    }

    @Test
    fun fragmentsAndMisreadsAreNotWords() {
        for (w in listOf("PERSONAL", "Hydrated,", "\"going", "don't", "isn't", "well-known", "a", "I", "Ravi", "Delhi", "किताब", "घर", "पढ़ना")) {
            assertTrue(w, WordCheck.isWord(w, dict))
        }
        for (w in listOf("etect", "e", "tect", "ERSONAL", "ydrated", "h3llo", "--", "ि", "िताब", "्र", "Xq")) {
            assertFalse(w, WordCheck.isWord(w, dict))
        }
    }

    // The strip: x 0.2..0.8, y 0.36..0.54 of the frame. Two lines of words, in strip coordinates.
    private val strip = NRect(0.2f, 0.36f, 0.8f, 0.54f)

    private fun stripPage(vararg lines: List<Pair<String, NRect>>): PageText {
        var id = 0
        return PageText(
            pageId = 0,
            lines = lines.mapIndexed { i, ws ->
                val words = ws.map { (t, b) -> WordBox(id++, t, b, i, Script.LATIN) }
                TextLine(i, words.joinToString(" ") { it.text }, NRect(words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom }), words)
            },
            recognizedAtMs = 0, imageWidth = 1000, imageHeight = 300,
        )
    }

    private fun original(text: String, box: NRect) = WordBox(42, text, box, 3, Script.LATIN)

    @Test
    fun theWordReallyUnderTheFingerWinsOverADriftedPageWord() {
        // Page tracking drifted: the page says "detect" (a line up) but the strip shows the
        // nail on "PERSONAL". Finger at frame (0.5, 0.5) -> strip (0.5, 0.778).
        val crop = stripPage(
            listOf("to" to NRect(0.1f, 0.2f, 0.2f, 0.35f), "detect" to NRect(0.25f, 0.2f, 0.55f, 0.35f)),
            listOf("PERSONAL" to NRect(0.35f, 0.6f, 0.7f, 0.82f)),
        )
        val out = WordConfirm.choose(crop, strip, NPoint(0.5f, 0.5f), original("detect", NRect(0.35f, 0.40f, 0.52f, 0.43f)), locator, dict)
        assertEquals("PERSONAL", out.word?.text)
        assertEquals(42, out.word?.id) // keeps the dwell's id so the card is not closed at once
        assertTrue(out.drifted)
        // Box is in frame coordinates.
        assertEquals(0.2f + 0.35f * 0.6f, out.word!!.box.left, 1e-4f)
    }

    @Test
    fun aFragmentIsNeverShown() {
        val crop = stripPage(listOf("etect" to NRect(0.35f, 0.6f, 0.7f, 0.82f)))
        val out = WordConfirm.choose(crop, strip, NPoint(0.5f, 0.5f), original("etect", NRect(0.41f, 0.468f, 0.62f, 0.507f)), locator, dict)
        assertNull(out.word)
    }

    @Test
    fun aFragmentOfThePageWordShowsTheWholeWord() {
        // The nail hides the "d": the strip reads "etect", the page (sharper photo) "detect".
        val crop = stripPage(listOf("etect" to NRect(0.38f, 0.6f, 0.7f, 0.82f)))
        val out = WordConfirm.choose(crop, strip, NPoint(0.5f, 0.5f), original("detect", NRect(0.41f, 0.468f, 0.62f, 0.507f)), locator, dict)
        assertEquals("detect", out.word?.text)
        assertFalse(out.drifted)
    }

    @Test
    fun samePlaceKeepsTheSharperPageSpelling() {
        val crop = stripPage(listOf("hydrafed" to NRect(0.35f, 0.6f, 0.7f, 0.82f)))
        val out = WordConfirm.choose(crop, strip, NPoint(0.5f, 0.5f), original("hydrated", NRect(0.41f, 0.468f, 0.62f, 0.507f)), locator, dict)
        assertEquals("hydrated", out.word?.text)
    }

    @Test
    fun wordsCutByTheStripEdgeAreIgnored() {
        // "ydrated" is cut by the strip's left edge; the finger is near it.
        val crop = stripPage(listOf("ydrated" to NRect(0.0f, 0.6f, 0.3f, 0.82f), "water" to NRect(0.6f, 0.6f, 0.8f, 0.82f)))
        val mapped = WordConfirm.toFrame(crop, strip)
        assertEquals(listOf("water"), mapped.words.map { it.text })
    }

    @Test
    fun nothingReadFallsBackToThePageWordOnlyIfItIsAWord() {
        val ok = WordConfirm.choose(null, strip, NPoint(0.5f, 0.5f), original("going", NRect(0.4f, 0.46f, 0.6f, 0.5f)), locator, dict)
        assertEquals("going", ok.word?.text)
        val junk = WordConfirm.choose(null, strip, NPoint(0.5f, 0.5f), original("etect", NRect(0.4f, 0.46f, 0.6f, 0.5f)), locator, dict)
        assertNull(junk.word)
    }

    @Test
    fun cropStaysInsideTheFrame() {
        val r = WordConfirm.cropAround(NPoint(0.05f, 0.05f))
        assertEquals(0f, r.left, 0f)
        assertEquals(0f, r.top, 0f)
        assertTrue(r.right <= 1f && r.bottom <= 1f)
    }
}
