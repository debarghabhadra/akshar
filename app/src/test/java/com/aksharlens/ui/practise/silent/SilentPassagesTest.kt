package com.aksharlens.ui.practise.silent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Silent Reading passages: several per language, each with paragraphs, short enough to fit. */
class SilentPassagesTest {
    private val all = HINDI_PASSAGES + ENGLISH_PASSAGES
    private val banned = Regex("wrong|incorrect|fail|test|score|dyslexia|diagnosis", RegexOption.IGNORE_CASE)

    @Test
    fun severalPassagesInEachLanguage() {
        assertTrue(HINDI_PASSAGES.size >= 10)
        assertTrue(ENGLISH_PASSAGES.size >= 10)
        assertEquals(HINDI_PASSAGES.size, HINDI_PASSAGES.map { it.title }.distinct().size)
        assertEquals(ENGLISH_PASSAGES.size, ENGLISH_PASSAGES.map { it.title }.distinct().size)
        assertTrue(HINDI_PASSAGES.all { p -> p.lines.all { l -> l.any { it in '\u0900'..'\u097F' } } })
        assertTrue(ENGLISH_PASSAGES.all { p -> p.lines.all { l -> l.none { it in '\u0900'..'\u097F' } } })
    }

    @Test
    fun everyPassageHasParagraphsAndFitsOnScreen() {
        for (p in all) {
            // Two or three pages (one paragraph each): more reading gives Ollie more to go on.
            assertTrue(p.title, p.paragraphs.size in 2..3)
            assertTrue(p.title, p.paragraphs.all { it.isNotEmpty() && it.all { l -> l.isNotBlank() } })
            // Each page fits the fixed rows of the card, so it never scrolls away from calibration.
            assertTrue(p.title, p.paragraphs.all { it.size <= SILENT_ROWS })
            assertTrue(p.title, p.lines.size in 8..12)
            // Short lines, so the text can be very big and one word back is a visible jump.
            p.lines.forEach { l -> assertTrue(l, l.split(' ').size <= 5) }
        }
    }

    @Test
    fun theOriginalPassageIsStillFirst() {
        assertEquals("स्कूल", HINDI_PASSAGES[0].title)
        assertEquals("School", ENGLISH_PASSAGES[0].title)
    }

    @Test
    fun rotationNeverRepeatsARecentPassage() {
        val count = 12
        var recent = emptyList<Int>()
        val random = kotlin.random.Random(7)
        val seen = mutableSetOf<Int>()
        repeat(60) {
            val next = PassageRotation.next(count, recent, random)
            assertTrue(next in 0 until count)
            assertFalse("$next came back too soon", next in recent)
            seen += next
            recent = PassageRotation.remember(recent, next, count)
            assertTrue(recent.size <= count / 2)
        }
        assertEquals("every passage comes up", count, seen.size)
        assertEquals(listOf(3, 1, 4), PassageRotation.decode(PassageRotation.encode(listOf(3, 1, 4))))
        assertEquals(emptyList<Int>(), PassageRotation.decode(null))
        assertEquals(0, PassageRotation.next(1, listOf(0)))
    }

    @Test
    fun linesAndParagraphStartsLineUp() {
        val p = SilentPassage("x", listOf(listOf("a", "b", "c"), listOf("d"), listOf("e", "f")))
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), p.lines)
        assertEquals(listOf(0, 3, 4), p.paragraphStarts)
        for (q in all) q.paragraphStarts.forEachIndexed { i, s -> assertEquals(q.paragraphs[i][0], q.lines[s]) }
    }

    @Test
    fun childSafeWords() {
        for (p in all) (p.lines + p.title).forEach { assertFalse(it, banned.containsMatchIn(it)) }
    }

    @Test
    fun lineFractionsFollowTheMeasuredGaps() {
        // Lines 64 px apart, with an extra 46 px paragraph gap before the third line.
        val c = mapOf(0 to 100f, 1 to 164f, 2 to 274f, 3 to 338f)
        val f = lineFractions(c, 4)
        assertEquals(4, f.size)
        assertEquals(0f, f[0], 1e-4f)
        assertEquals(64f / 238f, f[1], 1e-4f)
        assertEquals(174f / 238f, f[2], 1e-4f)
        assertEquals(1f, f[3], 1e-4f)
        // Not all measured, or no height: fall back to evenly spaced lines.
        assertTrue(lineFractions(mapOf(0 to 1f, 1 to 2f), 4).isEmpty())
        assertTrue(lineFractions(mapOf(0 to 5f, 1 to 5f), 2).isEmpty())
        assertTrue(lineFractions(emptyMap(), 1).isEmpty())
    }
}

/** The rows the eye tracker follows, from the measured layout (a long line can wrap). */
class SilentRowsTest {
    @Test
    fun wrappedLineBecomesTwoRowsOfTheSameLine() {
        val rows = listOf(
            RowGeom(0, "It was early", 300f, 100f),
            RowGeom(0, "in the morning.", 340f, 160f),
            RowGeom(1, "The class was quiet.", 420f, 240f),
        )
        val t = trackRows(rows, leftPx = 60f, rightPx = 460f)!!
        assertEquals(listOf("It was early", "in the morning.", "The class was quiet."), t.texts)
        assertEquals(listOf(0, 0, 1), t.rowLine)
        assertEquals(listOf(0.6f, 0.7f, 0.9f), t.lineEnds)
        assertEquals(listOf(0f, 60f / 140f, 1f), t.lineY)
    }

    @Test
    fun nothingMeasuredMeansTheOldWay() {
        assertEquals(null, trackRows(emptyList(), 0f, 100f))
        assertEquals(null, trackRows(listOf(RowGeom(0, "a", 1f, 1f)), 50f, 50f))
    }
}
