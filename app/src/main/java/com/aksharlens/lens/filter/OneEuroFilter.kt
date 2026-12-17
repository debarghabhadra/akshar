package com.aksharlens.lens.filter

import kotlin.math.PI
import kotlin.math.abs

/**
 * One Euro filter (Casiez, Roussel and Vogel, CHI 2012): a low-pass filter whose cut-off rises
 * with speed. Slow or resting input is smoothed hard (no jitter); fast input is followed closely
 * (little lag). [minCutoff] is in Hz, [beta] in Hz per unit/second of speed.
 */
class OneEuroFilter(
    private val minCutoff: Float = 1.0f,
    private val beta: Float = 0.0f,
    private val dCutoff: Float = 1.0f,
) {
    private var x = Float.NaN
    private var dx = 0f
    private var lastMs = 0L

    val value: Float get() = x

    fun filter(value: Float, tMs: Long): Float {
        if (x.isNaN()) {
            x = value
            dx = 0f
            lastMs = tMs
            return value
        }
        val dt = ((tMs - lastMs).coerceAtLeast(1L)) / 1000f
        lastMs = tMs
        val rawDx = (value - x) / dt
        dx += alpha(dCutoff, dt) * (rawDx - dx)
        val cutoff = minCutoff + beta * abs(dx)
        x += alpha(cutoff, dt) * (value - x)
        return x
    }

    fun reset() {
        x = Float.NaN
        dx = 0f
    }

    private fun alpha(cutoff: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }
}
