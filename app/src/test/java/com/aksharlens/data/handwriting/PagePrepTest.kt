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

    /** Two written lines on an 800 x 800 page, the whole page turned so the lines slope [deg] degrees. */
    private fun turnedPage(deg: Double): Pair<IntArray, IntArray> {
        val r = Math.toRadians(deg); val c = kotlin.math.cos(r); val sn = kotlin.math.sin(r)
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (line in listOf(330, 460)) for (x in 150 until 650) for (dy in 0 until 30 step 3) {
            if ((x / 25) % 4 == 3) continue
            val px = x - 400.0; val py = line + dy - 400.0
            xs += (400 + px * c - py * sn).toInt(); ys += (400 + px * sn + py * c).toInt()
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

    /** A 100 x 80 photo: dark desk (40) round a sheet (x 20..79, y 10..69) whose right half fades into a soft shadow. */
    private fun shadowedSheet(): IntArray = IntArray(100 * 80) { i ->
        val x = i % 100; val y = i / 100
        if (x in 20..79 && y in 10..69) (230 - maxOf(0, x - 50) * 3).coerceAtLeast(140) else 40
    }

    @Test fun paperGrowsThroughAShadowButNotOntoTheDesk() {
        val v = shadowedSheet()
        val inside = PagePrep.grow(v, 100, 80, 30 * 100 + 30, PagePrep.GROW_STEP, PagePrep.GROW_FLOOR)
        assertTrue("shadowed corner of the sheet is paper", inside[60 * 100 + 78])
        assertTrue("bright part is paper", inside[15 * 100 + 25])
        assertTrue("desk is not paper", !inside[5 * 100 + 5] && !inside[40 * 100 + 90])
        assertEquals(60 * 60, inside.count { it })
    }

    @Test fun aSharpStepStopsTheGrowing() {
        // two bright halves split by a jump of 30: only the seed's half grows
        val v = IntArray(40 * 10) { if (it % 40 < 20) 220 else 190 }
        val inside = PagePrep.grow(v, 40, 10, 5, PagePrep.GROW_STEP, PagePrep.GROW_FLOOR)
        assertEquals(200, inside.count { it })
        assertEquals(0, PagePrep.grow(v, 40, 10, -1, 4, 0.45).count { it })
    }

    @Test fun findsLinesWhicheverWayRoundThePageWasPhotographed() {
        // sideways (about 90°) and steep (35°, -60°) pages; the wide search covers every angle
        for (deg in listOf(88.0, -35.0, -60.0, 35.0)) {
            val (xs, ys) = turnedPage(deg)
            val a = PagePrep.bestAngleWide(xs, ys, 800, 800)
            val d = ((a - deg) % 180 + 540) % 180 // same line direction, either way up
            assertTrue("slope $deg read as $a", d <= 1.0 || d >= 179.0)
        }
        val (xs, ys) = turnedPage(0.0)
        assertEquals(0.0, PagePrep.bestAngleWide(xs, ys, 800, 800), 0.0)
        assertEquals(0.0, PagePrep.bestAngleWide(IntArray(0), IntArray(0), 800, 600), 0.0)
    }

    private fun pt(x: Double, y: Double) = doubleArrayOf(x, y)

    @Test fun aSlantedPageIsFlattenedButASquarePageOrOneRunningOffThePhotoIsNot() {
        // far edge shorter: photographed from below the page
        val slanted = PagePrep.orderCorners(listOf(pt(900.0, 150.0), pt(200.0, 150.0), pt(80.0, 1100.0), pt(1020.0, 1100.0)))
        assertEquals(200.0, slanted[0][0], 0.0); assertEquals(1020.0, slanted[2][0], 0.0)
        assertTrue(PagePrep.worthFlattening(slanted, 1200, 1300))
        val square = PagePrep.orderCorners(listOf(pt(100.0, 100.0), pt(1000.0, 102.0), pt(998.0, 1200.0), pt(102.0, 1198.0)))
        assertTrue(!PagePrep.worthFlattening(square, 1200, 1300))
        val offPhoto = PagePrep.orderCorners(listOf(pt(0.0, 150.0), pt(900.0, 150.0), pt(1020.0, 1100.0), pt(80.0, 1100.0)))
        assertTrue(!PagePrep.worthFlattening(offPhoto, 1200, 1300))
    }
}
