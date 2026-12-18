package com.aksharlens.lens.gaze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Look-backs: small jumps back along a line, set by the child's own gaze noise, and back up a line. */
class GazeLookBackTest {
    private val rnd = Random(3)
    private fun s(t: Long, x: Float, y: Float = 0f, noise: Float = 0.003f) = GazeSample(
        tMs = t,
        h = 0.42f + 0.16f * x + (rnd.nextFloat() - 0.5f) * 2 * noise,
        faceFound = true,
        eyesOpen = true,
        v = -0.05f + 0.06f * y + (rnd.nextFloat() - 0.5f) * 2 * noise,
    )

    // A steady child: noise of about 0.02 text widths, measured during calibration.
    private val steady = GazeCalibration(0.42f, 0.58f, top = -0.05f, bottom = 0.01f, quality = 0.95f, noise = 0.02f)

    /** Reads one line, with a short jump back of [back] text widths when the eyes reach [at]. */
    private fun readLine(a: GazeSweepAnalyzer, t0: Long, y: Float, back: Float = 0f, at: Float = 0.6f, backMs: Long = 200): Long {
        var t = t0
        var done = false
        for (i in 0..40) {
            val x = 0.02f + 0.96f * i / 40f
            if (!done && back > 0f && x >= at) {
                done = true
                repeat((backMs / 48).toInt()) { a.add(s(t, x - back, y)); t += 48 }
            }
            a.add(s(t, x, y)); t += 48
        }
        return t
    }

    @Test
    fun aOneWordJumpBackIsCaughtWithASteadyCalibration() {
        val a = GazeSweepAnalyzer(steady, lineTexts = listOf("We went to the park."))
        readLine(a, 0, 0f, back = 0.11f)
        assertEquals(1, a.result().reReads)
        // The old fixed size (0.15 of the line) would have missed it.
        val old = GazeSweepAnalyzer(GazeCalibration(0.42f, 0.58f), lineTexts = listOf("We went to the park."))
        readLine(old, 0, 0f, back = 0.11f)
        assertEquals(0, old.result().reReads)
    }

    @Test
    fun theSizeFollowsTheChildsNoise() {
        assertEquals(0.07f, GazeSweepAnalyzer(steady.copyNoise(0.01f)).lookBackDrop, 1e-4f)
        assertEquals(0.09f, GazeSweepAnalyzer(steady.copyNoise(0.03f)).lookBackDrop, 1e-4f)
        assertEquals(0.15f, GazeSweepAnalyzer(steady.copyNoise(0.2f)).lookBackDrop, 1e-4f)
        assertEquals(0.15f, GazeSweepAnalyzer(GazeCalibration(0.42f, 0.58f)).lookBackDrop, 1e-4f)
    }

    @Test
    fun smoothReadingOverSeveralLinesHasNoLookBacks() {
        val lines = listOf("It was early morning.", "The children walked", "to school together.", "The sun was bright.")
        val a = GazeSweepAnalyzer(steady, lineTexts = lines, lineY = listOf(0f, 1 / 3f, 2 / 3f, 1f))
        var t = 0L
        lines.indices.forEach { i -> t = readLine(a, t, i / 3f) }
        val r = a.result()
        assertEquals(0, r.reReads)
        assertEquals(4, r.linesFollowed)
    }

    @Test
    fun goingBackUpALineCountsOnce() {
        val lines = listOf("It was early morning.", "The children walked", "to school together.", "The sun was bright.")
        val a = GazeSweepAnalyzer(steady, lineTexts = lines, lineY = listOf(0f, 1 / 3f, 2 / 3f, 1f))
        var t = readLine(a, 0, 0f)
        t = readLine(a, t, 1 / 3f)
        // Back up to the first line for a moment, then on with the third.
        repeat(12) { a.add(s(t, 0.4f, 0f)); t += 48 }
        readLine(a, t, 2 / 3f)
        assertEquals(1, a.lookBacksUp)
        assertTrue(a.result().reReads >= 1)
    }

    @Test
    fun pagesAddUp() {
        val p = ReadingRhythm(4, 1, 0, 10_000, 0.9f, reReadWords = listOf("went"))
        val q = ReadingRhythm(3, 2, 1, 5_000, 0.6f)
        val r = ReadingRhythm.combine(listOf(p, q))
        assertEquals(7, r.linesFollowed)
        assertEquals(3, r.reReads)
        assertEquals(1, r.longPauses)
        assertEquals(15_000, r.durationMs)
        assertEquals(0.8f, r.trackedFraction, 1e-4f)
        assertEquals(listOf("went"), r.reReadWords)
        assertEquals(0, ReadingRhythm.combine(emptyList()).linesFollowed)
    }

    private fun GazeCalibration.copyNoise(n: Float) = GazeCalibration(left, right, top, bottom, quality, n)
}
