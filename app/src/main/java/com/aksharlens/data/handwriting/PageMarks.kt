package com.aksharlens.data.handwriting

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Finds what the notebook printed, so only the child's writing is left to read: dotted and
 * dashed rules (rows or columns of small marks), tick boxes (hollow squares stacked in a
 * column), paper edges / folds / shadows (shapes taller than any letter) and long flat rule
 * pieces. Pure Kotlin port of remove_page_marks in ml/handwriting-ocr/page_lines.py.
 */
object PageMarks {
    const val BIG_SHAPE = 3.5  // no handwritten letter is taller than this many letter heights
    const val DOT_CHAIN = 6.0  // dotted rules: small marks chained over at least this many letter heights

    /** Typical letter height, ignoring dots and dashes (on a dotted page they outnumber letters). */
    fun letterHeight(cc: Components): Double {
        if (cc.n < 2) return 10.0
        val area = DoubleArray(cc.n - 1) { cc.area[it + 1].toDouble() }
        val floor = max(20.0, 0.05 * Stats.percentile(area, 99.0))
        val hs = (1 until cc.n).filter { cc.area[it] >= floor }.map { cc.h[it].toDouble() }.toDoubleArray()
        return if (hs.isNotEmpty()) Stats.median(hs) else 10.0
    }

    /** Which components to take out (index by label; label 0 is the background). [width]: the mask's width. */
    fun drop(cc: Components, width: Int): BooleanArray {
        val n = cc.n
        val drop = BooleanArray(n)
        if (n < 4) return drop
        val lh = letterHeight(cc)
        // small marks: dots and short dashes
        val idx = (1 until n).filter { max(cc.w[it], cc.h[it]) <= 0.8 * lh && min(cc.w[it], cc.h[it]) <= 0.3 * lh }
        if (idx.size >= 5) {
            val cx = DoubleArray(idx.size) { cc.x[idx[it]] + cc.w[idx[it]] / 2.0 }
            val cy = DoubleArray(idx.size) { cc.y[idx[it]] + cc.h[idx[it]] / 2.0 }
            val gap = 3.0 * lh  // a rule can run under a word: hop over it
            for (horiz in listOf(true, false)) {
                val parent = IntArray(idx.size) { it }
                fun find(k0: Int): Int {
                    var k = k0
                    while (parent[k] != k) { parent[k] = parent[parent[k]]; k = parent[k] }
                    return k
                }
                for (a in idx.indices) for (c in idx.indices) {
                    if (c == a) continue
                    val dx = abs(cx[c] - cx[a]); val dy = abs(cy[c] - cy[a])
                    val along = if (horiz) dx else dy; val across = if (horiz) dy else dx
                    if (along <= gap && across <= 0.08 * along + 0.1 * lh) parent[find(c)] = find(a)
                }
                val groups = LinkedHashMap<Int, MutableList<Int>>()
                for (k in idx.indices) groups.getOrPut(find(k)) { ArrayList() }.add(k)
                for (g0 in groups.values) {
                    if (g0.size < 5) continue
                    var g = g0.toList()
                    var u = g.map { if (horiz) cx[it] else cy[it] }
                    var v = g.map { if (horiz) cy[it] else cx[it] }
                    if (u.max() - u.min() < DOT_CHAIN * lh) continue
                    // a chain can pick up a stray speck or two: fit, keep the marks on the line, fit again
                    var fit = lineFit(u, v)
                    for (round in 0 until 3) {
                        fit = lineFit(u, v)
                        val on = u.indices.map { abs(fit.first * u[it] + fit.second - v[it]) <= 0.15 * lh }
                        if (on.all { it } || on.count { it } < 5) break
                        g = g.filterIndexed { i, _ -> on[i] }; u = u.filterIndexed { i, _ -> on[i] }; v = v.filterIndexed { i, _ -> on[i] }
                    }
                    if (g.size >= 5 && u.max() - u.min() >= DOT_CHAIN * lh && abs(fit.first) <= 0.35 &&
                        u.indices.all { abs(fit.first * u[it] + fit.second - v[it]) <= 0.15 * lh }) {
                        for (k in g) drop[idx[k]] = true
                    }
                }
            }
        }
        // paper edges, folds and shadows are very tall shapes; printed rules long flat strokes
        for (i in 1 until n) {
            if (cc.h[i] > BIG_SHAPE * lh || (cc.w[i] >= 4 * lh && cc.h[i] <= 0.35 * lh)) drop[i] = true
        }
        // tick boxes: hollow, square, about a letter or two high, three or more in a column
        val boxes = (1 until n).filter { i ->
            val w = cc.w[i]; val h = cc.h[i]
            h >= 0.5 * lh && h <= 2.5 * lh && w.toDouble() / max(1, h) in 0.75..1.33 &&
                cc.area[i] < 0.45 * w * h && hollowSquare(cc, i, width)
        }
        for (i in boxes) {
            val c = cc.x[i] + cc.w[i] / 2.0
            if (boxes.count { j -> abs(cc.x[j] + cc.w[j] / 2.0 - c) <= 0.6 * cc.w[i] } >= 3) drop[i] = true
        }
        return drop
    }

    /** Least squares v = a*u + b (numpy.polyfit degree 1). */
    fun lineFit(u: List<Double>, v: List<Double>): Pair<Double, Double> {
        val m = u.size
        val mu = u.average(); val mv = v.average()
        var suu = 0.0; var suv = 0.0
        for (k in 0 until m) { suu += (u[k] - mu) * (u[k] - mu); suv += (u[k] - mu) * (v[k] - mv) }
        val a = if (suu > 0) suv / suu else 0.0
        return a to (mv - a * mu)
    }

    /** Its outline fills the box (convex hull ≥ 85%) and its middle half is empty. */
    private fun hollowSquare(cc: Components, i: Int, width: Int): Boolean {
        val x0 = cc.x[i]; val y0 = cc.y[i]; val w = cc.w[i]; val h = cc.h[i]
        val pts = ArrayList<Pair<Int, Int>>()
        var inner = 0; var innerN = 0
        val ix0 = w / 4; val ix1 = w - w / 4; val iy0 = h / 4; val iy1 = h - h / 4
        for (y in 0 until h) for (x in 0 until w) {
            val on = cc.labels[(y0 + y) * width + x0 + x] == i
            if (on) pts += x to y
            if (y in iy0 until iy1 && x in ix0 until ix1) { innerN++; if (on) inner++ }
        }
        if (pts.size < 3) return false
        val hull = hullArea(pts)
        val innerMean = if (innerN > 0) inner.toDouble() / innerN else 1.0
        return hull >= 0.85 * w * h && innerMean < 0.05
    }

    /** Area of the convex hull of pixel centres (monotone chain + shoelace). */
    fun hullArea(points: List<Pair<Int, Int>>): Double {
        val p = points.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        if (p.size < 3) return 0.0
        fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>) =
            (a.first - o.first).toLong() * (b.second - o.second) - (a.second - o.second).toLong() * (b.first - o.first)
        val lower = ArrayList<Pair<Int, Int>>()
        for (q in p) { while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), q) <= 0) lower.removeAt(lower.size - 1); lower += q }
        val upper = ArrayList<Pair<Int, Int>>()
        for (q in p.asReversed()) { while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), q) <= 0) upper.removeAt(upper.size - 1); upper += q }
        val hull = lower.dropLast(1) + upper.dropLast(1)
        var s = 0L
        for (k in hull.indices) { val a = hull[k]; val b = hull[(k + 1) % hull.size]; s += a.first.toLong() * b.second - b.first.toLong() * a.second }
        return abs(s) / 2.0
    }
}
