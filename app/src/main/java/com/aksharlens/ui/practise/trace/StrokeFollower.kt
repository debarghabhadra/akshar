package com.aksharlens.ui.practise.trace

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Follows a child's finger along a letter's strokes, one stroke at a time (Duolingo style).
 *
 * Pure Kotlin, in the unit square of [TracePaths]. A stroke starts when the finger comes down
 * near its start (or near where the child stopped last time). From there, progress moves
 * only forward, to the nearest point of the stroke just ahead of it, and only while the
 * finger is within [tolerance] of the stroke (a finger-wide band around the drawn track).
 * A stroke is done when progress reaches its end; then the next stroke starts.
 */
class StrokeFollower(
    strokes: List<StrokeGuide>,
    private val tolerance: Float = 0.14f,
    private val startRadius: Float = 0.16f,
) {
    data class Feedback(
        val onPath: Boolean,
        val moved: Boolean = false,
        val tick: Boolean = false,
        val strokeDone: Boolean = false,
        val letterDone: Boolean = false,
    )

    private class Line(val xs: FloatArray, val ys: FloatArray, val cum: FloatArray) {
        val length: Float get() = cum.last()
    }

    private val lines: List<Line> = strokes.map { st ->
        val xs = FloatArray(st.points.size) { st.points[it].x }
        val ys = FloatArray(st.points.size) { st.points[it].y }
        val cum = FloatArray(xs.size)
        for (i in 1 until xs.size) cum[i] = cum[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        Line(xs, ys, cum)
    }

    val strokeCount: Int get() = lines.size
    private val totalLength = lines.sumOf { it.length.toDouble() }.toFloat().coerceAtLeast(1e-4f)

    /** The stroke the child is on now; equals [strokeCount] when the letter is done. */
    var strokeIndex: Int = 0
        private set

    /** Distance travelled along the current stroke. */
    var progress: Float = 0f
        private set

    private var engaged = false
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var lastTickAt = 0f

    /** Finger samples on and off the band (for the skill memory; never shown). */
    var onSamples = 0
        private set
    var offSamples = 0
        private set

    val isComplete: Boolean get() = strokeIndex >= lines.size

    /** Share of the whole letter traced so far, 0..1. */
    val coverage: Float
        get() {
            if (isComplete) return 1f
            val done = lines.take(strokeIndex).sumOf { it.length.toDouble() }.toFloat() + progress
            return (done / totalLength).coerceIn(0f, 1f)
        }

    /** Fraction of stroke [i] that is done: 1 for finished strokes, 0 for later ones. */
    fun fractionOf(i: Int): Float = when {
        i < strokeIndex -> 1f
        i > strokeIndex || isComplete -> if (isComplete) 1f else 0f
        else -> (progress / lines[i].length.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    }

    /** Where the finger should go next: the start of the current stroke, or where it stopped. */
    fun anchor(): GuidePoint? = if (isComplete) null else pointAt(lines[strokeIndex], progress)

    /** True when the current stroke has been started (the dot moves along with the child). */
    val strokeStarted: Boolean get() = progress > 0f

    fun down(x: Float, y: Float): Feedback {
        lastX = x; lastY = y
        engaged = false
        return step(x, y)
    }

    fun move(x: Float, y: Float): Feedback {
        if (lastX.isNaN()) return down(x, y)
        // Fill in big jumps between samples so a fast finger still counts.
        val d = hypot(x - lastX, y - lastY)
        val n = (d / 0.02f).toInt().coerceIn(1, 20)
        var fb = Feedback(onPath = false)
        var moved = false; var tick = false; var strokeDone = false
        for (k in 1..n) {
            val t = k / n.toFloat()
            fb = step(lastX + (x - lastX) * t, lastY + (y - lastY) * t, count = k == n)
            moved = moved || fb.moved; tick = tick || fb.tick; strokeDone = strokeDone || fb.strokeDone
            if (fb.letterDone) break
        }
        lastX = x; lastY = y
        return fb.copy(moved = moved, tick = tick, strokeDone = strokeDone)
    }

    /**
     * Finger lifted. Progress on the current stroke is kept; the child can carry on from there.
     * A stroke that is mostly done (shaky hands stop short) counts as finished.
     */
    fun up(): Feedback {
        val wasEngaged = engaged
        engaged = false
        lastX = Float.NaN; lastY = Float.NaN
        if (!isComplete && wasEngaged) {
            val line = lines[strokeIndex]
            if (progress >= line.length * FORGIVE_END) return finishStroke()
        }
        return Feedback(onPath = false)
    }

    /** Start the letter again. */
    fun reset() {
        strokeIndex = 0; progress = 0f; engaged = false; lastTickAt = 0f
        lastX = Float.NaN; lastY = Float.NaN
    }

    private fun step(x: Float, y: Float, count: Boolean = true): Feedback {
        if (isComplete) return Feedback(onPath = true)
        val line = lines[strokeIndex]
        val a = pointAt(line, progress)
        if (!engaged) {
            if (hypot(x - a.x, y - a.y) <= startRadius) engaged = true
            else {
                if (count) offSamples++
                return Feedback(onPath = false)
            }
        }
        // A dot: touching it is enough.
        if (line.length < 0.03f) return finishStroke()

        val window = progress + LOOKAHEAD
        val (s, dist) = nearest(line, progress, min(window, line.length), x, y)
        if (dist > tolerance) {
            if (count) offSamples++
            return Feedback(onPath = false)
        }
        if (count) onSamples++
        var moved = false
        var tick = false
        if (s > progress) {
            progress = s
            moved = true
            val done = lines.take(strokeIndex).sumOf { it.length.toDouble() }.toFloat() + progress
            if (done - lastTickAt >= TICK_EVERY) { tick = true; lastTickAt = done }
        }
        if (line.length - progress <= END_SLACK) return finishStroke()
        // Near the end of the stroke with most of it done: a finger slightly to one side counts.
        val end = line.length
        if (progress >= end * 0.7f && hypot(x - line.xs.last(), y - line.ys.last()) <= tolerance * 0.8f) return finishStroke()
        return Feedback(onPath = true, moved = moved, tick = tick)
    }

    private fun finishStroke(): Feedback {
        strokeIndex++
        progress = 0f
        engaged = false
        return Feedback(onPath = true, moved = true, strokeDone = true, letterDone = isComplete)
    }

    /** Nearest point to (x, y) on [line] between arc lengths [from] and [to]: (arc length, distance). */
    private fun nearest(line: Line, from: Float, to: Float, x: Float, y: Float): Pair<Float, Float> {
        var bestS = from
        var bestD = Float.MAX_VALUE
        for (i in 1 until line.xs.size) {
            val s0 = line.cum[i - 1]; val s1 = line.cum[i]
            if (s1 < from || s0 > to) continue
            val segLen = s1 - s0
            if (segLen <= 0f) continue
            val dx = line.xs[i] - line.xs[i - 1]; val dy = line.ys[i] - line.ys[i - 1]
            var t = ((x - line.xs[i - 1]) * dx + (y - line.ys[i - 1]) * dy) / (segLen * segLen)
            t = t.coerceIn(0f, 1f)
            var s = s0 + t * segLen
            s = s.coerceIn(max(from, s0), min(to, s1))
            val tt = (s - s0) / segLen
            val px = line.xs[i - 1] + dx * tt; val py = line.ys[i - 1] + dy * tt
            val d = hypot(x - px, y - py)
            if (d < bestD) { bestD = d; bestS = s }
        }
        return bestS to bestD
    }

    companion object {
        /** How far ahead along the stroke the finger may be matched (stops loops jumping to the end). */
        const val LOOKAHEAD = 0.25f
        /** On lifting, a stroke this far along counts as done. */
        const val FORGIVE_END = 0.8f
        /** A stroke counts as done this close to its end. */
        const val END_SLACK = 0.035f
        /** A soft haptic tick every so often while the stroke fills. */
        const val TICK_EVERY = 0.12f
    }

    private fun pointAt(line: Line, s: Float): GuidePoint {
        for (i in 1 until line.xs.size) {
            if (s <= line.cum[i]) {
                val seg = line.cum[i] - line.cum[i - 1]
                val t = if (seg > 0f) (s - line.cum[i - 1]) / seg else 0f
                return GuidePoint(line.xs[i - 1] + (line.xs[i] - line.xs[i - 1]) * t, line.ys[i - 1] + (line.ys[i] - line.ys[i - 1]) * t)
            }
        }
        return GuidePoint(line.xs.last(), line.ys.last())
    }
}
