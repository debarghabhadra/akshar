package com.aksharlens.ui.practise.trace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Letter Trace: mask from a glyph, coverage, haptic ticks, start dot, never a "mistake". */
class TraceScorerTest {
    private val w = 200
    private val h = 200

    /** A synthetic "b": a vertical bar on the left plus a ring at the bottom right of it. */
    private fun bAlpha(): IntArray = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        val bar = x in 30..50 && y in 10..190
        val dx = x - 90.0; val dy = y - 140.0
        val ring = Math.hypot(dx, dy) in 32.0..52.0
        if (bar || ring) 255 else 0
    }

    private fun mask() = LetterMask.fromAlpha(w, h, bAlpha())

    /** Finger path that follows the synthetic b: down the bar, then around the ring. */
    private fun traceB(s: TraceScorer): List<TraceScorer.Feedback> {
        val out = mutableListOf<TraceScorer.Feedback>()
        for (i in 0..60) out += s.add(40f / w, (10f + i * 3f) / h)
        s.lift()
        for (i in 0..72) {
            val a = Math.toRadians(i * 5.0)
            out += s.add(((90 + 42 * cos(a)) / w).toFloat(), ((140 + 42 * sin(a)) / h).toFloat())
        }
        return out
    }

    @Test
    fun maskFindsTheInkAndItsBounds() {
        val m = mask()
        assertTrue(m.size in 150..700)
        assertTrue(m.near(40f / w, 100f / h))
        assertFalse(m.near(180f / w, 20f / h))
        val b = m.bounds
        assertEquals(0.15f, b[0], 0.03f)
        assertEquals(0.05f, b[1], 0.03f)
        assertEquals(0.71f, b[2], 0.03f)
        assertEquals(0.96f, b[3], 0.03f)
    }

    @Test
    fun followingTheLetterCompletesItOnce() {
        val s = TraceScorer(mask())
        val fb = traceB(s)
        assertTrue("coverage ${s.coverage}", s.coverage >= 0.7f)
        assertTrue(s.isComplete)
        assertEquals(1, fb.count { it.justCompleted })
        assertTrue("haptic ticks while on the letter", fb.count { it.tick } >= 5)
        assertTrue(fb.filter { it.tick }.all { it.onLetter })
    }

    @Test
    fun scribblingOffTheLetterNeverCompletesAndNeverTicks() {
        val s = TraceScorer(mask())
        val fb = (0..200).map { s.add(0.85f + (it % 10) / 100f, (it % 50) / 50f * 0.3f) }
        assertFalse(s.isComplete)
        assertTrue(fb.none { it.onLetter || it.tick })
        assertEquals(0f, s.coverage, 0.0001f)
    }

    @Test
    fun halfTheLetterIsNotYetDone() {
        val s = TraceScorer(mask())
        for (i in 0..60) s.add(40f / w, (10f + i * 3f) / h) // the bar only
        assertTrue(s.coverage in 0.15f..0.6f)
        assertFalse(s.isComplete)
    }

    @Test
    fun aFastSwipeIsFilledIn() {
        val s = TraceScorer(mask())
        s.add(40f / w, 12f / h)
        s.add(40f / w, 188f / h) // two samples, whole bar
        val slow = TraceScorer(mask())
        for (i in 0..60) slow.add(40f / w, (10f + i * 3f) / h)
        assertEquals(slow.coverage, s.coverage, 0.05f)
    }

    @Test
    fun liftDoesNotDrawAcrossTheGap() {
        val s = TraceScorer(mask())
        s.add(40f / w, 20f / h)
        s.lift()
        s.add(130f / w, 140f / h) // jump to the ring's right side
        assertTrue("only two dabs painted: ${s.coverage}", s.coverage < 0.1f)
    }

    @Test
    fun startDotCheckUsesTheLettersBox() {
        val card = TraceCards.all.first { it.letter == "b" }
        val near = TraceScorer(mask()).apply { add(40f / w, 14f / h) }
        assertTrue(near.startedNear(card.strokes.first().start))
        val far = TraceScorer(mask()).apply { add(130f / w, 140f / h) }
        assertFalse(far.startedNear(card.strokes.first().start))
    }

    @Test
    fun clearStartsOver() {
        val s = TraceScorer(mask())
        traceB(s)
        s.clear()
        assertEquals(0f, s.coverage, 0f)
        assertFalse(s.isComplete)
        assertEquals(1, traceB(s).count { it.justCompleted })
    }

    @Test
    fun eightCardsWithValidGuides() {
        val cards = TraceCards.all
        assertEquals(8, cards.size)
        assertEquals(8, cards.map { it.letter }.distinct().size)
        cards.forEach { c ->
            assertTrue(c.letter != c.lookalike)
            assertTrue(c.strokes.isNotEmpty())
            c.strokes.forEach { st ->
                assertTrue(st.points.size >= 2)
                st.points.forEach { p -> assertTrue("${c.letter} guide out of box", p.x in 0f..1f && p.y in 0f..1f) }
            }
        }
    }

    @Test
    fun sessionCountsStarsAndWraps() {
        val s = TraceSession()
        assertEquals(0, s.finishedCount)
        s.markDone(); s.markDone()
        assertEquals(1, s.finishedCount)
        repeat(8) { s.next() }
        assertEquals(0, s.index)
        assertTrue(s.isDone())
    }
}
