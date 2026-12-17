package com.aksharlens.lens.hand

import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** One Euro smoothing: steady when resting, quick when moving (polish plan task 4). */
class FingerSmootherTest {
    private fun tip(x: Float, y: Float, t: Long) = FingerTip(NPoint(x, y), 1f, t)

    @Test
    fun restingFingerJitterIsReduced() {
        val s = FingerSmoother()
        val rnd = Random(3)
        var rawSpread = 0f
        var outSpread = 0f
        var prevOut = 0.5f
        var prevRaw = 0.5f
        for (i in 0 until 90) {
            val t = i * 33L
            val raw = 0.5f + (rnd.nextFloat() - 0.5f) * 0.012f
            val out = s.update(tip(raw, 0.5f, t), t)!!.position.x
            if (i > 10) {
                rawSpread += kotlin.math.abs(raw - prevRaw)
                outSpread += kotlin.math.abs(out - prevOut)
            }
            prevRaw = raw
            prevOut = out
        }
        assertTrue("smoothed $outSpread vs raw $rawSpread", outSpread < rawSpread * 0.35f)
    }

    @Test
    fun movingFingerIsFollowedWithLittleLag() {
        val s = FingerSmoother()
        var out = 0f
        // 0.4 of the frame per second, along a line.
        for (i in 0 until 30) {
            val t = i * 33L
            out = s.update(tip(0.2f + 0.4f * t / 1000f, 0.5f, t), t)!!.position.x
        }
        val truth = 0.2f + 0.4f * (29 * 33L) / 1000f
        assertTrue("lag ${truth - out}", truth - out < 0.02f)
    }

    @Test
    fun bigJumpSnaps() {
        val s = FingerSmoother(snapDistance = 0.15f)
        s.update(tip(0.2f, 0.5f, 0), 0)
        assertEquals(0.8f, s.update(tip(0.8f, 0.5f, 33), 33)!!.position.x, 1e-6f)
    }

    @Test
    fun holdsTheLastTipBriefly() {
        val s = FingerSmoother(holdMs = 200)
        s.update(tip(0.5f, 0.5f, 100), 100)
        assertEquals(0.5f, s.update(null, 250)!!.position.x, 1e-6f)
        assertNull(s.update(null, 320))
    }
}
