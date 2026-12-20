package com.aksharlens.ui.practise.write

import kotlin.math.max

/**
 * Draws a written box as the 28 x 28 grey picture the letter reader was trained on (EMNIST
 * style): the ink fitted into the square keeping its shape, 2 px border, round pen, 3 x 3
 * supersampled. Must match ml/letter-reader/render.py exactly (checked by a test).
 */
object LetterRaster {
    const val SIZE = 28
    private const val PAD = 2
    private const val SS = 3

    /** Pen radius in pixels of the 28 grid (EMNIST strokes are about 3 to 4 px wide). */
    const val RADIUS = 1.7f

    /** Row-major 28 x 28, 0 = paper, 1 = ink. */
    fun render(strokes: List<List<Pt>>, radius: Float = RADIUS): FloatArray {
        val out = FloatArray(SIZE * SIZE)
        val pts = strokes.flatten()
        if (pts.isEmpty()) return out
        val x0 = pts.minOf { it.x }; val x1 = pts.maxOf { it.x }
        val y0 = pts.minOf { it.y }; val y1 = pts.maxOf { it.y }
        val w = max(x1 - x0, 1e-6f); val h = max(y1 - y0, 1e-6f); val s = max(w, h)
        var k = (SIZE - 2 * PAD - 2 * radius) / s
        var ox = (SIZE - w * k) / 2f; var oy = (SIZE - h * k) / 2f
        if (s < 1e-5f) { k = 0f; ox = SIZE / 2f; oy = SIZE / 2f }
        // Segments in grid units (a single point is a zero-length segment: a dot).
        val segs = ArrayList<FloatArray>()
        for (st in strokes) {
            if (st.isEmpty()) continue
            val p = st.map { floatArrayOf((it.x - x0) * k + ox, (it.y - y0) * k + oy) }
            if (p.size == 1) segs += floatArrayOf(p[0][0], p[0][1], p[0][0], p[0][1])
            else for (i in 1 until p.size) segs += floatArrayOf(p[i - 1][0], p[i - 1][1], p[i][0], p[i][1])
        }
        val r2 = radius * radius
        val n = SIZE * SS
        for (sy in 0 until n) {
            val gy = (sy + 0.5f) / SS
            for (sx in 0 until n) {
                val gx = (sx + 0.5f) / SS
                var inside = false
                for (sg in segs) {
                    val dx = sg[2] - sg[0]; val dy = sg[3] - sg[1]
                    val l = dx * dx + dy * dy
                    val t = if (l < 1e-12f) 0f else (((gx - sg[0]) * dx + (gy - sg[1]) * dy) / l).coerceIn(0f, 1f)
                    val px = sg[0] + t * dx - gx; val py = sg[1] + t * dy - gy
                    if (px * px + py * py <= r2) { inside = true; break }
                }
                if (inside) out[(sy / SS) * SIZE + sx / SS] += 1f / (SS * SS)
            }
        }
        return out
    }
}
