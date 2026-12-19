package com.aksharlens.lens.gaze

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class IrisRefinerTest {
    /** A synthetic eye: light sclera, dark iris disc (anti-aliased) at (cx, cy), noise. */
    private fun eye(w: Int, h: Int, cx: Float, cy: Float, r: Float, noise: Float, rnd: Random): FloatArray =
        FloatArray(w * h) { i ->
            val x = (i % w).toFloat(); val y = (i / w).toFloat()
            val d = kotlin.math.hypot(x - cx, y - cy)
            val cover = (r + 0.5f - d).coerceIn(0f, 1f)
            200f * (1 - cover) + 50f * cover + (rnd.nextFloat() - 0.5f) * 2 * noise
        }

    @Test
    fun findsTheIrisToAFractionOfAPixel() {
        val rnd = Random(4)
        var worst = 0f
        var sumErr = 0f
        var n = 0
        for (k in 0 until 40) {
            val cx = 24f + rnd.nextFloat() * 12f
            val cy = 15f + rnd.nextFloat() * 4f
            val img = eye(60, 34, cx, cy, 11f, 12f, rnd)
            // The landmarker's guess is off by up to 2 px.
            val g = IrisRefiner.refine(img, 60, 34, cx + (rnd.nextFloat() - 0.5f) * 4f, cy + (rnd.nextFloat() - 0.5f) * 4f, 11f)!!
            val e = abs(g.first - cx)
            worst = maxOf(worst, e); sumErr += e; n++
        }
        println("iris refiner: mean x error ${sumErr / n} px, worst $worst px")
        assertTrue("mean ${sumErr / n}", sumErr / n < 0.5f)
        assertTrue("worst $worst", worst < 1.5f)
    }

    @Test
    fun aFlatPatchGivesNothing() {
        assertNull(IrisRefiner.refine(FloatArray(60 * 34) { 120f }, 60, 34, 30f, 17f, 11f))
    }
}
