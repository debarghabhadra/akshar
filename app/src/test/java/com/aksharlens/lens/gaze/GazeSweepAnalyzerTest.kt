package com.aksharlens.lens.gaze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Silent Reading Check: calibration and reading-rhythm counts on synthetic gaze traces. */
class GazeSweepAnalyzerTest {
    // Raw iris positions for looking at the left and right ends of the text (front camera).
    private val leftH = 0.42f
    private val rightH = 0.58f
    private val cal = GazeCalibration(leftH, rightH)
    private val rnd = Random(5)

    private fun raw(x: Float, noise: Float = 0.004f) = leftH + x * (rightH - leftH) + (rnd.nextFloat() - 0.5f) * 2 * noise

    /** One line read left to right in [ms], with optional jumps back to earlier words. */
    private fun line(t0: Long, ms: Long = 2_400, backAt: List<Float> = emptyList()): Pair<List<GazeSample>, Long> {
        val out = mutableListOf<GazeSample>()
        var t = t0
        var x = 0.02f
        val dt = 66L
        val steps = (ms / dt).toInt()
        val pending = backAt.toMutableList()
        repeat(steps) {
            x += 0.98f / steps
            if (pending.isNotEmpty() && x >= pending.first()) {
                pending.removeAt(0)
                val back = x - 0.3f
                repeat(8) { out += GazeSample(t, raw(back), true, true); t += dt }
            }
            out += GazeSample(t, raw(x), true, true); t += dt
        }
        return out to t
    }

    private fun read(vararg backs: List<Float>, pauseAfterLine: Int = -1, pauseMs: Long = 0): ReadingRhythm {
        val a = GazeSweepAnalyzer(cal)
        var t = 0L
        backs.forEachIndexed { i, b ->
            val (s, end) = line(t, backAt = b)
            s.forEach(a::add)
            t = end
            if (i == pauseAfterLine) {
                val stop = t + pauseMs
                while (t < stop) { a.add(GazeSample(t, raw(0.98f), true, true)); t += 66 }
            }
        }
        return a.result()
    }

    @Test
    fun calibrationFromTwoLooksAndEitherMirror() {
        val l = List(20) { GazeSample(it * 66L, raw(0f), true, true) }
        val r = List(20) { GazeSample(it * 66L, raw(1f), true, true) }
        val c = GazeCalibration.from(l, r)!!
        assertNotNull(c)
        assertEquals(0f, c.map(raw(0f, 0f)), 0.08f)
        assertEquals(1f, c.map(raw(1f, 0f)), 0.08f)
        val mirrored = GazeCalibration.from(r, l)!!
        assertEquals(0f, mirrored.map(raw(1f, 0f)), 0.08f)
    }

    @Test
    fun calibrationNeedsVisibleEyesThatMoved() {
        val blinks = List(20) { GazeSample(it * 66L, raw(0f), true, false) }
        val r = List(20) { GazeSample(it * 66L, raw(1f), true, true) }
        assertNull(GazeCalibration.from(blinks, r))
        val still = List(20) { GazeSample(it * 66L, 0.5f, true, true) }
        assertNull(GazeCalibration.from(still, still))
    }

    @Test
    fun smoothReadingOfThreeLines() {
        val r = read(emptyList(), emptyList(), emptyList())
        assertEquals(3, r.linesFollowed)
        assertEquals(0, r.reReads)
        assertEquals(0, r.longPauses)
        assertTrue(r.enoughData)
        assertTrue(r.smooth(3))
        assertTrue(r.summary(3).startsWith("Reading rhythm: smooth"))
    }

    @Test
    fun reReadingIsCountedButLineBreaksAreNot() {
        val r = read(listOf(0.5f, 0.8f), listOf(0.6f), listOf(0.45f, 0.7f, 0.9f))
        assertEquals(3, r.linesFollowed)
        assertEquals(6, r.reReads)
        assertFalse(r.smooth(3))
        assertTrue(r.summary(3).contains("re-reading"))
    }

    @Test
    fun aLongPauseIsCountedOnce() {
        val r = read(emptyList(), emptyList(), emptyList(), pauseAfterLine = 0, pauseMs = 4_000)
        assertEquals(1, r.longPauses)
    }

    @Test
    fun blinksAndMissingFaceAreSkippedAndReported() {
        val a = GazeSweepAnalyzer(cal)
        val (s, _) = line(0)
        s.forEachIndexed { i, g -> a.add(if (i % 2 == 0) g.copy(faceFound = false, h = Float.NaN) else g) }
        val r = a.result()
        assertEquals(0.5f, r.trackedFraction, 0.05f)
        assertFalse(r.enoughData)
        assertTrue(r.summary(3).contains("couldn't see the eyes"))
    }

    @Test
    fun childSafeWordingInEverySummary() {
        val banned = Regex("\\b(wrong|fail|test|score|dyslexia|diagnos)", RegexOption.IGNORE_CASE)
        listOf(
            read(emptyList(), emptyList(), emptyList()),
            read(listOf(0.5f), listOf(0.5f, 0.8f), listOf(0.6f), pauseAfterLine = 1, pauseMs = 3_000),
            ReadingRhythm(1, 0, 0, 0, 0.1f),
        ).forEach { assertFalse(it.summary(3), banned.containsMatchIn(it.summary(3))) }
    }
}
