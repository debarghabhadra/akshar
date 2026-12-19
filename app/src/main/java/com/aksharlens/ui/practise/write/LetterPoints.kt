package com.aksharlens.ui.practise.write

import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max

/**
 * The finger's path as the path reader sees it: [N] points spread evenly along the strokes
 * (pen-up gaps skipped, a dot gets 4 points), fitted into -1..1 keeping the shape, plus
 * ln(width / height). Must match ml/letter-reader/points.py exactly (checked by a test).
 */
object LetterPoints {
    const val N = 64

    /** [N] x (x, y) followed by ln(width / height): 2N + 1 floats. */
    fun features(strokes: List<List<Pt>>): FloatArray {
        val segs = strokes.filter { it.isNotEmpty() }
        val out = FloatArray(2 * N + 1)
        if (segs.isEmpty()) return out
        val lens = segs.map { s -> (1 until s.size).sumOf { hypot((s[it].x - s[it - 1].x).toDouble(), (s[it].y - s[it - 1].y).toDouble()) } }
        val total = lens.sum()
        val pts = ArrayList<Pt>(N)
        if (total <= 1e-9) repeat(N) { pts += segs[0][0] }
        else {
            var ti = 0
            var acc = 0.0
            segs.forEachIndexed { k, s ->
                if (s.size == 1) return@forEachIndexed
                var d0 = acc
                for (i in 1 until s.size) {
                    val a = s[i - 1]; val b = s[i]
                    val l = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
                    while (ti < N && (ti + 0.5) * total / N <= d0 + l) {
                        val t = if (l <= 0) 0.0 else ((ti + 0.5) * total / N - d0) / l
                        pts += Pt((a.x + (b.x - a.x) * t).toFloat(), (a.y + (b.y - a.y) * t).toFloat())
                        ti++
                    }
                    d0 += l
                }
                acc += lens[k]
            }
            while (pts.size < N) pts += segs.last().last()
            val dots = segs.filter { it.size == 1 }.map { it[0] }
            dots.take(4).forEachIndexed { k, d -> for (j in 0 until 4) pts[N - 1 - (k * 4 + j)] = d }
        }
        val x0 = pts.minOf { it.x }; val x1 = pts.maxOf { it.x }
        val y0 = pts.minOf { it.y }; val y1 = pts.maxOf { it.y }
        val w = max(x1 - x0, 1e-4f); val h = max(y1 - y0, 1e-4f); val s = max(w, h)
        pts.forEachIndexed { i, p ->
            out[2 * i] = (p.x - x0 + (s - w) / 2f) / s * 2f - 1f
            out[2 * i + 1] = (p.y - y0 + (s - h) / 2f) / s * 2f - 1f
        }
        out[2 * N] = ln(w / h)
        return out
    }
}
