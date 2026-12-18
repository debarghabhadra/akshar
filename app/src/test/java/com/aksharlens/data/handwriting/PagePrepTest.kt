package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.tan

class PagePrepTest {
    /** Two written lines of ink dots sloping [deg] degrees down to the right on a 800 x 600 page. */
    private fun page(deg: Double): Pair<IntArray, IntArray> {
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (line in listOf(200, 330)) for (x in 100 until 700) for (dy in 0 until 30 step 3) {
            if ((x / 25) % 4 == 3) continue // spaces between words
            xs += x; ys += (line + dy + (x - 400) * tan(Math.toRadians(deg))).toInt()
        }
        return xs.toIntArray() to ys.toIntArray()
    }

    @Test fun findsTheSlopeOfTheLines() {
        for (deg in listOf(10.0, -7.5, 15.0)) {
            val (xs, ys) = page(deg)
            val a = PagePrep.bestAngle(xs, ys, 800, 600)
            assertTrue("slope $deg read as $a", kotlin.math.abs(a - deg) <= 1.0)
        }
    }

    @Test fun levelLinesAreLeftAlone() {
        val (xs, ys) = page(0.0)
        assertEquals(0.0, PagePrep.bestAngle(xs, ys, 800, 600), 0.0)
        assertEquals(0.0, PagePrep.bestAngle(IntArray(0), IntArray(0), 800, 600), 0.0)
    }

    @Test fun sureLettersScoreAboveScraps() {
        fun w(vararg p: Double) = ReadWord("x", p.map { ReadLetter('a', it, 0.0) }, p.min(), false, 0, 1)
        val clean = listOf(w(0.95, 0.97, 0.99), w(0.92, 0.6))
        val scraps = listOf(w(0.3), w(0.4, 0.95), w(0.2, 0.1))
        assertTrue(PagePrep.score(clean) > PagePrep.score(scraps))
        assertEquals(4.0, PagePrep.score(clean), 1e-9)
    }

    @Test fun digitsInsideWordsBecomeLetters() {
        fun letters(s: String) = s.map { ReadLetter(it, 0.9, 0.0) }
        fun fixed(s: String) = LineAssembler.fixDigits(letters(s)).joinToString("") { it.letter.toString() }
        assertEquals("zoo", fixed("z00"))
        assertEquals("ball", fixed("ba11"))
        assertEquals("10", fixed("10"))
        assertEquals("2024", fixed("2024"))
        assertEquals("dog", fixed("dog"))
    }
}
