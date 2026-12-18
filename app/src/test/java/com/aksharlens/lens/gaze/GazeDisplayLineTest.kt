package com.aksharlens.lens.gaze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The highlighted line follows the eyes sooner, without changing any reading-rhythm count. */
class GazeDisplayLineTest {
    private val rnd = Random(11)
    private val lines = listOf("one two three four", "five six seven eight", "nine ten eleven twelve")

    // Same iris model as GazeCalibrationFiveTest: text x and line y (0..1) to iris h and v.
    private fun s(t: Long, x: Float, y: Float, noise: Float = 0.003f, open: Boolean = true) = GazeSample(
        tMs = t,
        h = 0.42f + 0.16f * x + (rnd.nextFloat() - 0.5f) * 2 * noise,
        faceFound = true,
        eyesOpen = open,
        v = -0.05f + 0.06f * y + (rnd.nextFloat() - 0.5f) * 2 * noise,
    )

    private val withLines = GazeCalibration(0.42f, 0.58f, top = -0.05f, bottom = 0.01f, quality = 0.95f)
    private val twoLook = GazeCalibration(0.42f, 0.58f)

    /** Reads the lines left to right at ~21 samples/s; y says which line unless [flatY]. */
    private fun trace(n: Int = 3, flatY: Boolean = false): List<GazeSample> {
        val out = ArrayList<GazeSample>()
        var t = 0L
        for (line in 0 until n) {
            val y = if (flatY) 0.5f else line / (n - 1f)
            for (i in 0..50) { out += s(t, 0.02f + 0.96f * i / 50f, y); t += 48 }
        }
        return out
    }

    @Test
    fun highlightMovesBeforeTheCountedSweepAndNeverAfter() {
        // Two-look calibration (no line estimate), and five-look with the eyes moving down the lines.
        for ((cal, flat) in listOf(twoLook to true, withLines to false)) {
            val a = GazeSweepAnalyzer(cal, lineTexts = lines)
            var firstDisplay = -1
            var firstCounted = -1
            trace(flatY = flat).forEachIndexed { i, smp ->
                a.add(smp)
                if (firstDisplay < 0 && a.displayLine == 1) firstDisplay = i
                if (firstCounted < 0 && a.currentLine == 1) firstCounted = i
                assertTrue("highlight behind the count at $i", a.displayLine >= a.currentLine)
            }
            assertTrue(firstCounted > 0)
            assertTrue("highlight should move first ($firstDisplay vs $firstCounted)", firstDisplay < firstCounted)
            assertEquals(2, a.displayLine)
        }
    }

    @Test
    fun countsAreTheSameAsBefore() {
        // displayLine is extra state only: lines, re-reads and pauses must not change.
        val withText = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        val plain = GazeSweepAnalyzer(twoLook)
        trace().forEach { withText.add(it); plain.add(it) }
        val r1 = withText.result()
        val r2 = plain.result()
        assertEquals(3, r1.linesFollowed)
        assertEquals(r2.linesFollowed, r1.linesFollowed)
        assertEquals(r2.reReads, r1.reReads)
        assertEquals(r2.longPauses, r1.longPauses)
    }

    @Test
    fun aQuickGlanceBackDoesNotLeaveTheHighlightAhead() {
        val a = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        var t = 0L
        for (i in 0..50) { a.add(s(t, 0.02f + 0.96f * i / 50f, 0.5f)); t += 48 }
        // Two samples back at the start (fast check fires), then straight back to the end.
        a.add(s(t, 0.05f, 0.5f)); t += 48
        a.add(s(t, 0.05f, 0.5f)); t += 48
        assertEquals(1, a.displayLine)
        assertEquals(0, a.currentLine)
        repeat(6) { a.add(s(t, 0.97f, 0.5f)); t += 48 }
        assertEquals(0, a.currentLine)
        assertEquals(0, a.displayLine)
        assertEquals(1, a.result().linesFollowed)
    }

    @Test
    fun verticalGazeFixesAMissedSweepAndCanGoBackUp() {
        val a = GazeSweepAnalyzer(withLines, lineTexts = lines)
        var t = 0L
        // Read line 1 only half way (no return sweep), then the eyes sit on line 2.
        for (i in 0..20) { a.add(s(t, 0.02f + 0.4f * i / 20f, 0f)); t += 48 }
        assertEquals(0, a.displayLine)
        repeat(30) { a.add(s(t, 0.3f, 0.5f)); t += 48 }
        assertEquals(1, a.displayLine)
        assertEquals(0, a.currentLine)
        // Back up to line 1 to read it again.
        repeat(30) { a.add(s(t, 0.3f, 0f)); t += 48 }
        assertEquals(0, a.displayLine)
    }

    @Test
    fun aBriefVerticalFlickDoesNotMoveTheHighlight() {
        val a = GazeSweepAnalyzer(withLines, lineTexts = lines)
        var t = 0L
        repeat(20) { a.add(s(t, 0.3f, 0f)); t += 48 }
        repeat(3) { a.add(s(t, 0.3f, 1f)); t += 48 } // ~150 ms
        repeat(20) { a.add(s(t, 0.3f, 0f)); t += 48 }
        assertEquals(0, a.displayLine)
    }

    @Test
    fun verticalGazeIsIgnoredWithoutAGoodCalibration() {
        for (cal in listOf(twoLook, GazeCalibration(0.42f, 0.58f, -0.05f, 0.01f, quality = 0.3f))) {
            val a = GazeSweepAnalyzer(cal, lineTexts = lines)
            var t = 0L
            repeat(60) { a.add(s(t, 0.3f, 1f)); t += 48 }
            assertEquals(0, a.displayLine)
        }
    }

    @Test
    fun highlightStaysOnTheText() {
        val a = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        trace(n = 6, flatY = true).forEach(a::add)
        assertEquals(2, a.displayLine)
        assertTrue(a.result().linesFollowed >= 3)
    }

    @Test
    fun paragraphGapsAreUsedForTheVerticalLine() {
        // Four lines; a wide paragraph gap before the last one.
        val four = listOf("a b", "c d", "e f", "g h")
        val gaps = listOf(0f, 0.15f, 0.3f, 1f)
        val withGaps = GazeSweepAnalyzer(withLines, lineTexts = four, lineY = gaps)
        val even = GazeSweepAnalyzer(withLines, lineTexts = four)
        var t = 0L
        repeat(30) { val smp = s(t, 0.3f, 0.75f); withGaps.add(smp); even.add(smp); t += 48 }
        assertEquals(3, withGaps.displayLine) // 0.75 is past the gap: the last line
        assertEquals(2, even.displayLine) // evenly spaced, 0.75 is the third line
        // A list that doesn't match the lines is ignored (evenly spaced, as before).
        val wrongSize = GazeSweepAnalyzer(withLines, lineTexts = four, lineY = listOf(0f, 1f))
        repeat(30) { wrongSize.add(s(t, 0.3f, 0.75f)); t += 48 }
        assertEquals(2, wrongSize.displayLine)
    }

    @Test
    fun aRestBetweenParagraphsIsNotCountedAgainstSmoothReading() {
        val r = ReadingRhythm(linesFollowed = 5, reReads = 1, longPauses = 2, durationMs = 20_000, trackedFraction = 0.9f)
        assertFalse(r.smooth(5))
        assertTrue(r.smooth(5, paragraphs = 2))
        assertTrue(r.summary(5, paragraphs = 2).startsWith("Reading rhythm: smooth"))
        assertTrue(r.summary(5).contains("re-reading"))
        assertFalse(r.copy(longPauses = 3).smooth(5, paragraphs = 2))
    }

    /** Reads [n] lines, each from [from] to [to] (calibrated x), y flat; returns samples. */
    private fun lines(n: Int, from: Float, to: Float, t0: Long = 0L): List<GazeSample> {
        val out = ArrayList<GazeSample>()
        var t = t0
        repeat(n) { for (i in 0..40) { out += s(t, from + (to - from) * i / 40f, 0.5f); t += 48 } }
        return out
    }

    @Test
    fun highlightMovesWhenTheEyesMoveLessThanDuringCalibration() {
        // rae on the S24: the eyes reached the next line but the highlight stayed. Here each line
        // only spans 0.1..0.45 of the calibrated width, so the counted sweep never fires.
        val a = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        val trace = lines(3, 0.1f, 0.45f)
        val seen = mutableListOf<Int>()
        trace.forEach { a.add(it); seen += a.displayLine }
        assertEquals(0, a.currentLine) // the old check alone stays on the first line
        assertEquals(2, a.displayLine)
        // Each move happens within a few samples of the jump back (41 samples per line).
        assertTrue(seen.indexOf(1) in 41..44)
        assertTrue(seen.indexOf(2) in 82..85)
    }

    @Test
    fun shortLinesMoveTheHighlightWhenTheirEndIsKnown() {
        val trace = lines(2, 0.02f, 0.2f)
        val known = GazeSweepAnalyzer(twoLook, lineTexts = lines, lineEnds = listOf(0.22f, 0.22f, 0.22f))
        val unknown = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        trace.forEach { known.add(it); unknown.add(it) }
        assertEquals(1, known.displayLine)
        assertEquals(0, unknown.displayLine) // too little travel for a full-width line
    }

    @Test
    fun lookingBackAFewWordsDoesNotMoveTheHighlight() {
        val a = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        var t = 0L
        for (i in 0..30) { a.add(s(t, 0.02f + 0.6f * i / 30f, 0.5f)); t += 48 }
        repeat(8) { a.add(s(t, 0.32f, 0.5f)); t += 48 } // back 0.3, then on again
        for (i in 0..20) { a.add(s(t, 0.62f + 0.36f * i / 20f, 0.5f)); t += 48 }
        assertEquals(0, a.displayLine)
        assertEquals(1, a.result().reReads)
    }

    @Test
    fun timingReportsOncePerSecond() {
        val g = GazeTiming()
        var t = 0L
        repeat(30) { i ->
            g.frameArrived(t)
            if (i % 3 != 0) g.result(inferMs = 12, lagMs = 30)
            if (i < 29) assertEquals(null, g.reportIfDue(t))
            t += 34
        }
        val r = g.reportIfDue(t)!!
        assertEquals(30, r.cameraFps, 2)
        assertEquals(20, r.fps, 2)
        assertEquals(12L, r.inferMs)
        assertEquals(30L, r.lagMs)
        assertEquals(null, g.reportIfDue(t + 10))
    }

    private fun assertEquals(expected: Int, actual: Int, tol: Int) =
        assertTrue("expected $expected±$tol, was $actual", kotlin.math.abs(expected - actual) <= tol)

    @Test
    fun shortLinesMoveTheHighlightOnceTheirEndsAreKnown() {
        // rae's phone: the highlight stayed on the line. The page's line ends were never passed in
        // (always "full width"), so on short lines the eyes never travelled far enough. Here the
        // text ends at 55 % of the card and the eyes cover only part of it (0.05 to 0.25).
        fun read(a: GazeSweepAnalyzer) {
            var t = 0L
            for (line in 0 until 3) {
                for (i in 0..30) { a.add(s(t, 0.05f + 0.20f * i / 30f, 0.5f)); t += 48 }
                repeat(4) { a.add(s(t, 0.05f, 0.5f)); t += 48 }
            }
        }
        val unknown = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        read(unknown)
        assertEquals("before: full-width lines need more travel", 0, unknown.displayLine)

        val known = GazeSweepAnalyzer(twoLook, lineTexts = lines)
        known.updateLineEnds(listOf(0.55f, 0.55f, 0.55f))
        read(known)
        assertEquals(2, known.displayLine)
        assertEquals("counts are not touched", unknown.result().linesFollowed, known.result().linesFollowed)
    }
}
