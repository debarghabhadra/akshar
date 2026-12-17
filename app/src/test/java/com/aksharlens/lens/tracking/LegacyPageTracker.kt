package com.aksharlens.lens.tracking

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * TEST ONLY: the translation-only tracker from before the polish (kept to measure before/after).
 * Tracks small page / phone shifts between OCR passes (TASKS A9) on tiny luma frames.
 *
 * The OCR frame becomes the keyframe. Each later frame is split into a grid of tiles; every
 * textured tile is block-matched (sum of absolute differences) against the keyframe around the
 * last known shift. The median tile shift is the page translation; tiles that agree with it are
 * inliers. A hand covering part of the page only spoils some tiles, which the median ignores.
 *
 * Translation only: tilt and zoom are not modelled. Big moves (or too few inliers) report
 * [Result.Lost], which makes the engine re-OCR once the page is still again.
 */
class LegacyPageTracker(
    private val gridX: Int = 4,
    private val gridY: Int = 5,
    private val searchRadius: Int = 4,
    private val fullSearchRadius: Int = 12,
    private val minTexture: Float = 6f,
    private val minInlierRatio: Float = 0.45f,
    private val maxShift: Float = 0.2f,
    private val maxSadPerPixel: Float = 28f,
) {
    sealed interface Result {
        data class Tracked(val transform: PageTransform, val inlierRatio: Float) : Result
        data object Lost : Result
        data object NoKeyframe : Result
    }

    private var key: LumaFrame? = null
    private var lastDx = 0
    private var lastDy = 0

    val hasKeyframe: Boolean get() = key != null

    fun setKeyframe(frame: LumaFrame) {
        key = frame
        lastDx = 0
        lastDy = 0
    }

    fun clear() {
        key = null
    }

    fun track(frame: LumaFrame): Result {
        val k = key ?: return Result.NoKeyframe
        if (k.width != frame.width || k.height != frame.height) return Result.Lost

        var r = estimate(k, frame, lastDx, lastDy, searchRadius)
        if (r == null) r = estimate(k, frame, lastDx, lastDy, fullSearchRadius)
        if (r == null) return Result.Lost

        val (dx, dy, ratio) = r
        val ndx = dx.toFloat() / frame.width
        val ndy = dy.toFloat() / frame.height
        if (abs(ndx) > maxShift || abs(ndy) > maxShift) return Result.Lost
        lastDx = dx
        lastDy = dy
        return Result.Tracked(PageTransform(ndx, ndy), ratio)
    }

    /** Returns (dx, dy, inlierRatio) in pixels, or null if the match is not trustworthy. */
    private fun estimate(k: LumaFrame, f: LumaFrame, cx: Int, cy: Int, radius: Int): Triple<Int, Int, Float>? {
        val tw = k.width / gridX
        val th = k.height / gridY
        val shifts = ArrayList<IntArray>(gridX * gridY)
        for (gy in 0 until gridY) for (gx in 0 until gridX) {
            // Tile in the KEYFRAME; we look for where it went in the current frame.
            val x0 = gx * tw + tw / 4
            val y0 = gy * th + th / 4
            val w = tw / 2
            val h = th / 2
            if (texture(k, x0, y0, w, h) < minTexture) continue
            var best = Long.MAX_VALUE
            var bdx = 0
            var bdy = 0
            for (dy in cy - radius..cy + radius) for (dx in cx - radius..cx + radius) {
                if (x0 + dx < 0 || y0 + dy < 0 || x0 + dx + w > f.width || y0 + dy + h > f.height) continue
                val sad = sad(k, f, x0, y0, w, h, dx, dy, best)
                if (sad < best) {
                    best = sad
                    bdx = dx
                    bdy = dy
                }
            }
            if (best == Long.MAX_VALUE) continue
            if (best.toFloat() / (w * h) > maxSadPerPixel) continue
            // Best match on the search border means the real shift is probably outside it.
            if (abs(bdx - cx) == radius || abs(bdy - cy) == radius) continue
            shifts += intArrayOf(bdx, bdy)
        }
        if (shifts.size < 3) return null
        val mdx = median(shifts.map { it[0] })
        val mdy = median(shifts.map { it[1] })
        val inliers = shifts.count { abs(it[0] - mdx) <= 1 && abs(it[1] - mdy) <= 1 }
        val ratio = inliers.toFloat() / shifts.size
        if (inliers < 3 || ratio < minInlierRatio) return null
        return Triple(mdx, mdy, ratio)
    }

    private fun sad(k: LumaFrame, f: LumaFrame, x0: Int, y0: Int, w: Int, h: Int, dx: Int, dy: Int, cap: Long): Long {
        var s = 0L
        for (y in 0 until h) {
            val kr = (y0 + y) * k.width + x0
            val fr = (y0 + y + dy) * f.width + x0 + dx
            for (x in 0 until w) s += abs(k.data[kr + x] - f.data[fr + x])
            if (s >= cap) return s // early exit: already worse than the best
        }
        return s
    }

    /** Standard deviation of the tile; flat paper has none, so it can't be matched. */
    private fun texture(k: LumaFrame, x0: Int, y0: Int, w: Int, h: Int): Float {
        var s = 0.0
        var s2 = 0.0
        for (y in y0 until y0 + h) for (x in x0 until x0 + w) {
            val v = k[x, y].toDouble()
            s += v
            s2 += v * v
        }
        val n = (w * h).toDouble()
        val mean = s / n
        return sqrt((s2 / n - mean * mean).coerceAtLeast(0.0)).toFloat()
    }

    private fun median(v: List<Int>): Int = v.sorted()[v.size / 2]
}
