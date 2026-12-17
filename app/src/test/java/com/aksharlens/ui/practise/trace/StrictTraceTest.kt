package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Strict, Duolingo-style tracing (plan tasks 8–13) and Hindi strokes from Stroke Studio (15–17). */
class StrictTraceTest {
    private val letters = ('a'..'z').map { it.toString() }

    private fun densify(pts: List<GuidePoint>, step: Float = 0.01f): List<GuidePoint> {
        val out = mutableListOf(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val n = (hypot(b.x - a.x, b.y - a.y) / step).toInt().coerceAtLeast(1)
            for (k in 1..n) out += GuidePoint(a.x + (b.x - a.x) * k / n, a.y + (b.y - a.y) * k / n)
        }
        return out
    }

    /** Traces every stroke through [jitter], lifting between strokes. */
    private fun trace(f: StrokeFollower, strokes: List<StrokeGuide>, reverse: Boolean = false, jitter: (GuidePoint) -> GuidePoint = { it }) {
        strokes.forEach { st ->
            val pts = densify(if (reverse) st.points.reversed() else st.points).map(jitter)
            f.down(pts[0].x, pts[0].y)
            pts.drop(1).forEach { f.move(it.x, it.y) }
            f.up()
        }
    }

    /** Back-and-forth sweeps across the whole box, top to bottom. */
    private fun scribble(): List<GuidePoint> {
        val out = mutableListOf<GuidePoint>()
        var y = 0.08f; var right = true
        while (y < 0.98f) {
            out += GuidePoint(if (right) 0.05f else 0.95f, y)
            right = !right
            y += 0.03f
        }
        return densify(out)
    }

    @Test
    fun aScribbleAcrossTheWholeCanvasDoesNotFillTheLetter() {
        letters.forEach { l ->
            val strokes = TracePaths.forLetter(l)
            val f = StrokeFollower(strokes)
            var cleared = 0
            // Worst case: the scribble starts right on the start dot.
            val s = strokes[0].start
            f.down(s.x, s.y)
            scribble().forEach { p ->
                if (f.move(p.x, p.y).let { it.scribble || it.shapeMiss }) { cleared++; f.up(); f.down(p.x, p.y) }
            }
            f.up()
            assertFalse("$l must not finish from a scribble", f.isComplete)
            assertTrue("$l scribble fills little (${f.coverage})", f.coverage < 0.35f)
        }
    }

    @Test
    fun tracingEveryStrokeBackwardsDoesNotFinish() {
        letters.forEach { l ->
            val strokes = TracePaths.forLetter(l)
            val f = StrokeFollower(strokes)
            trace(f, strokes, reverse = true)
            assertFalse("$l backwards must not finish", f.isComplete)
            assertEquals("$l first stroke stays unfinished", 0, f.strokeIndex)
        }
    }

    @Test
    fun aCarefulTracePassesEveryLetter() {
        letters.forEach { l ->
            val strokes = TracePaths.forLetter(l)
            val f = StrokeFollower(strokes)
            trace(f, strokes)
            assertTrue("$l careful", f.isComplete)
            assertEquals("$l no retries", 0, f.retries)
        }
    }

    @Test
    fun aShakyButCarefulTracePassesEveryLetter() {
        val rnd = Random(7)
        letters.forEach { l ->
            val strokes = TracePaths.forLetter(l)
            val f = StrokeFollower(strokes)
            var k = 0
            trace(f, strokes) { p ->
                k++
                GuidePoint(
                    p.x + 0.02f * sin(k * 0.9f) + (rnd.nextFloat() - 0.5f) * 0.03f,
                    p.y + 0.02f * cos(k * 0.6f) + (rnd.nextFloat() - 0.5f) * 0.03f,
                )
            }
            assertTrue("$l shaky", f.isComplete)
        }
    }

    @Test
    fun oneTouchSampleCannotJumpAhead() {
        val strokes = TracePaths.forLetter("c")
        val f = StrokeFollower(strokes)
        val pts = densify(strokes[0].points)
        f.down(pts[0].x, pts[0].y)
        f.move(pts[2].x, pts[2].y)
        val far = pts[(pts.size * 0.6f).toInt()]
        f.move(far.x, far.y) // straight across the bowl in one sample
        assertTrue("progress stays near the start (${f.coverage})", f.coverage < 0.15f)
        assertFalse(f.isComplete)
    }

    @Test
    fun wanderingOffTheBandClearsTheStrokeGently() {
        val strokes = TracePaths.forLetter("l")
        val f = StrokeFollower(strokes)
        val s = strokes[0].start
        f.down(s.x, s.y)
        f.move(s.x, s.y + 0.1f)
        assertTrue(f.progress > 0f)
        var cleared = false
        // Off to the right and back and forth, well outside the band.
        for (i in 0 until 40) {
            val fb = f.move(s.x + 0.2f + (i % 2) * 0.1f, s.y + 0.1f)
            if (fb.scribble) { cleared = true; break }
        }
        assertTrue(cleared)
        assertEquals(0f, f.progress, 0f)
        assertEquals(1, f.retries)
    }

    @Test
    fun aDetourOffTheLineFailsTheShapeCheck() {
        // Down the stem of l with one loop out to the side (too small to count as a scribble):
        // progress moves, but the finished stroke's shape does not match, so it clears.
        val strokes = TracePaths.forLetter("l")
        val f = StrokeFollower(strokes)
        val s = strokes[0].start
        val path = densify(listOf(s, GuidePoint(s.x, 0.4f), GuidePoint(s.x + 0.13f, 0.43f), GuidePoint(s.x, 0.46f), strokes[0].points.last()))
        f.down(path[0].x, path[0].y)
        var miss = false
        path.drop(1).forEach { if (f.move(it.x, it.y).shapeMiss) miss = true }
        assertTrue("detour caught by the shape check", miss)
        assertFalse(f.isComplete)
        assertEquals(1, f.retries)
    }

    // ---- from memory ($P)

    private fun ink(strokes: List<StrokeGuide>, jitter: (GuidePoint) -> GuidePoint = { it }) =
        strokes.map { st -> densify(st.points).map(jitter) }

    @Test
    fun writingEachLetterFromMemoryMatchesIt() {
        val rnd = Random(3)
        TraceCards.english.forEach { card ->
            val check = MemoryCheck(card.strokes, TraceCards.neighbours(card))
            assertEquals(card.letter, MemoryCheck.Result.MATCH, check.check(ink(card.strokes)))
            // A bit shaky, a bit smaller and moved: still the letter.
            val shaky = ink(card.strokes) { p ->
                GuidePoint(0.1f + p.x * 0.85f + (rnd.nextFloat() - 0.5f) * 0.03f, 0.05f + p.y * 0.85f + (rnd.nextFloat() - 0.5f) * 0.03f)
            }
            assertEquals("${card.letter} shaky", MemoryCheck.Result.MATCH, check.check(shaky))
        }
    }

    @Test
    fun writingTheLookalikeInsteadDoesNotMatch() {
        listOf("b" to "d", "d" to "b", "p" to "q", "q" to "p", "m" to "w", "n" to "u", "u" to "n").forEach { (want, wrote) ->
            val card = TraceCards.forLetter(want, Lang.ENGLISH)
            val check = MemoryCheck(card.strokes, TraceCards.neighbours(card))
            assertTrue("$wrote is not $want", check.check(ink(TracePaths.forLetter(wrote))) != MemoryCheck.Result.MATCH)
        }
    }

    @Test
    fun aWholeWrongLetterFromMemoryClearsAndAsksAgain() {
        // rae: a wrongly written letter should reset and ask the child to try again.
        listOf("b" to "d", "p" to "q", "m" to "w", "n" to "u", "o" to "x").forEach { (want, wrote) ->
            val card = TraceCards.forLetter(want, Lang.ENGLISH)
            val check = MemoryCheck(card.strokes, TraceCards.neighbours(card))
            val other = TracePaths.forLetter(wrote)
            val scaled = ink(other)
            // Grown to the letter's own length, so it counts as a whole letter.
            val k = check.inkLength(ink(card.strokes)) / check.inkLength(scaled)
            val big = if (k > 1f) ink(other) { GuidePoint(0.5f + (it.x - 0.5f) * k, 0.5f + (it.y - 0.5f) * k) } else scaled
            val strokes = if (big.size >= card.strokes.size) big else big + List(card.strokes.size - big.size) { big.last() }
            assertEquals("$wrote for $want", MemoryCheck.Result.TRY_AGAIN, check.check(strokes))
        }
    }

    @Test
    fun aRightLetterHalfWrittenFromMemoryIsNotCleared() {
        TraceCards.english.filter { it.strokes.size >= 2 }.forEach { card ->
            val check = MemoryCheck(card.strokes, TraceCards.neighbours(card))
            val firstOnly = ink(card.strokes.take(1))
            assertTrue(card.letter, check.check(firstOnly) != MemoryCheck.Result.TRY_AGAIN)
        }
    }

    @Test
    fun aScribbleFromMemoryAsksToTryAgain() {
        val card = TraceCards.forLetter("a", Lang.ENGLISH)
        val check = MemoryCheck(card.strokes, TraceCards.neighbours(card))
        assertEquals(MemoryCheck.Result.TRY_AGAIN, check.check(listOf(scribble())))
        // A small first stroke is not judged yet.
        assertEquals(MemoryCheck.Result.KEEP_GOING, check.check(listOf(densify(listOf(GuidePoint(0.4f, 0.5f), GuidePoint(0.45f, 0.5f))))))
    }

    // ---- Hindi from Stroke Studio

    private val sample = """
        {"format":"akshar-strokes-v1","box":1000,
         "script":{"id":"deva","guides":{"headline":330,"base":700}},
         "units":[
          {"id":"U+0917","text":"ग","group":"consonant","status":"approved","outline":[[[200,330],[800,330],[800,700],[200,700]]],
           "variants":[{"strokeWidth":90,"strokes":[
             {"role":"headline","tolerance":60,"points":[[150,330],[850,330]],"followsLetter":true},
             {"role":"body","tolerance":70,"points":[[300,330],[300,500],[420,600],[300,700]],"followsLetter":true},
             {"role":"body","tolerance":70,"points":[[650,330],[650,700]],"followsLetter":true}]}]},
          {"id":"U+0905","text":"अ","group":"vowel","status":"ready",
           "variants":[{"strokeWidth":90,"strokes":[{"role":"body","tolerance":40,"points":[[300,400],[500,600]],"followsLetter":true}]}]},
          {"id":"U+093F","text":"ि","group":"matra","status":"ready","base":"क",
           "variants":[{"strokes":[{"role":"body","tolerance":60,"points":[[100,300],[100,700]],"followsLetter":true}]}]},
          {"id":"U+0916","text":"ख","group":"consonant","status":"draft",
           "variants":[{"strokes":[{"role":"body","tolerance":60,"points":[[100,300],[200,700]],"followsLetter":false}]}]}
         ]}
    """.trimIndent()

    @Test
    fun hindiExportLoadsWithTheHeadlineLast() {
        val p = HindiStrokes.parse(sample)
        assertEquals(0.33f, p.headline, 1e-4f)
        assertEquals(0.70f, p.base, 1e-4f)
        // Vowels first, then consonants; matras and strokes that miss the letter are left out.
        assertEquals(listOf("अ", "ग"), p.cards.map { it.letter })
        val ga = p.cards[1]
        assertEquals(Lang.HINDI, ga.lang)
        assertEquals(3, ga.strokes.size)
        assertEquals(GuidePoint(0.15f, 0.33f), ga.strokes.last().start) // shirorekha last
        assertEquals(GuidePoint(0.3f, 0.33f), ga.strokes.first().start)
        assertEquals(listOf(0.07f, 0.07f, 0.06f), ga.tolerances)
        assertEquals(0.09f, ga.strokeWidth!!, 1e-4f)
        assertEquals(1, ga.outline.size)
        assertEquals(TraceLines.Hindi(0.33f, 0.70f), ga.lines)
    }

    @Test
    fun hindiLettersUseTheSameStrictFollower() {
        val ga = HindiStrokes.parse(sample).cards[1]
        val f = StrokeFollower(ga.strokes, tolerances = ga.tolerances)
        trace(f, ga.strokes)
        assertTrue(f.isComplete)
        val g = StrokeFollower(ga.strokes, tolerances = ga.tolerances)
        trace(g, ga.strokes, reverse = true)
        assertFalse(g.isComplete)
    }

    @Test
    fun aBadOrMissingHindiFileKeepsTheSetHidden() {
        assertTrue(runCatching { HindiStrokes.parse("""{"format":"other"}""") }.isFailure)
        assertTrue(runCatching { HindiStrokes.parse("{not json") }.isFailure)
        assertEquals("\u0917 \"x\"", MiniJson.parse("\"\\u0917 \\\"x\\\"\""))
    }

    @Test
    fun inkOnAStartedStrokeStillCountsAfterALift() {
        // A child who lifts halfway and comes back keeps the progress made on the stroke.
        val strokes = listOf(StrokeGuide(listOf(GuidePoint(0.2f, 0.5f), GuidePoint(0.8f, 0.5f))))
        val f = StrokeFollower(strokes)
        f.down(0.2f, 0.5f)
        densify(listOf(GuidePoint(0.2f, 0.5f), GuidePoint(0.4f, 0.5f))).drop(1).forEach { f.move(it.x, it.y) }
        f.up()
        val kept = f.progress
        assertTrue(kept > 0f)
        f.down(0.4f, 0.5f)
        assertEquals(kept, f.progress)
    }
}
