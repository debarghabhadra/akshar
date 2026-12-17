package com.aksharlens.lens.hand

import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.lens.filter.OneEuroFilter

/**
 * Smooths the raw fingertip (RISKS R4, polish plan task 4) with a One Euro filter per axis:
 * a resting finger is held steady, a moving finger is followed with little lag.
 * The last tip is kept for [holdMs] when a frame misses the hand, so the highlight does not
 * blink. A jump larger than [snapDistance] restarts the filter (the finger really moved).
 */
class FingerSmoother(
    private val minCutoff: Float = 1.2f,
    private val beta: Float = 12f,
    private val holdMs: Long = 400L,
    private val snapDistance: Float = 0.15f,
) {
    private val fx = OneEuroFilter(minCutoff, beta)
    private val fy = OneEuroFilter(minCutoff, beta)
    private var last: FingerTip? = null

    fun update(raw: FingerTip?, nowMs: Long): FingerTip? {
        val prev = last
        if (raw == null) {
            if (prev != null && nowMs - prev.timestampMs <= holdMs) return prev
            last = null
            fx.reset()
            fy.reset()
            return null
        }
        val p = raw.position
        if (prev == null || dist(prev.position, p) > snapDistance) {
            fx.reset()
            fy.reset()
        }
        val next = raw.copy(position = NPoint(fx.filter(p.x, nowMs), fy.filter(p.y, nowMs)))
        last = next
        return next
    }

    fun reset() {
        last = null
        fx.reset()
        fy.reset()
    }

    private fun dist(a: NPoint, b: NPoint): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
