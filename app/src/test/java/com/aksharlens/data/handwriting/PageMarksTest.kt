package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMarksTest {
    /** A page of separate shapes; each shape is a list of filled rectangles (x, y, w, h) and gets its own label. */
    private class Page(val w: Int, val h: Int) {
        val labels = IntArray(w * h)
        val shapes = ArrayList<List<IntArray>>()
        fun add(vararg rects: IntArray): Int {
            shapes += rects.toList()
            val id = shapes.size
            for (r in rects) for (y in r[1] until r[1] + r[3]) for (x in r[0] until r[0] + r[2]) labels[y * w + x] = id
            return id
        }
        fun components(): Components {
            val n = shapes.size + 1
            val x = IntArray(n); val y = IntArray(n); val ww = IntArray(n); val hh = IntArray(n); val area = IntArray(n)
            for (i in 1 until n) {
                val rs = shapes[i - 1]
                val x0 = rs.minOf { it[0] }; val y0 = rs.minOf { it[1] }
                x[i] = x0; y[i] = y0; ww[i] = rs.maxOf { it[0] + it[2] } - x0; hh[i] = rs.maxOf { it[1] + it[3] } - y0
                area[i] = labels.count { it == i }
            }
            return Components(n, labels, x, y, ww, hh, area)
        }
    }

    private fun r(x: Int, y: Int, w: Int, h: Int) = intArrayOf(x, y, w, h)

    /** A handwritten-looking word: letters 40 px high, 22 px wide, each a filled block with a gap. */
    private fun word(p: Page, x: Int, y: Int, letters: Int) = (0 until letters).map { p.add(r(x + it * 28, y, 22, 40)) }

    private fun box(p: Page, x: Int, y: Int, s: Int) =
        p.add(r(x, y, s, 4), r(x, y + s - 4, s, 4), r(x, y, 4, s), r(x + s - 4, y, 4, s))

    @Test fun dottedRulesAndTickBoxesGoButTheWritingStays() {
        val p = Page(1400, 700)
        val letters = ArrayList<Int>()
        val dots = ArrayList<Int>()
        val boxes = ArrayList<Int>()
        for ((row, y) in listOf(100, 250, 400).withIndex()) {
            letters += word(p, 200, y, 6); letters += word(p, 420, y, 5); letters += word(p, 600 + row * 10, y, 7)
            // the printed dotted rule under the words, with a gentle slope
            for (k in 0 until 40) dots += p.add(r(150 + k * 30, y + 48 + k / 10, 10, 4))
            boxes += box(p, 60, y, 40)
        }
        val gone = PageMarks.drop(p.components(), p.w)
        assertTrue("dots left", dots.all { gone[it] })
        assertTrue("tick boxes left", boxes.all { gone[it] })
        assertFalse("letters taken", letters.any { gone[it] })
    }

    @Test fun aPaperEdgeIsTakenOutButTwoBoxesAreNotTickBoxes() {
        val p = Page(900, 700)
        val letters = word(p, 200, 100, 8) + word(p, 200, 200, 8)
        val edge = p.add(r(850, 20, 6, 600))  // the paper's edge: taller than any letter
        val two = listOf(box(p, 60, 100, 40), box(p, 60, 200, 40))  // only two: could be letters like "o"
        val gone = PageMarks.drop(p.components(), p.w)
        assertTrue(gone[edge])
        assertFalse(two.any { gone[it] })
        assertFalse(letters.any { gone[it] })
    }

    @Test fun lineFitAndHullMatchNumpyAndOpenCv() {
        val (a, b) = PageMarks.lineFit(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 5.0, 7.0))
        assertEquals(2.0, a, 1e-9); assertEquals(1.0, b, 1e-9)
        val square = (0 until 10).flatMap { y -> (0 until 10).map { x -> x to y } }
        assertEquals(81.0, PageMarks.hullArea(square), 1e-9)
    }
}
