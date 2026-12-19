package com.aksharlens.lens.gaze

import kotlin.random.Random

/**
 * A simulated reader for tests: eyes follow a [DotScript] after a reaction time, and the camera
 * reports them with noise, a gain the calibration got wrong, a slow head drift, blinks and an
 * uneven frame rate, like a phone's front camera.
 */
class GazeSim(
    val noise: Float,
    val seed: Long = 1,
    val gainErr: Float = 0.85f,
    val driftPer10s: Float = 0.08f,
    val lagMs: Long = 220,
    val fps: Float = 18f,
    val noiseY: Float = noise * 2.5f,
) {
    // The calibration the app has: gaze 0.40..0.60 across, -0.05..0.01 down.
    val cal = GazeCalibration(0.40f, 0.60f, top = -0.05f, bottom = 0.01f, quality = 0.9f, noise = noise, useHead = false)

    fun samples(page: ReadingPage, script: DotScript, startMs: Long = 0): List<GazeSample> {
        val rnd = Random(seed)
        val out = ArrayList<GazeSample>()
        var t = 0L
        var nextBlink = 2_500L + rnd.nextLong(2_000)
        while (t < script.durationMs + lagMs) {
            val w = script.wordAt(t - lagMs).coerceAtLeast(0)
            val word = page.words[w]
            val drift = driftPer10s * t / 10_000f
            val x = gainErr * word.x + drift + 0.05f + gauss(rnd) * noise
            val y = gainErr * word.y + drift * 0.5f + gauss(rnd) * noiseY
            val blinking = t in nextBlink until nextBlink + 150
            if (t >= nextBlink + 150) nextBlink = t + 3_000 + rnd.nextLong(3_000)
            out += GazeSample(
                tMs = startMs + t,
                h = cal.left + (cal.right - cal.left) * x,
                faceFound = true,
                eyesOpen = !blinking,
                v = cal.top + (cal.bottom - cal.top) * y,
            )
            t += (1000f / fps * (0.7f + 0.6f * rnd.nextFloat())).toLong()
        }
        return out
    }

    private fun gauss(r: Random): Float {
        val u = r.nextDouble().coerceAtLeast(1e-9)
        val v = r.nextDouble()
        return (kotlin.math.sqrt(-2 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)).toFloat()
    }
}
