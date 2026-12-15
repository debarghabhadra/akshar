package com.aksharlens.lens.gaze

/** One gaze reading: [h] is the iris position between the eye corners (about 0..1), NaN if none. */
data class GazeSample(val tMs: Long, val h: Float, val faceFound: Boolean, val eyesOpen: Boolean)

/** Pure geometry on MediaPipe's 478 face landmarks (indices from the Face Mesh topology). */
object GazeGeometry {
    // Eye corners and iris centres (Face Mesh with refined iris landmarks).
    private const val R_OUTER = 33; private const val R_INNER = 133; private const val R_IRIS = 468
    private const val L_INNER = 362; private const val L_OUTER = 263; private const val L_IRIS = 473
    private const val R_TOP = 159; private const val R_BOTTOM = 145
    private const val L_TOP = 386; private const val L_BOTTOM = 374

    /** Blink threshold: lid gap / eye width. */
    const val OPEN_RATIO = 0.12f

    fun sample(points: List<Pair<Float, Float>>, tMs: Long): GazeSample? {
        if (points.size <= L_IRIS) return null
        val r = ratio(points, R_OUTER, R_INNER, R_IRIS) ?: return null
        val l = ratio(points, L_INNER, L_OUTER, L_IRIS) ?: return null
        val open = openness(points, R_OUTER, R_INNER, R_TOP, R_BOTTOM) >= OPEN_RATIO &&
            openness(points, L_INNER, L_OUTER, L_TOP, L_BOTTOM) >= OPEN_RATIO
        return GazeSample(tMs, (r + l) / 2f, faceFound = true, eyesOpen = open)
    }

    /** Iris x between the two corners, measured left-to-right in the image (same sign both eyes). */
    private fun ratio(p: List<Pair<Float, Float>>, a: Int, b: Int, iris: Int): Float? {
        val x0 = minOf(p[a].first, p[b].first)
        val x1 = maxOf(p[a].first, p[b].first)
        val w = x1 - x0
        if (w < 1e-4f) return null
        return (p[iris].first - x0) / w
    }

    private fun openness(p: List<Pair<Float, Float>>, a: Int, b: Int, top: Int, bottom: Int): Float {
        val w = kotlin.math.abs(p[a].first - p[b].first).coerceAtLeast(1e-4f)
        return kotlin.math.abs(p[top].second - p[bottom].second) / w
    }
}
