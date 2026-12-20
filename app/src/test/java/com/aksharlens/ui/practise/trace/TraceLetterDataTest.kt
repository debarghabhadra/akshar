package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot
import kotlin.random.Random

/**
 * The Hindi letters, matra syllables and English capitals bundled in `assets/trace/letters.json`,
 * and the rule that only finger movement inside the drawn guide counts.
 */
class TraceLetterDataTest {
    private val asset = File("src/main/assets/trace/letters.json")
    private val parsed by lazy { TraceLetterData.parse(asset.readText()) }
    private val all by lazy { parsed.hindi + parsed.matras + parsed.capitals }

    private fun densify(pts: List<GuidePoint>, step: Float = 0.01f): List<GuidePoint> {
        val out = mutableListOf(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val n = (hypot(b.x - a.x, b.y - a.y) / step).toInt().coerceAtLeast(1)
            for (k in 1..n) out += GuidePoint(a.x + (b.x - a.x) * k / n, a.y + (b.y - a.y) * k / n)
        }
        return out
    }

    /** The stroke moved sideways by [by] (box units), keeping its shape and direction. */
    private fun beside(pts: List<GuidePoint>, by: Float): List<GuidePoint> = densify(pts).let { d ->
        d.mapIndexed { i, p ->
            val a = d[(i - 1).coerceAtLeast(0)]; val b = d[(i + 1).coerceAtMost(d.size - 1)]
            val l = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-6f)
            GuidePoint(p.x - (b.y - a.y) / l * by, p.y + (b.x - a.x) / l * by)
        }
    }

    /** One drag: down on the first point, through the rest, lift. True when the stroke finished. */
    private fun drag(f: StrokeFollower, pts: List<GuidePoint>): Boolean {
        val before = f.strokeIndex
        f.down(pts[0].x, pts[0].y)
        pts.drop(1).forEach { f.move(it.x, it.y) }
        f.up()
        return f.strokeIndex > before
    }

    private fun follower(card: TraceCard) = StrokeFollower(card.strokes, tolerances = card.tolerances)

    // ---- the bundled file

    @Test
    fun theBundledFileHasEveryLetter() {
        assertEquals(76, parsed.hindi.size)
        assertEquals(15, parsed.matras.size)
        assertEquals(26, parsed.capitals.size)
        assertEquals(('A'..'Z').map { it.toString() }, parsed.capitals.map { it.letter })
        assertEquals("अ", parsed.hindi.first().letter)
        assertTrue(parsed.hindi.any { it.letter == "क्ष" } && parsed.hindi.any { it.letter == "ड़" })
        assertEquals(listOf("का", "कि", "की"), parsed.matras.take(3).map { it.letter })
        assertEquals(all.size, all.map { it.letter }.toSet().size)
        all.forEach { c ->
            assertTrue(c.letter, c.strokes.isNotEmpty())
            assertTrue(c.letter, c.strokes.all { s -> s.points.size >= 2 && s.points.all { it.x in 0f..1f && it.y in 0f..1f } })
            assertEquals(c.letter, c.strokes.size, c.tolerances!!.size)
            assertEquals(c.letter, c.letter, c.sound)
            assertNull(c.lookalike)
        }
        parsed.hindi.forEach { assertEquals(Lang.HINDI, it.lang); assertEquals(TraceLines.Hindi(0.30f, 0.76f), it.lines) }
        parsed.matras.forEach { assertEquals(Lang.HINDI, it.lang); assertEquals("matra", it.group) }
        parsed.capitals.forEach { assertEquals(Lang.ENGLISH, it.lang); assertEquals(TraceLines.Notebook, it.lines) }
    }

    @Test
    fun capitalsSitOnTheAppsNotebookLines() {
        // A capital reaches from the top line down to the baseline, like a–z's tall letters.
        parsed.capitals.forEach { c ->
            val ys = c.strokes.flatMap { s -> s.points.map { it.y } }
            assertTrue(c.letter, ys.min() >= TracePaths.TOP - 0.02f && ys.min() <= TracePaths.TOP + 0.02f)
            assertTrue(c.letter, ys.max() <= TracePaths.DROP)
        }
        assertEquals(TracePaths.BASE, parsed.capitals.first { it.letter == "L" }.strokes.flatMap { it.points }.maxOf { it.y }, 0.01f)
    }

    @Test
    fun theFingerBandIsTheDrawnGuide() {
        // The track is drawn STROKE_WIDTH wide; only a little fingertip slack beyond its edge counts.
        val half = TraceLetterData.STROKE_WIDTH / 2f
        assertTrue(TraceLetterData.BAND >= half && TraceLetterData.BAND <= half + 0.01f)
        assertTrue(TraceLetterData.BAND >= StrokeFollower.MIN_BAND && TraceLetterData.BAND <= StrokeFollower.MAX_BAND)
        all.forEach { c ->
            assertEquals(TraceLetterData.STROKE_WIDTH, c.strokeWidth!!, 0f)
            assertTrue(c.tolerances!!.all { it == TraceLetterData.BAND })
        }
    }

    @Test
    fun aBadOrMissingFileIsRefused() {
        assertTrue(runCatching { TraceLetterData.parse("""{"format":"other","box":100}""") }.isFailure)
        assertTrue(runCatching { TraceLetterData.parse("{not json") }.isFailure)
        val empty = TraceLetterData.parse("""{"format":"akshar-trace-letters-v1","box":100,"sets":[]}""")
        assertTrue(empty.hindi.isEmpty() && empty.matras.isEmpty() && empty.capitals.isEmpty())
    }

    // ---- tracing: only movement inside the guide counts

    @Test
    fun aCarefulTraceFinishesEveryLetter() {
        all.forEach { c ->
            val f = follower(c)
            c.strokes.forEach { drag(f, densify(it.points)) }
            assertTrue(c.letter, f.isComplete)
        }
    }

    @Test
    fun aShakyTraceInsideTheGuideFinishesEveryLetter() {
        all.forEach { c ->
            // Each letter gets its own jitter, so redrawing one card does not change another's.
            val rnd = Random(11 + c.letter.hashCode())
            val f = follower(c)
            c.strokes.forEach { st ->
                drag(f, densify(st.points).map { GuidePoint(it.x + (rnd.nextFloat() - 0.5f) * 0.03f, it.y + (rnd.nextFloat() - 0.5f) * 0.03f) })
            }
            assertTrue(c.letter, f.isComplete)
        }
    }

    @Test
    fun aSwipeBesideTheGuideDoesNotCount() {
        // 0.08 is outside the drawn track (0.055) and the band (0.06), on either side.
        val fractions = mutableListOf<Float>()
        all.forEach { c ->
            c.strokes.forEachIndexed { i, st ->
                if (st.points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum() < StrokeFollower.DOT_LEN) return@forEachIndexed
                for (side in listOf(0.08f, -0.08f)) {
                    val f = StrokeFollower(listOf(st), tolerances = listOf(c.tolerances!![i]))
                    assertFalse("${c.letter} stroke ${i + 1} side $side", drag(f, listOf(st.points[0]) + beside(st.points, side)))
                    fractions += f.fractionOf(0)
                }
            }
        }
        // Where a stroke curls tighter than 0.08, the swipe beside it crosses its own track for a
        // moment; elsewhere it gains (almost) nothing.
        fractions.sort()
        assertTrue(fractions[(fractions.size * 0.95).toInt()] < 0.1f)
        assertTrue(fractions.last() < 0.5f)
    }

    @Test
    fun goingTheWrongWayDoesNotCount() {
        all.forEach { c ->
            c.strokes.forEachIndexed { i, st ->
                val len = st.points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum()
                val closed = hypot(st.points.first().x - st.points.last().x, st.points.first().y - st.points.last().y) < 0.15f
                if (len < 0.15f || closed) return@forEachIndexed
                val f = StrokeFollower(listOf(st), tolerances = listOf(c.tolerances!![i]))
                assertFalse("${c.letter} stroke ${i + 1}", drag(f, densify(st.points.reversed())))
            }
        }
    }

    @Test
    fun scribblingOverTheLetterDoesNotFillIt() {
        val sweep = buildList {
            var y = 0.08f; var right = true
            while (y < 0.98f) { add(GuidePoint(if (right) 0.05f else 0.95f, y)); right = !right; y += 0.03f }
        }.let { densify(it) }
        all.forEach { c ->
            val f = follower(c)
            // Start on the dot, then sweep back and forth over the whole box.
            drag(f, listOf(c.strokes[0].start) + sweep)
            assertFalse(c.letter, f.isComplete)
            assertTrue(c.letter, f.strokeIndex <= 1)
        }
    }

    // ---- from memory

    @Test
    fun writingEachNewLetterFromMemoryMatchesIt() {
        val misses = all.filter { c ->
            MemoryCheck(c.strokes, others(c)).check(c.strokes.map { densify(it.points) }) != MemoryCheck.Result.MATCH
        }.map { it.letter }
        assertEquals(emptyList<String>(), misses)
    }

    /** The same neighbours TraceCards gives once the file is loaded. */
    private fun others(c: TraceCard): List<List<StrokeGuide>> {
        val (hindi, matras, capitals) = parsed
        val near = com.aksharlens.data.progress.Lookalikes.map
        return (if (c in capitals) capitals else (hindi + matras).filter { near[c.letter] == it.letter || near[it.letter] == c.letter })
            .filter { it.letter != c.letter }.map { it.strokes }
    }

    /** A child's from-memory copy: a little bigger or smaller, leaning, wobbly, off-centre. */
    private fun handwritten(strokes: List<StrokeGuide>, rnd: Random): List<List<GuidePoint>> {
        val sx = 1f + (rnd.nextFloat() - 0.5f) * 0.25f
        val sy = 1f + (rnd.nextFloat() - 0.5f) * 0.25f
        val sh = (rnd.nextFloat() - 0.5f) * 0.2f
        val ox = (rnd.nextFloat() - 0.5f) * 0.1f
        val oy = (rnd.nextFloat() - 0.5f) * 0.1f
        return strokes.map { s ->
            densify(s.points).map { p ->
                GuidePoint(0.5f + ox + (p.x - 0.5f) * sx + (p.y - 0.5f) * sh + (rnd.nextFloat() - 0.5f) * 0.01f, 0.5f + oy + (p.y - 0.5f) * sy + (rnd.nextFloat() - 0.5f) * 0.01f)
            }
        }
    }

    /** Writes stroke by stroke, checking after each lift like the screen does. */
    private fun write(check: MemoryCheck, ink: List<List<GuidePoint>>): MemoryCheck.Result {
        val so = mutableListOf<List<GuidePoint>>()
        var r = MemoryCheck.Result.KEEP_GOING
        for (s in ink) { so += s; r = check.check(so); if (r != MemoryCheck.Result.KEEP_GOING) return r }
        return r
    }

    @Test
    fun aLetterWithAPartLeftOutIsNotAcceptedFromMemory() {
        // The video: A written from memory without its bar was taken as done.
        val a = parsed.capitals.single { it.letter == "A" }
        val noBar = a.strokes.dropLast(1).map { densify(it.points) }
        assertTrue(write(MemoryCheck(a.strokes, others(a)), noBar) != MemoryCheck.Result.MATCH)
        // Every letter with two or more strokes, each with one long stroke left out. Some strokes
        // in the data run over others (a body that comes back along its stem); leaving one of
        // those out changes nothing on the page, so only strokes that leave a visible gap count.
        fun gap(c: TraceCard, i: Int): Boolean {
            val rest = c.strokes.filterIndexed { j, _ -> j != i }.flatMap { densify(it.points) }
            val pts = densify(c.strokes[i].points)
            return pts.count { p -> rest.none { q -> hypot(p.x - q.x, p.y - q.y) < 0.05f } } >= pts.size * 0.5f
        }
        fun long(s: StrokeGuide) = s.points.zipWithNext { p, q -> hypot(q.x - p.x, q.y - p.y) }.sum() >= 0.15f
        val cases = all.filter { it.strokes.size >= 2 }.flatMap { c -> c.strokes.indices.filter { long(c.strokes[it]) && gap(c, it) }.map { c to it } }
        val accepted = cases.filter { (c, i) ->
            write(MemoryCheck(c.strokes, others(c)), c.strokes.filterIndexed { j, _ -> j != i }.map { densify(it.points) }) == MemoryCheck.Result.MATCH
        }.map { (c, i) -> "${c.letter}-$i" }
        val tries = cases.size
        println("part left out, still accepted: ${accepted.size} of $tries $accepted")
        assertTrue("accepted ${accepted.size} of $tries: $accepted", accepted.size <= tries * 0.05)
    }

    @Test
    fun everyNewLetterCanBeWrittenFromMemoryByHand() {
        val never = all.filter { c ->
            // Each letter gets its own tries, so changing one card never changes another's.
            val rnd = Random(c.letter.hashCode())
            val check = MemoryCheck(c.strokes, others(c))
            (0 until 6).none { write(check, handwritten(c.strokes, rnd)) == MemoryCheck.Result.MATCH }
        }.map { it.letter }
        assertEquals(emptyList<String>(), never)
    }

    @Test
    fun aToZFromMemoryIsStillAcceptedAsBefore() {
        val rnd = Random(4)
        val english = TraceCards.english
        val never = english.filter { c ->
            val check = MemoryCheck(c.strokes, english.filter { it.letter != c.letter }.map { it.strokes })
            (0 until 3).none { write(check, handwritten(c.strokes, rnd)) == MemoryCheck.Result.MATCH }
        }.map { it.letter }
        assertEquals(emptyList<String>(), never)
    }

    @Test
    fun hindiIsJudgedAgainstItsLookAlikesOnly() {
        TraceCards.loadLetters { asset.readText() }
        val gha = TraceCards.hindi.single { it.letter == "घ" }
        val dha = TraceCards.hindi.single { it.letter == "ध" }
        assertEquals(listOf(dha.strokes), TraceCards.neighbours(gha))
        assertTrue(TraceCards.neighbours(TraceCards.hindi.single { it.letter == "अ" }).isEmpty())
    }

    @Test
    fun hindiAStartDotIsAtTheTopOfTheFirstStroke() {
        // Round 2 audit screenshot showed an orange dot at अ's bottom tail; the start dot itself
        // is at the first point of stroke 1, at the top. (The pen of Ollie's short demo ends at the tail.)
        TraceCards.loadLetters { asset.readText() }
        val a = TraceCards.hindi.single { it.letter == "अ" }
        val first = a.strokes.first().points
        val start = follower(a).anchor()!!
        assertEquals(first.first().x, start.x, 1e-4f)
        assertEquals(first.first().y, start.y, 1e-4f)
        assertTrue("starts above where stroke 1 ends", start.y < first.last().y)
    }

    // ---- nothing that worked before changes

    @Test
    fun loadingTheFileAddsSetsAndLeavesTheOthersAlone() {
        val englishBefore = TraceCards.english
        val mixBefore = TraceCards.mixedUp
        TraceCards.loadLetters { asset.readText() }
        assertTrue(TraceCards.english === englishBefore)
        assertTrue(TraceCards.mixedUp === mixBefore)
        assertEquals(26, TraceCards.english.size)
        TraceCards.english.forEach { c ->
            assertEquals(c.letter, TracePaths.forLetter(c.letter), c.strokes)
            assertNull(c.letter, c.tolerances)
            assertNull(c.letter, c.strokeWidth)
            assertEquals(TraceLines.Notebook, c.lines)
        }
        // Lessons and a–z look-ups still get the a–z cards.
        ('a'..'z').forEach { l -> assertTrue(TraceCards.forLetter(l.toString(), Lang.ENGLISH) in TraceCards.english) }
        assertEquals(
            listOf(TraceSet.MIXED_UP, TraceSet.ENGLISH, TraceSet.CAPITALS, TraceSet.HINDI, TraceSet.MATRAS),
            TraceCards.availableSets(),
        )
        assertEquals(TraceSet.MIXED_UP, TraceSet.entries.first())
        assertEquals(26, TraceCards.forSet(TraceSet.CAPITALS).size)
        assertEquals(15, TraceCards.forSet(TraceSet.MATRAS).size)
        assertTrue(TraceCards.forSet(TraceSet.HINDI).isNotEmpty())
        // An a–z letter is still judged against a–z only in the from-memory round.
        val a = TraceCards.english.first { it.letter == "a" }
        assertEquals(25, TraceCards.neighbours(a).size)
        assertEquals(25, TraceCards.neighbours(TraceCards.capitals.first()).size)
    }

    @Test
    fun onlyCurriculumLettersFeedTheSkillMemory() {
        // a–z and Mix-ups are recorded exactly as before.
        assertTrue(TraceCards.english.all { TraceCards.feedsSkillMemory(it) })
        assertTrue(TraceCards.mixedUp.all { TraceCards.feedsSkillMemory(it) })
        // Capitals and matra syllables are practice only: lessons never get a card they cannot show.
        assertTrue(parsed.capitals.none { TraceCards.feedsSkillMemory(it) })
        assertTrue(parsed.matras.none { TraceCards.feedsSkillMemory(it) })
        // Hindi curriculum letters (vowels, consonants, क्ष त्र ज्ञ) are; other juktakhor are not.
        assertTrue(TraceCards.feedsSkillMemory(parsed.hindi.first { it.letter == "क" }))
        assertTrue(TraceCards.feedsSkillMemory(parsed.hindi.first { it.letter == "क्ष" }))
        assertFalse(TraceCards.feedsSkillMemory(parsed.hindi.first { it.letter == "क्त" }))
    }
}
