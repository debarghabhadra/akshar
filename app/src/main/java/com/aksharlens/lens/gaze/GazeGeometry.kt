package com.aksharlens.lens.gaze

/**
 * One gaze reading. [h] is the iris position between the eye corners (about 0..1), NaN if none.
 * [v] is how far the iris sits above (-) or below (+) the line through the eye corners, in eye
 * widths. [yaw] and [pitch] are the head turn, estimated from where the nose tip sits relative
 * to the eyes (in eye-distance units), 0 when unknown.
 */
data class GazeSample(
    val tMs: Long,
    val h: Float,
    val faceFound: Boolean,
    val eyesOpen: Boolean,
    val v: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    /**
     * [h] measured again on the full-resolution camera picture of the eyes ([IrisRefiner]): the
     * same scale, but much finer steps. NaN when it could not be measured on this frame.
     */
    val hr: Float = Float.NaN,
) {
    /**
     * Head-corrected horizontal gaze (polish plan task 31). When the head turns while the eyes
     * stay on the same spot, the iris moves the other way inside the eye by about as much as
     * the nose moves (both are roughly 0.4 per radian of turn in these units), so their sum
     * stays put. Calibration then maps this to the text, so the scale need not be exact.
     */
    val hc: Float get() = h + yaw

    /** Head-corrected vertical gaze, the same idea with head pitch. */
    val vc: Float get() = v + pitch

    val usable: Boolean get() = faceFound && eyesOpen && !h.isNaN()

    /** Head-corrected refined horizontal gaze. */
    val hrc: Float get() = hr + yaw
}

/** Pure geometry on MediaPipe's 478 face landmarks (indices from the Face Mesh topology). */
object GazeGeometry {
    // Eye corners and iris centres (Face Mesh with refined iris landmarks).
    private const val R_OUTER = 33; private const val R_INNER = 133; private const val R_IRIS = 468
    private const val L_INNER = 362; private const val L_OUTER = 263; private const val L_IRIS = 473
    private const val R_TOP = 159; private const val R_BOTTOM = 145
    private const val L_TOP = 386; private const val L_BOTTOM = 374
    private const val NOSE_TIP = 1

    /** Blink threshold: lid gap / eye width. */
    const val OPEN_RATIO = 0.12f

    fun sample(points: List<Pair<Float, Float>>, tMs: Long): GazeSample? {
        if (points.size <= L_IRIS) return null
        val r = ratio(points, R_OUTER, R_INNER, R_IRIS) ?: return null
        val l = ratio(points, L_INNER, L_OUTER, L_IRIS) ?: return null
        val open = openness(points, R_OUTER, R_INNER, R_TOP, R_BOTTOM) >= OPEN_RATIO &&
            openness(points, L_INNER, L_OUTER, L_TOP, L_BOTTOM) >= OPEN_RATIO
        val v = (vertical(points, R_OUTER, R_INNER, R_IRIS) + vertical(points, L_INNER, L_OUTER, L_IRIS)) / 2f
        val (yaw, pitch) = headPose(points)
        return GazeSample(tMs, (r + l) / 2f, faceFound = true, eyesOpen = open, v = v, yaw = yaw, pitch = pitch)
    }

    /** Landmark indices for one eye: corners (left one in the picture first), iris centre and iris ring. */
    data class EyeIdx(val a: Int, val b: Int, val iris: Int, val ring: IntArray)
    val RIGHT_EYE = EyeIdx(R_OUTER, R_INNER, R_IRIS, intArrayOf(469, 470, 471, 472))
    val LEFT_EYE = EyeIdx(L_INNER, L_OUTER, L_IRIS, intArrayOf(474, 475, 476, 477))

    /**
     * Iris position between the corners, by projection on the corner-to-corner line, for points
     * in any picture orientation. [x0] is the corner that is further left in the upright picture.
     */
    fun ratioAlong(x0: Float, y0: Float, x1: Float, y1: Float, ix: Float, iy: Float): Float? {
        val vx = x1 - x0; val vy = y1 - y0
        val l2 = vx * vx + vy * vy
        if (l2 < 1e-8f) return null
        return ((ix - x0) * vx + (iy - y0) * vy) / l2
    }

    /** Iris x between the two corners, measured left-to-right in the image (same sign both eyes). */
    private fun ratio(p: List<Pair<Float, Float>>, a: Int, b: Int, iris: Int): Float? {
        val x0 = minOf(p[a].first, p[b].first)
        val x1 = maxOf(p[a].first, p[b].first)
        val w = x1 - x0
        if (w < 1e-4f) return null
        return (p[iris].first - x0) / w
    }

    /** Iris y relative to the corner line, in eye widths. */
    private fun vertical(p: List<Pair<Float, Float>>, a: Int, b: Int, iris: Int): Float {
        val w = kotlin.math.abs(p[a].first - p[b].first).coerceAtLeast(1e-4f)
        val mid = (p[a].second + p[b].second) / 2f
        return (p[iris].second - mid) / w
    }

    /** Nose tip relative to the middle of the eyes, in eye-distance units: (yaw, pitch) proxies. */
    internal fun headPose(p: List<Pair<Float, Float>>): Pair<Float, Float> {
        val rx = (p[R_OUTER].first + p[R_INNER].first) / 2f
        val ry = (p[R_OUTER].second + p[R_INNER].second) / 2f
        val lx = (p[L_OUTER].first + p[L_INNER].first) / 2f
        val ly = (p[L_OUTER].second + p[L_INNER].second) / 2f
        val d = kotlin.math.hypot(lx - rx, ly - ry)
        if (d < 1e-4f) return 0f to 0f
        val mx = (rx + lx) / 2f
        val my = (ry + ly) / 2f
        return (p[NOSE_TIP].first - mx) / d to (p[NOSE_TIP].second - my) / d
    }

    private fun openness(p: List<Pair<Float, Float>>, a: Int, b: Int, top: Int, bottom: Int): Float {
        val w = kotlin.math.abs(p[a].first - p[b].first).coerceAtLeast(1e-4f)
        return kotlin.math.abs(p[top].second - p[bottom].second) / w
    }
}
