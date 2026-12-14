package com.aksharlens.lens.hand

import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint

/**
 * Smooths the raw MediaPipe fingertip (RISKS R4): exponential moving average with [alpha],
 * and the last tip is kept for [holdMs] when a frame misses the hand, so the highlight does
 * not blink. A jump larger than [snapDistance] resets the average (the finger really moved).
 */
class FingerSmoother(
    private val alpha: Float = 0.5f,
    private val holdMs: Long = 200L,
    private val snapDistance: Float = 0.15f,
) {
    private var last: FingerTip? = null

    fun update(raw: FingerTip?, nowMs: Long): FingerTip? {
        val prev = last
        if (raw == null) {
            if (prev != null && nowMs - prev.timestampMs <= holdMs) return prev
            last = null
            return null
        }
        val p = raw.position
        val next = if (prev == null || dist(prev.position, p) > snapDistance) {
            raw
        } else {
            val q = prev.position
            raw.copy(position = NPoint(q.x + alpha * (p.x - q.x), q.y + alpha * (p.y - q.y)))
        }
        last = next
        return next
    }

    fun reset() {
        last = null
    }

    private fun dist(a: NPoint, b: NPoint): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
