package com.aksharlens.lens.gaze

import com.aksharlens.lens.gaze.GazeCalibration.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Polish plan tasks 30-32: five-point calibration, head-turn correction, guided word estimate. */
class GazeCalibrationFiveTest {
    private val rnd = Random(9)

    // Iris model: looking at text x (0..1) and line y (0..1) with the head turned by yaw/pitch.
    private fun sample(t: Long, x: Float, y: Float, yaw: Float = 0f, pitch: Float = 0f, noise: Float = 0.003f, open: Boolean = true) =
        GazeSample(
            tMs = t,
            h = 0.42f + 0.16f * x - yaw + (rnd.nextFloat() - 0.5f) * 2 * noise,
            faceFound = true,
            eyesOpen = open,
            v = -0.05f + 0.06f * y - pitch + (rnd.nextFloat() - 0.5f) * 2 * noise,
            yaw = yaw,
            pitch = pitch,
        )

    private fun looks(noise: Float = 0.003f, flatV: Boolean = false): Map<Target, List<List<GazeSample>>> =
        Target.entries.associateWith { t ->
            List(2) { rep -> List(15) { sample(it * 66L + rep * 5_000L, t.x, if (flatV) 0.5f else t.y, noise = noise) } }
        }

    @Test
    fun fivePointsGiveLineAndPosition() {
        val fit = GazeCalibration.fromFive(looks())
        assertTrue(fit.good)
        val c = fit.cal!!
        assertTrue(c.hasLines)
        assertEquals(0.25f, c.mapX(sample(0, 0.25f, 0.5f, noise = 0f)), 0.05f)
        assertEquals(1f, c.mapY(sample(0, 0.5f, 1f, noise = 0f)), 0.1f)
        assertTrue(c.quality > 0.9f)
    }

    @Test
    fun turningTheHeadIsNotReadAsMovingTheEyes() {
        val c = GazeCalibration.fromFive(looks()).cal!!
        val straight = c.mapX(sample(0, 0.3f, 0.5f, noise = 0f))
        val turned = c.mapX(sample(0, 0.3f, 0.5f, yaw = 0.08f, noise = 0f))
        assertEquals(straight, turned, 0.02f)
        val tilted = c.mapY(sample(0, 0.5f, 0.5f, pitch = 0.05f, noise = 0f))
        assertEquals(0.5f, tilted, 0.1f)
    }

    @Test
    fun noisyLooksAskForAGentleRedo() {
        val fit = GazeCalibration.fromFive(looks(noise = 0.12f))
        assertFalse(fit.good)
    }

    @Test
    fun eyesThatDoNotMoveUpAndDownGiveNoLines() {
        val fit = GazeCalibration.fromFive(looks(flatV = true))
        assertNotNull(fit.cal)
        assertFalse(fit.cal!!.hasLines)
        assertFalse(fit.good)
    }

    @Test
    fun noLooksNoCalibration() {
        assertNull(GazeCalibration.fromFive(emptyMap()).cal)
    }

    @Test
    fun wordAlongTheLine() {
        val line = "बच्चे स्कूल जा रहे थे।"
        assertEquals("बच्चे", GazeSweepAnalyzer.wordAt(line, 0.05f))
        assertEquals("थे", GazeSweepAnalyzer.wordAt(line, 0.98f))
        assertEquals("morning", GazeSweepAnalyzer.wordAt("It was early in the morning.", 0.95f))
    }

    @Test
    fun confidentPauseIsPlacedOnAWordAndTheLineIsFollowed() {
        val c = GazeCalibration.fromFive(looks()).cal!!
        val lines = listOf("It was early in the morning.", "The children walked to school.", "The teacher opened the book.")
        val a = GazeSweepAnalyzer(c, lineTexts = lines)
        var t = 0L
        // Line 1 read steadily.
        for (i in 0..30) { a.add(sample(t, i / 30f, 0f, noise = 0.001f)); t += 66 }
        // Line 2: read to "walked", then a long pause there.
        for (i in 0..14) { a.add(sample(t, i / 30f, 0.5f, noise = 0.001f)); t += 66 }
        assertEquals(1, a.currentLine)
        repeat(30) { a.add(sample(t, 14 / 30f, 0.5f, noise = 0.001f)); t += 66 }
        val r = a.result()
        assertEquals(1, r.longPauses)
        assertEquals(listOf("walked"), r.pauseWords)
        assertTrue(r.whereNote()!!.contains("walked"))
    }

    @Test
    fun unsureEstimateNamesNoWord() {
        val weak = GazeCalibration(0.42f, 0.58f, quality = 0.3f)
        val a = GazeSweepAnalyzer(weak, lineTexts = listOf("It was early in the morning."))
        var t = 0L
        for (i in 0..10) { a.add(sample(t, i / 20f, 0f)); t += 66 }
        repeat(30) { a.add(sample(t, 0.5f, 0f)); t += 66 }
        val r = a.result()
        assertEquals(1, r.longPauses)
        assertTrue(r.pauseWords.isEmpty())
        assertNull(r.whereNote())
    }

    @Test
    fun samplesRightAfterABlinkAreSkipped() {
        val c = GazeCalibration.fromFive(looks()).cal!!
        val a = GazeSweepAnalyzer(c, lineTexts = listOf("a b c d e f g"))
        a.add(sample(0, 0.1f, 0f))
        a.add(sample(30, 0.1f, 0f, open = false))
        // Eyes just reopened: a wild reading is ignored, so no re-read is counted.
        a.add(sample(60, -0.5f, 0f))
        a.add(sample(100, -0.5f, 0f))
        assertEquals(0, a.result().reReads)
    }

    @Test
    fun smallEyeMovesStillCalibrateAndAShakyHeadEstimateIsLeftOut() {
        // A phone at arm's length: the eyes move only 0.03 across the text, and the head-turn
        // estimate jitters more than that. The eyes alone still give a usable map.
        val r = Random(4)
        val looks = Target.entries.associateWith { t ->
            List(2) { rep ->
                List(8) {
                    val yaw = (r.nextFloat() - 0.5f) * 0.08f
                    GazeSample(it * 120L + rep * 5_000L, 0.48f + 0.03f * t.x - yaw + yaw + (r.nextFloat() - 0.5f) * 0.004f, true, true,
                        v = -0.02f + 0.03f * t.y + (r.nextFloat() - 0.5f) * 0.004f, yaw = yaw)
                }
            }
        }
        val fit = GazeCalibration.fromFive(looks)
        val c = fit.cal!!
        assertFalse(c.useHead)
        assertTrue("quality ${c.quality}", c.quality > 0.8f)
        assertEquals(1f, c.mapX(GazeSample(0, 0.51f, true, true, yaw = 0.03f)), 0.1f)
        assertTrue(GazeCalibration.describe(looks).startsWith("left 16/16"))
    }

    /**
     * Phone trace 2026-12-20: the head-tilt estimate wandered between the left, centre and right
     * looks by as much as its whole top-to-bottom span, while the eyes alone stayed put. Lines
     * must then come from the eyes alone.
     */
    @Test
    fun wanderingHeadTiltIsNotUsedForLines() {
        // The pitch estimate wanders on its own (not a real head movement: the eyes don't move with it).
        val wander = mapOf(Target.LEFT to 0.04f, Target.CENTRE to -0.01f, Target.RIGHT to 0.02f, Target.TOP to 0f, Target.BOTTOM to 0f)
        val looks = Target.entries.associateWith { t ->
            List(2) { rep ->
                List(15) {
                    val s = sample(it * 66L + rep * 5_000L, t.x, t.y)
                    s.copy(pitch = (wander[t] ?: 0f) + if (rep == 1) 0.015f else 0f)
                }
            }
        }
        val c = GazeCalibration.fromFive(looks).cal!!
        assertTrue(c.hasLines)
        assertFalse(c.vHead)
        assertEquals(1f, c.mapY(sample(0, 0.5f, 1f, noise = 0f).copy(pitch = 0.04f)), 0.1f)
    }
}
