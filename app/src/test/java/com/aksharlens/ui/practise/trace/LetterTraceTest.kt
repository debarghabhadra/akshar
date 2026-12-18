package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Letter Trace (English a–z): stroke data, one-stroke-at-a-time following, demo timing, sets. */
class LetterTraceTest {
    /** Runs a finger exactly along every stroke, lifting between strokes, nudged sideways by [offset]. */
    private fun traceAll(f: StrokeFollower, strokes: List<StrokeGuide>, offset: Float = 0f): List<StrokeFollower.Feedback> {
        val out = mutableListOf<StrokeFollower.Feedback>()
        strokes.forEach { st ->
            val pts = densify(st.points)
            out += f.down(pts[0].x + offset, pts[0].y)
            pts.drop(1).forEach { out += f.move(it.x + offset, it.y) }
            out += f.up()
        }
        return out
    }

    private fun densify(pts: List<GuidePoint>): List<GuidePoint> {
        val out = mutableListOf(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val n = (hypot(b.x - a.x, b.y - a.y) / 0.01f).toInt().coerceAtLeast(1)
            for (k in 1..n) out += GuidePoint(a.x + (b.x - a.x) * k / n, a.y + (b.y - a.y) * k / n)
        }
        return out
    }

    @Test
    fun everyLetterHasCleanStrokesInsideTheGrid() {
        ('a'..'z').forEach { c ->
            val strokes = TracePaths.forLetter(c.toString())
            assertTrue("$c has strokes", strokes.isNotEmpty())
            strokes.forEach { st ->
                assertTrue(st.points.size >= 2)
                st.points.forEach { p ->
                    assertTrue("$c x in box", p.x in 0.05f..0.95f)
                    assertTrue("$c y between top and tail lines", p.y in TracePaths.TOP - 0.01f..TracePaths.DROP + 0.01f)
                }
            }
        }
        // Tall letters reach the top line, tails reach the tail line, small letters stay between.
        assertEquals(TracePaths.TOP, TracePaths.forLetter("b").first().start.y, 0.001f)
        assertEquals(TracePaths.DROP, TracePaths.forLetter("p").first().points.last().y, 0.001f)
        assertTrue(TracePaths.forLetter("o").flatMap { it.points }.all { it.y in 0.41f..0.81f })
    }

    @Test
    fun followingEveryStrokeFinishesEveryLetter() {
        ('a'..'z').forEach { c ->
            val strokes = TracePaths.forLetter(c.toString())
            val f = StrokeFollower(strokes)
            val fb = traceAll(f, strokes)
            assertTrue("$c finished", f.isComplete)
            assertEquals("$c one letterDone", 1, fb.count { it.letterDone })
            assertEquals("$c strokeDone per stroke", strokes.size, fb.count { it.strokeDone })
            assertEquals(1f, f.coverage, 0f)
        }
    }

    @Test
    fun aFingerAFewMillimetresOffStillCounts() {
        // Wiggle room for shaky hands: 4 % of the box to the side still follows the letter
        // (the band is strict now, about 7 %, so scribbling does not fill the letter).
        listOf("b", "d", "s", "m", "e", "g").forEach { l ->
            val strokes = TracePaths.forLetter(l)
            val f = StrokeFollower(strokes)
            traceAll(f, strokes, offset = 0.04f)
            assertTrue("$l with a sideways finger", f.isComplete)
        }
    }

    @Test
    fun aWobblyFingerThatStopsShortStillFinishes() {
        ('a'..'z').forEach { c ->
            val strokes = TracePaths.forLetter(c.toString())
            val f = StrokeFollower(strokes)
            var k = 0
            strokes.forEach { st ->
                val pts = densify(st.points)
                val upTo = if (pts.size > 10) (pts.size * 0.88f).toInt() else pts.size // lifts a little early
                fun wob(p: GuidePoint) = GuidePoint(p.x + 0.03f * kotlin.math.sin(k * 0.7f), p.y + 0.025f * kotlin.math.cos(k * 0.5f)).also { k++ }
                f.down(wob(pts[0]).x, wob(pts[0]).y)
                pts.take(upTo).drop(1).forEach { val w = wob(it); f.move(w.x, w.y) }
                f.up()
            }
            assertTrue("$c wobbly (stroke ${f.strokeIndex}, progress ${f.progress}, retries ${f.retries})", f.isComplete)
        }
    }

    @Test
    fun farFromTheTrackNothingFills() {
        val strokes = TracePaths.forLetter("b")
        val f = StrokeFollower(strokes)
        traceAll(f, strokes, offset = 0.3f)
        assertEquals(0, f.strokeIndex)
        assertEquals(0f, f.coverage, 0f)
        assertTrue(f.offSamples > 0)
    }

    @Test
    fun strokesGoInOrderAndOnlyForward() {
        val strokes = TracePaths.forLetter("b")
        val f = StrokeFollower(strokes)
        // Starting on the tummy (stroke 2) does nothing: stroke 1 (the line) comes first.
        val bowl = strokes[1].points
        f.down(bowl[0].x, bowl[0].y + 0.02f)
        bowl.drop(1).forEach { f.move(it.x, it.y) }
        f.up()
        assertEquals(0, f.strokeIndex)
        assertEquals(0f, f.progress, 0f)
        // Going down the line half way, then back up, keeps the half.
        val stem = densify(strokes[0].points)
        f.down(stem[0].x, stem[0].y)
        stem.take(stem.size / 2).forEach { f.move(it.x, it.y) }
        val half = f.progress
        assertTrue(half > 0.25f)
        stem.take(stem.size / 2).reversed().forEach { f.move(it.x, it.y) }
        assertEquals(half, f.progress, 0f)
        // Lifting keeps the progress; the child carries on from where they stopped.
        f.up()
        val anchor = f.anchor()!!
        assertEquals(stem[stem.size / 2 - 1].y, anchor.y, 0.02f)
        f.down(anchor.x, anchor.y)
        stem.drop(stem.size / 2).forEach { f.move(it.x, it.y) }
        assertEquals(1, f.strokeIndex)
        assertEquals(strokes[1].start, f.anchor())
    }

    @Test
    fun loopsDoNotJumpStraightToTheEnd() {
        // o starts and ends at the top: touching the start must not finish it at once.
        val strokes = TracePaths.forLetter("o")
        val f = StrokeFollower(strokes)
        val p = strokes[0].start
        f.down(p.x, p.y)
        f.move(p.x + 0.01f, p.y)
        assertFalse(f.isComplete)
        assertTrue(f.coverage < 0.1f)
    }

    @Test
    fun aFastFingerStillCounts() {
        val strokes = TracePaths.forLetter("l")
        val f = StrokeFollower(strokes)
        val st = strokes[0].points
        f.down(st.first().x, st.first().y)
        f.move(st.last().x, st.last().y) // one big jump, filled in between
        assertTrue(f.isComplete)
    }

    @Test
    fun dotsFinishWithATouch() {
        val strokes = TracePaths.forLetter("i")
        val f = StrokeFollower(strokes)
        traceAll(f, strokes.take(1))
        assertEquals(1, f.strokeIndex)
        val d = strokes[1].start
        val fb = f.down(d.x + 0.03f, d.y)
        assertTrue(fb.letterDone)
    }

    @Test
    fun resetStartsAgain() {
        val strokes = TracePaths.forLetter("x")
        val f = StrokeFollower(strokes)
        traceAll(f, strokes)
        assertTrue(f.isComplete)
        f.reset()
        assertEquals(0, f.strokeIndex)
        assertEquals(strokes[0].start, f.anchor())
        assertEquals(0f, f.fractionOf(0), 0f)
    }

    @Test
    fun englishOnlyAndOnlyMixUpsGetALookalike() {
        assertEquals(listOf(TraceSet.MIXED_UP, TraceSet.ENGLISH, TraceSet.CAPITALS, TraceSet.HINDI, TraceSet.MATRAS), TraceSet.entries.toList())
        assertEquals(26, TraceCards.english.size)
        assertEquals(listOf("b", "d", "p", "q", "m", "w", "n", "u"), TraceCards.mixedUp.map { it.letter })
        TraceCards.mixedUp.forEach { c ->
            assertEquals(Lang.ENGLISH, c.lang)
            assertEquals("pairs go both ways", c.letter, TraceCards.lookalikes[c.lookalike])
        }
        assertNull(TraceCards.english.first { it.letter == "a" }.lookalike)
        assertEquals("d", TraceCards.english.first { it.letter == "b" }.lookalike)
        assertTrue(TraceCards.lookalikes.keys.all { it[0] in 'a'..'z' })
        assertEquals(TracePaths.forLetter("k"), TraceCards.forLetter("k", Lang.ENGLISH).strokes)
    }

    @Test
    fun demoDrawsStrokesInOrderAndEnds() {
        val strokes = TraceCards.english.first { it.letter == "b" }.strokes
        assertTrue(TraceDemo.visible(strokes, 0f).isEmpty())
        val half = TraceDemo.visible(strokes, 0.5f)
        assertEquals(1, half.size)
        val stem = strokes[0].points
        assertEquals(stem.first(), half[0].first())
        assertEquals((TracePaths.TOP + TracePaths.BASE) / 2, half[0].last().y, 0.02f) // halfway down the line
        assertEquals(2, TraceDemo.visible(strokes, 1.5f).size)
        assertEquals(strokes.map { it.points }, TraceDemo.visible(strokes, 2f))
        assertEquals(null, TraceDemo.penAt(strokes, 2f))
        assertEquals(2 * (TraceDemo.STROKE_MS + TraceDemo.REST_MS), TraceDemo.durationMs(2))
    }

    @Test
    fun goToJumpsToALetter() {
        val s = TraceSession(TraceCards.english)
        s.goTo(5)
        assertEquals("f", s.card.letter)
        s.goTo(99)
        assertEquals("z", s.card.letter)
    }

    @Test
    fun sessionCountsStarsAndWraps() {
        val s = TraceSession()
        assertEquals(0, s.finishedCount)
        s.markDone(); s.markDone()
        assertEquals(1, s.finishedCount)
        repeat(s.cards.size) { s.next() }
        assertEquals(0, s.index)
        assertTrue(s.isDone())
    }

    @Test
    fun inkFillsTheGuideAndTheCountingZoneStaysTheSame() {
        assertTrue(TraceInk.TRACING >= 0.25f && TraceInk.TRACING <= 1f)
        // Only the drawn ink changed: the grey guide and the zone where movement counts did not.
        assertEquals(0.11f, TraceLetterData.STROKE_WIDTH, 0f)
        assertEquals(0.06f, TraceLetterData.BAND, 0f)
        assertEquals(0.07f, StrokeFollower.BAND, 0f)
        val screen = java.io.File("src/main/java/com/aksharlens/ui/practise/trace/LetterTraceScreen.kt").readText()
        assertTrue("the grey guide is drawn a little thinner", "drawPolyline(it.points.map(::map), track, tw * TraceInk.GUIDE)" in screen)
        assertTrue(TraceInk.GUIDE in 0.5f..0.7f)
        // The ink is as thick as the grey guide, so it fills the track (Debargha, 2026-12-18).
        assertEquals(TraceInk.GUIDE, TraceInk.TRACING, 0f)
        // The same ink once the letter is done: nothing redraws it bolder.
        assertTrue("filled.forEach { drawPolyline(it.map(::map), fill, tw * TraceInk.TRACING) }" in screen)
        assertFalse("if (done || roundCheer != null) tw else" in screen)
    }
}
