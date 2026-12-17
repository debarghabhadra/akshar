package com.aksharlens.ui.practise.trace

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Follows a child's finger along a letter's strokes, one stroke at a time (Duolingo style).
 *
 * Pure Kotlin, in the unit square of [TracePaths]. The rules are strict on purpose, so that
 * scribbling over the letter does not fill it:
 *  - A stroke starts only when the finger comes down near its start dot (or near where the
 *    child stopped last time).
 *  - The finger must stay inside a narrow band around the stroke ([band], about 7 % of the box,
 *    or the stroke's own tolerance from Stroke Studio).
 *  - Progress moves only forward, and only by continuous movement: one touch sample can move it
 *    at most a little further than the finger itself moved. Going backwards gives nothing.
 *  - Ink outside the band is counted. Past [SCRIBBLE_LIMIT] the stroke clears ([Feedback.scribble]).
 *  - When a stroke is finished, its shape is compared with the template (discrete Fréchet
 *    distance after resampling). A stroke that went the wrong way or wandered clears
 *    ([Feedback.shapeMiss]); a good one snaps to clean ink (the screen draws the template).
 */
class StrokeFollower(
    strokes: List<StrokeGuide>,
    private val band: Float = BAND,
    private val startRadius: Float = band * 1.6f,
    /** Per-stroke band from Stroke Studio (Hindi). Clamped to a strict range. */
    tolerances: List<Float>? = null,
) {
    data class Feedback(
        val onPath: Boolean,
        val moved: Boolean = false,
        val tick: Boolean = false,
        val strokeDone: Boolean = false,
        val letterDone: Boolean = false,
        /** Too much ink outside the band: the current stroke was cleared. */
        val scribble: Boolean = false,
        /** The finished stroke's shape or direction did not match: it was cleared. */
        val shapeMiss: Boolean = false,
    )

    private class Line(val pts: List<GuidePoint>, val xs: FloatArray, val ys: FloatArray, val cum: FloatArray) {
        val length: Float get() = cum.last()
    }

    private val lines: List<Line> = strokes.map { st ->
        val xs = FloatArray(st.points.size) { st.points[it].x }
        val ys = FloatArray(st.points.size) { st.points[it].y }
        val cum = FloatArray(xs.size)
        for (i in 1 until xs.size) cum[i] = cum[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        Line(st.points, xs, ys, cum)
    }

    private val bands: FloatArray = FloatArray(lines.size) { i ->
        tolerances?.getOrNull(i)?.coerceIn(MIN_BAND, MAX_BAND) ?: band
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

    /** Ink outside the band on the current stroke (box units). */
    var offInk: Float = 0f
        private set

    /** The finger's path on the current stroke since it engaged (for the shape check). */
    private val ink = mutableListOf<GuidePoint>()

    /** Finger samples on and off the band (for the skill memory; never shown). */
    var onSamples = 0
        private set
    var offSamples = 0
        private set

    /** Strokes cleared for scribbling or a wrong shape (for the skill memory; never shown). */
    var retries = 0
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
        isComplete || i < strokeIndex -> 1f
        i > strokeIndex -> 0f
        else -> (progress / lines[i].length.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    }

    /** Where the finger should go next: the start of the current stroke, or where it stopped. */
    fun anchor(): GuidePoint? = if (isComplete) null else pointAt(lines[strokeIndex], progress)

    /** True when the current stroke has been started (the dot moves along with the child). */
    val strokeStarted: Boolean get() = progress > 0f

    fun down(x: Float, y: Float): Feedback {
        lastX = x; lastY = y
        engaged = false
        // Nothing of this stroke is done yet, so ink from before (a finger sliding on past the
        // last stroke's end) is not part of it and must not fail its shape check.
        if (progress == 0f) ink.clear()
        return step(x, y, budget = 0f, stepLen = 0f)
    }

    fun move(x: Float, y: Float): Feedback {
        if (lastX.isNaN()) return down(x, y)
        val d = hypot(x - lastX, y - lastY)
        // Progress may move only about as far as the finger did: no jumping ahead.
        var budget = d * ADVANCE_RATIO + ADVANCE_SLACK
        // Fill in big jumps between samples so a fast finger still counts.
        val n = (d / 0.015f).toInt().coerceIn(1, 60)
        var fb = Feedback(onPath = false)
        var moved = false; var tick = false; var strokeDone = false
        for (k in 1..n) {
            val t = k / n.toFloat()
            val before = progress
            val idx = strokeIndex
            fb = step(lastX + (x - lastX) * t, lastY + (y - lastY) * t, budget, d / n, count = k == n)
            if (strokeIndex == idx) budget = (budget - (progress - before)).coerceAtLeast(0f)
            else budget = ADVANCE_SLACK // a new stroke starts with a fresh, small budget
            moved = moved || fb.moved; tick = tick || fb.tick; strokeDone = strokeDone || fb.strokeDone
            if (fb.letterDone || fb.scribble || fb.shapeMiss) break
        }
        lastX = x; lastY = y
        return fb.copy(moved = moved || fb.moved, tick = tick, strokeDone = strokeDone || fb.strokeDone)
    }

    /**
     * Finger lifted. Progress on the current stroke is kept; the child carries on from there.
     * A stroke that is nearly done (shaky hands stop short) counts as finished.
     */
    fun up(): Feedback {
        val wasEngaged = engaged
        engaged = false
        lastX = Float.NaN; lastY = Float.NaN
        if (!isComplete && wasEngaged) {
            val line = lines[strokeIndex]
            // Nearly done: 80 % of the way, or within a finger's width of the end.
            if (line.length >= DOT_LEN && progress > 0f &&
                (progress >= line.length * FORGIVE_END || line.length - progress <= bands[strokeIndex])
            ) return finishStroke()
        }
        return Feedback(onPath = false)
    }

    /** Start the letter again. */
    fun reset() {
        strokeIndex = 0; lastTickAt = 0f
        clearStroke()
        lastX = Float.NaN; lastY = Float.NaN
    }

    private fun clearStroke() {
        progress = 0f; engaged = false; offInk = 0f; ink.clear()
    }

    private fun step(x: Float, y: Float, budget: Float, stepLen: Float, count: Boolean = true): Feedback {
        if (isComplete) return Feedback(onPath = true)
        val line = lines[strokeIndex]
        val tol = bands[strokeIndex]
        if (!engaged) {
            val a = pointAt(line, progress)
            if (hypot(x - a.x, y - a.y) <= max(startRadius, tol * 1.3f)) {
                engaged = true
            } else {
                if (count) offSamples++
                return Feedback(onPath = false)
            }
        }
        // A dot: touching it is enough.
        if (line.length < DOT_LEN) return finishStroke()

        val window = min(progress + LOOKAHEAD, line.length)
        val (s, dist) = nearest(line, progress, window, x, y)
        if (dist > tol) {
            // Back along the stroke is not scribbling: it just gives no progress.
            val (back, onStroke) = nearest(line, 0f, progress, x, y)
            if (onStroke <= tol && back < progress) return Feedback(onPath = true)
            ink += GuidePoint(x, y)
            if (count) offSamples++
            offInk += stepLen
            if (offInk > SCRIBBLE_LIMIT) {
                retries++
                clearStroke()
                return Feedback(onPath = false, moved = true, scribble = true)
            }
            return Feedback(onPath = false)
        }
        ink += GuidePoint(x, y)
        if (count) onSamples++
        var moved = false
        var tick = false
        if (s > progress && budget > 0f) {
            progress = min(s, progress + budget)
            moved = true
            val done = lines.take(strokeIndex).sumOf { it.length.toDouble() }.toFloat() + progress
            if (done - lastTickAt >= TICK_EVERY) { tick = true; lastTickAt = done }
        }
        if (line.length - progress <= END_SLACK) return finishStroke()
        return Feedback(onPath = true, moved = moved, tick = tick)
    }

    private fun finishStroke(): Feedback {
        val line = lines[strokeIndex]
        if (line.length >= DOT_LEN && !shapeMatches(line)) {
            retries++
            clearStroke()
            return Feedback(onPath = false, moved = true, shapeMiss = true)
        }
        strokeIndex++
        clearStroke()
        return Feedback(onPath = true, moved = true, strokeDone = true, letterDone = isComplete)
    }

    /** The traced path against the part of the template it covered, by shape and direction. */
    private fun shapeMatches(line: Line): Boolean {
        if (ink.size < 2) return true
        val upTo = max(progress, line.length * 0.5f) / line.length.coerceAtLeast(1e-4f)
        val ref = TraceDemo.prefix(line.pts, upTo.coerceIn(0f, 1f))
        val d = ShapeMatch.frechet(ShapeMatch.resample(ink, 24), ShapeMatch.resample(ref, 24))
        return d <= max(SHAPE_LIMIT, bands[strokeIndex] * 1.6f)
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
        /** Half-width of the band the finger must stay in, in box units (about 7 % of the box). */
        const val BAND = 0.07f
        const val MIN_BAND = 0.05f
        const val MAX_BAND = 0.09f
        /** How far ahead along the stroke the finger may be matched (stops loops jumping to the end). */
        const val LOOKAHEAD = 0.12f
        /** Progress per sample is capped at this times the finger's own movement, plus [ADVANCE_SLACK]. */
        const val ADVANCE_RATIO = 1.5f
        const val ADVANCE_SLACK = 0.012f
        /** Ink outside the band allowed on one stroke before it clears. */
        const val SCRIBBLE_LIMIT = 0.25f
        /** Largest Fréchet distance between the traced stroke and the template. */
        const val SHAPE_LIMIT = 0.1f
        /** On lifting, a stroke this far along counts as done. */
        const val FORGIVE_END = 0.8f
        /** A stroke counts as done this close to its end. */
        const val END_SLACK = 0.03f
        /** Strokes shorter than this are dots: touching them is enough. */
        const val DOT_LEN = 0.03f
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
