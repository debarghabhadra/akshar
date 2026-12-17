package com.aksharlens.ui.practise.trace

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Shape comparison for Letter Trace. Pure Kotlin.
 *  - [frechet]: discrete Fréchet distance between two paths, which respects direction, so a
 *    stroke drawn backwards does not match.
 *  - [PDollar]: the $P point-cloud recogniser (Vatavu, Anthony, Wobbrock 2012), used for the
 *    from-memory round, where the whole letter is written freely with no track.
 */
object ShapeMatch {
    /** [n] points evenly spaced along [pts] (by arc length). */
    fun resample(pts: List<GuidePoint>, n: Int): List<GuidePoint> {
        if (pts.isEmpty()) return emptyList()
        if (pts.size == 1) return List(n) { pts[0] }
        val cum = FloatArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        val total = cum.last()
        if (total <= 0f) return List(n) { pts[0] }
        val out = ArrayList<GuidePoint>(n)
        var j = 1
        for (k in 0 until n) {
            val s = total * k / (n - 1).coerceAtLeast(1)
            while (j < pts.size - 1 && cum[j] < s) j++
            val seg = cum[j] - cum[j - 1]
            val t = if (seg > 0f) ((s - cum[j - 1]) / seg).coerceIn(0f, 1f) else 0f
            out += GuidePoint(pts[j - 1].x + (pts[j].x - pts[j - 1].x) * t, pts[j - 1].y + (pts[j].y - pts[j - 1].y) * t)
        }
        return out
    }

    /** Discrete Fréchet distance (the "dog leash" distance, walking both paths forward only). */
    fun frechet(a: List<GuidePoint>, b: List<GuidePoint>): Float {
        if (a.isEmpty() || b.isEmpty()) return Float.MAX_VALUE
        val ca = FloatArray(a.size * b.size)
        fun d(i: Int, j: Int) = hypot(a[i].x - b[j].x, a[i].y - b[j].y)
        for (i in a.indices) for (j in b.indices) {
            val here = d(i, j)
            ca[i * b.size + j] = when {
                i == 0 && j == 0 -> here
                i == 0 -> max(ca[j - 1], here)
                j == 0 -> max(ca[(i - 1) * b.size], here)
                else -> max(min(min(ca[(i - 1) * b.size + j], ca[(i - 1) * b.size + j - 1]), ca[i * b.size + j - 1]), here)
            }
        }
        return ca.last()
    }

    /**
     * $P point-cloud recogniser. A letter is a cloud of [N] points (strokes joined, order and
     * direction ignored), scaled to a unit box and centred. Distance is a greedy cloud match.
     */
    object PDollar {
        const val N = 32

        fun cloud(strokes: List<List<GuidePoint>>): List<GuidePoint> {
            val all = strokes.filter { it.isNotEmpty() }
            if (all.isEmpty()) return emptyList()
            // Resample over the joined strokes, giving each stroke its share of the points.
            val lens = all.map { s -> s.zipWithNext { p, q -> hypot(q.x - p.x, q.y - p.y) }.sum() }
            val total = lens.sum()
            val pts = mutableListOf<GuidePoint>()
            if (total <= 0f) {
                all.forEach { pts += it.first() }
            } else {
                all.forEachIndexed { i, s ->
                    val k = max(1, Math.round(N * lens[i] / total))
                    pts += if (k == 1) listOf(s.first()) else resample(s, k)
                }
            }
            val fixed = if (pts.size == N) pts else resample(pts, N).takeIf { pts.size > 1 } ?: List(N) { pts[0] }
            // Scale to a unit box (keeping the aspect), then centre on the centroid.
            val minX = fixed.minOf { it.x }; val maxX = fixed.maxOf { it.x }
            val minY = fixed.minOf { it.y }; val maxY = fixed.maxOf { it.y }
            val size = max(maxX - minX, maxY - minY).coerceAtLeast(1e-4f)
            val cx = fixed.sumOf { it.x.toDouble() }.toFloat() / fixed.size
            val cy = fixed.sumOf { it.y.toDouble() }.toFloat() / fixed.size
            return fixed.map { GuidePoint((it.x - cx) / size, (it.y - cy) / size) }
        }

        /** Smaller is closer. About 0 for the same shape. */
        fun distance(a: List<GuidePoint>, b: List<GuidePoint>): Float {
            if (a.isEmpty() || b.isEmpty()) return Float.MAX_VALUE
            val step = max(1, sqrt(a.size.toDouble()).toInt())
            var best = Float.MAX_VALUE
            var i = 0
            while (i < a.size) {
                best = min(best, min(cloudDistance(a, b, i), cloudDistance(b, a, i)))
                i += step
            }
            return best
        }

        private fun cloudDistance(a: List<GuidePoint>, b: List<GuidePoint>, start: Int): Float {
            val matched = BooleanArray(b.size)
            var sum = 0f
            var i = start
            var weight = a.size.toFloat()
            do {
                var bestJ = -1
                var bestD = Float.MAX_VALUE
                for (j in b.indices) if (!matched[j]) {
                    val d = hypot(a[i].x - b[j].x, a[i].y - b[j].y)
                    if (d < bestD) { bestD = d; bestJ = j }
                }
                if (bestJ >= 0) matched[bestJ] = true
                sum += weight / a.size * bestD
                weight -= 1f
                i = (i + 1) % a.size
            } while (i != start && weight > 0f)
            // Normalised so the result is about the mean distance between matched points.
            return sum / ((a.size + 1) / 2f)
        }
    }
}

/**
 * The from-memory round: is what the child wrote [target], judged against every other letter
 * of the same set? Pure Kotlin. Accepts a clear match only; the screen never says "wrong".
 */
class MemoryCheck(target: List<StrokeGuide>, others: Collection<List<StrokeGuide>>) {
    private val targetStrokes = target.map { it.points }.filter { it.isNotEmpty() }
    private val targetCloud = ShapeMatch.PDollar.cloud(target.map { it.points })
    private val otherClouds = others.filter { it.isNotEmpty() && it != target }.map { o -> ShapeMatch.PDollar.cloud(o.map { it.points }) }
    private val targetLength = target.sumOf { s -> s.points.zipWithNext { p, q -> hypot(q.x - p.x, q.y - p.y).toDouble() }.sum() }.toFloat()

    enum class Result { MATCH, KEEP_GOING, TRY_AGAIN }

    fun inkLength(ink: List<List<GuidePoint>>): Float =
        ink.sumOf { s -> s.zipWithNext { p, q -> hypot(q.x - p.x, q.y - p.y).toDouble() }.sum() }.toFloat()

    /** Distance from the ink to the target letter (smaller is closer). */
    fun distance(ink: List<List<GuidePoint>>): Float = ShapeMatch.PDollar.distance(ShapeMatch.PDollar.cloud(ink), targetCloud)

    fun check(ink: List<List<GuidePoint>>): Result {
        val len = inkLength(ink)
        if (len < targetLength * MIN_INK) return Result.KEEP_GOING
        val cloud = ShapeMatch.PDollar.cloud(ink)
        val d = ShapeMatch.PDollar.distance(cloud, targetCloud)
        val closestOther = otherClouds.minOfOrNull { ShapeMatch.PDollar.distance(cloud, it) } ?: Float.MAX_VALUE
        // Also every part of the letter must be written: A without its bar is not finished.
        if (d <= ACCEPT && d < closestOther && coversEveryStroke(ink.filter { it.isNotEmpty() })) return Result.MATCH
        // A whole letter written (as many strokes and as much ink as this one has) that is not
        // this letter: clear gently and try again, instead of leaving it on the page.
        val wholeLetter = ink.count { it.isNotEmpty() } >= targetStrokes.size && len >= targetLength * WHOLE_INK
        return if (wholeLetter || len > targetLength * MAX_INK) Result.TRY_AGAIN else Result.KEEP_GOING
    }

    /**
     * Every stroke of the letter has ink along it (both scaled to the same size): a letter with a
     * part left out (A without its bar, अ without its line) is not finished.
     */
    fun coversEveryStroke(ink: List<List<GuidePoint>>): Boolean {
        val t = fit(targetStrokes, targetStrokes)
        val i = fit(ink, ink).flatMap { s -> if (s.size < 2) s else ShapeMatch.resample(s, max(2, (inkLength(listOf(s)) / 0.02f).toInt())) }
        if (i.isEmpty()) return false
        val tPts = t.map { s -> if (s.size < 2 || inkLength(listOf(s)) < 0.03f) listOf(s.first()) else ShapeMatch.resample(s, 12) }
        // Each bit of ink counts for the stroke it is nearest to, so ink on one stroke never
        // stands in for a stroke right next to it that was left out.
        val owner = i.map { q -> tPts.indices.minBy { k -> tPts[k].minOf { p -> hypot(p.x - q.x, p.y - q.y) } } }
        return tPts.indices.all { k ->
            val mine = i.filterIndexed { n, _ -> owner[n] == k }
            tPts[k].count { p -> mine.any { q -> hypot(p.x - q.x, p.y - q.y) <= COVER_NEAR } } >= tPts[k].size * COVER_SHARE
        }
    }

    /** [strokes] moved and scaled so the bounding box of [frame] is centred with its long side 1. */
    private fun fit(strokes: List<List<GuidePoint>>, frame: List<List<GuidePoint>>): List<List<GuidePoint>> {
        val all = frame.flatten()
        val cx = (all.minOf { it.x } + all.maxOf { it.x }) / 2f
        val cy = (all.minOf { it.y } + all.maxOf { it.y }) / 2f
        val size = sizeOf(frame)
        return strokes.map { s -> s.map { GuidePoint((it.x - cx) / size, (it.y - cy) / size) } }
    }

    private fun sizeOf(strokes: List<List<GuidePoint>>): Float {
        val all = strokes.flatten()
        if (all.isEmpty()) return 1f
        return max(max(all.maxOf { it.x } - all.minOf { it.x }, all.maxOf { it.y } - all.minOf { it.y }), 0.05f)
    }

    companion object {
        /** $P distance below which the letter counts as written. */
        const val ACCEPT = 0.17f
        /** Check only once the child has written at least this share of the letter's length. */
        const val MIN_INK = 0.7f
        /** With all its strokes written and this much ink without a match, try again. */
        const val WHOLE_INK = 1.0f
        /** Past this much ink without a match, clear gently and try again. */
        const val MAX_INK = 1.8f
        /** A stroke point counts as written when ink passes this close (letter scaled to size 1). */
        const val COVER_NEAR = 0.13f
        /** Share of each stroke that must have ink along it. */
        const val COVER_SHARE = 0.8f
    }
}
