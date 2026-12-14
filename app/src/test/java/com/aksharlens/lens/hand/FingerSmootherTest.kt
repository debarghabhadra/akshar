package com.aksharlens.lens.hand

import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FingerSmootherTest {
    private fun tip(x: Float, y: Float, t: Long) = FingerTip(NPoint(x, y), 1f, t)

    @Test
    fun averagesSmallMoves() {
        val s = FingerSmoother(alpha = 0.5f)
        s.update(tip(0.50f, 0.50f, 0), 0)
        val out = s.update(tip(0.52f, 0.50f, 33), 33)!!
        assertEquals(0.51f, out.position.x, 1e-6f)
    }

    @Test
    fun bigJumpSnaps() {
        val s = FingerSmoother(alpha = 0.5f, snapDistance = 0.15f)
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
