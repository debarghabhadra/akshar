package com.aksharlens.ui.practise.write

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A point of a finger stroke or a template, in any units (normalised later). */
data class Pt(val x: Float, val y: Float)

/**
 * Small, pure ink helpers for the on-device letter recogniser (plan W6): resample strokes,
 * normalise them into a unit box, and thin a filled glyph mask into a one-cell-wide skeleton
 * so font letters can be compared with finger strokes.
 */
object Ink {
    const val POINTS = 64

    /** Points given to each dot (the dot of i and j, a nukta, an anusvara), however it was made. */
    const val DOT_POINTS = 6

    /** A stroke this small next to the whole letter is a dot. */
    const val DOT_SIZE = 0.22f

    /**
     * Turns every dot into one point at its middle. A child's dot may be a tap, a dash or a
     * little circle, and a printed dot is a ring; without this a ring weighs as much as the stem.
     */
    fun dotsToPoints(strokes: List<List<Pt>>): List<List<Pt>> {
        val all = strokes.flatten()
        if (all.size < 2) return strokes
        val side = max(all.maxOf { it.x } - all.minOf { it.x }, all.maxOf { it.y } - all.minOf { it.y })
        if (side <= 1e-6f) return strokes
        return strokes.map { st ->
            if (st.isEmpty() || strokes.size < 2) return@map st
            val w = st.maxOf { it.x } - st.minOf { it.x }
            val h = st.maxOf { it.y } - st.minOf { it.y }
            if (max(w, h) < DOT_SIZE * side) listOf(Pt(st.map { it.x }.average().toFloat(), st.map { it.y }.average().toFloat())) else st
        }
    }

    /** How many of the strokes are dots ([dotsToPoints]). */
    fun dotCount(strokes: List<List<Pt>>): Int {
        val before = strokes.filter { it.isNotEmpty() }
        val after = dotsToPoints(before)
        return before.indices.count { before[it].size > 0 && after[it].size == 1 && (before[it].size == 1 || before[it] != after[it]) }
    }

    /** About [n] points spread evenly along all strokes (pen-up gaps are not counted); a dot gets [DOT_POINTS]. */
    fun resample(strokes: List<List<Pt>>, n: Int = POINTS): List<Pt> {
        val segs = strokes.filter { it.isNotEmpty() }
        if (segs.isEmpty()) return emptyList()
        val lens = segs.map { st -> st.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum() }
        val total = lens.sum()
        if (total <= 1e-6f) return List(n) { segs.first().first() }
        val out = ArrayList<Pt>(n + segs.size)
        segs.forEachIndexed { k, st ->
            val count = if (lens[k] <= 1e-6f) DOT_POINTS else max(1, Math.round(n * lens[k] / total))
            for (i in 0 until count) out += pointAt(st, if (count == 1) 0f else lens[k] * i / (count - 1))
        }
        return out
    }

    private fun pointAt(st: List<Pt>, dist: Float): Pt {
        var left = dist
        for (i in 1 until st.size) {
            val a = st[i - 1]
            val b = st[i]
            val d = hypot(b.x - a.x, b.y - a.y)
            if (left <= d && d > 0f) {
                val t = left / d
                return Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
            left -= d
        }
        return st.last()
    }

    /**
     * Fits the points into the unit box, keeping the aspect ratio and centring them, so size and
     * position in the writing box don't matter. Returns the points and the ink's width / height.
     */
    fun normalise(points: List<Pt>): Pair<List<Pt>, Float> {
        if (points.isEmpty()) return emptyList<Pt>() to 1f
        val x0 = points.minOf { it.x }
        val x1 = points.maxOf { it.x }
        val y0 = points.minOf { it.y }
        val y1 = points.maxOf { it.y }
        val w = max(x1 - x0, 1e-4f)
        val h = max(y1 - y0, 1e-4f)
        val s = max(w, h)
        val ox = (s - w) / 2f
        val oy = (s - h) / 2f
        return points.map { Pt((it.x - x0 + ox) / s, (it.y - y0 + oy) / s) } to (w / h)
    }

    /** Zhang-Suen thinning of a [cols] x [rows] mask (row-major); returns skeleton cell centres in 0..1. */
    fun skeleton(cols: Int, rows: Int, cells: BooleanArray): List<Pt> {
        val g = cells.copyOf()
        fun at(c: Int, r: Int) = c in 0 until cols && r in 0 until rows && g[r * cols + c]
        var changed = true
        while (changed) {
            changed = false
            for (pass in 0..1) {
                val remove = ArrayList<Int>()
                for (r in 0 until rows) for (c in 0 until cols) {
                    if (!g[r * cols + c]) continue
                    val p = booleanArrayOf(at(c, r - 1), at(c + 1, r - 1), at(c + 1, r), at(c + 1, r + 1), at(c, r + 1), at(c - 1, r + 1), at(c - 1, r), at(c - 1, r - 1))
                    val b = p.count { it }
                    if (b < 2 || b > 6) continue
                    var a = 0
                    for (i in 0 until 8) if (!p[i] && p[(i + 1) % 8]) a++
                    if (a != 1) continue
                    val ok = if (pass == 0) !(p[0] && p[2] && p[4]) && !(p[2] && p[4] && p[6])
                    else !(p[0] && p[2] && p[6]) && !(p[0] && p[4] && p[6])
                    if (ok) remove += r * cols + c
                }
                if (remove.isNotEmpty()) changed = true
                remove.forEach { g[it] = false }
            }
        }
        val out = ArrayList<Pt>()
        for (r in 0 until rows) for (c in 0 until cols) if (g[r * cols + c]) out += Pt((c + 0.5f) / cols, (r + 0.5f) / rows)
        return out
    }

    /** Total stroke length divided by the ink's larger side (size-free). */
    fun normalisedLength(strokes: List<List<Pt>>): Float {
        val all = strokes.flatten()
        if (all.size < 2) return 0f
        val side = max(all.maxOf { it.x } - all.minOf { it.x }, all.maxOf { it.y } - all.minOf { it.y }).coerceAtLeast(1e-4f)
        return strokes.sumOf { st -> st.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y).toDouble() }.sum() }.toFloat() / side
    }

    /** Mean distance from each point of [a] to the nearest point of [b]. */
    fun meanNearest(a: List<Pt>, b: List<Pt>): Float {
        if (a.isEmpty() || b.isEmpty()) return 1f
        var sum = 0f
        for (p in a) {
            var best = Float.MAX_VALUE
            for (q in b) {
                val dx = p.x - q.x
                val dy = p.y - q.y
                best = min(best, dx * dx + dy * dy)
            }
            sum += sqrt(best)
        }
        return sum / a.size
    }
}
