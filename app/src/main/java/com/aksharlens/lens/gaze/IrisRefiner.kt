package com.aksharlens.lens.gaze

import kotlin.math.sqrt

/**
 * Finds the iris centre to a fraction of a pixel in a small grey picture of one eye, taken from
 * the full-resolution camera frame (Silent Reading rebuild, step 2). The face landmarker works on
 * a small copy of the frame, so its iris point moves in steps of whole (small-frame) pixels; here
 * the dark round iris is found where most edge directions point to (means of gradients, Timm and
 * Barth 2011), weighted towards darker centres, then refined with a quadratic peak fit.
 * Pure Kotlin.
 */
object IrisRefiner {
    /**
     * [gray] is [w] x [h] brightness (0..255). [gx], [gy] is the starting guess and [radius] the
     * iris radius, both in patch pixels. Returns the refined centre, or null when the patch has
     * too little edge (closed eye, blur) or the answer lands too far from the guess.
     */
    fun refine(gray: FloatArray, w: Int, h: Int, gx: Float, gy: Float, radius: Float): Pair<Float, Float>? {
        if (w < 8 || h < 8 || gray.size < w * h || radius < 2f) return null
        // Fast path (the phone ran at ~3 frames a second with the full edge search): blur, then
        // the dark centroid from the landmarker's guess. Flat patches (closed eye) give nothing.
        val bl = blur(gray, w, h)
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        for (v in bl) { if (v < lo) lo = v; if (v > hi) hi = v }
        if (hi - lo < 20f) return null
        val c = darkCentre(bl, w, h, gx, gy, radius)
        return if (kotlin.math.abs(c.first - gx) > radius || kotlin.math.abs(c.second - gy) > radius) null else c
    }

    /** The slower edge-direction search, kept for comparison in tests. */
    fun refineByEdges(gray: FloatArray, w: Int, h: Int, gx: Float, gy: Float, radius: Float): Pair<Float, Float>? {
        if (w < 8 || h < 8 || gray.size < w * h || radius < 2f) return null
        // Light blur, then gradients.
        val b = blur(gray, w, h)
        val dxs = FloatArray(w * h)
        val dys = FloatArray(w * h)
        var sum = 0.0
        var sum2 = 0.0
        var cnt = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val dx = (b[i + 1] - b[i - 1]) / 2f
            val dy = (b[i + w] - b[i - w]) / 2f
            dxs[i] = dx; dys[i] = dy
            val m = sqrt(dx * dx + dy * dy)
            sum += m; sum2 += m * m; cnt++
        }
        if (cnt == 0) return null
        val mean = (sum / cnt).toFloat()
        val sd = sqrt((sum2 / cnt - mean * mean).coerceAtLeast(0.0)).toFloat()
        val thr = mean + 0.5f * sd
        if (sd < 1f) return null
        // Keep strong edges only, as unit vectors, within 2 radii of the guess.
        val ex = ArrayList<Float>(); val ey = ArrayList<Float>(); val ux = ArrayList<Float>(); val uy = ArrayList<Float>()
        val reach2 = (2.2f * radius) * (2.2f * radius)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val m = sqrt(dxs[i] * dxs[i] + dys[i] * dys[i])
            if (m < thr) continue
            val ddx = x - gx; val ddy = y - gy
            if (ddx * ddx + ddy * ddy > reach2) continue
            ex += x.toFloat(); ey += y.toFloat(); ux += dxs[i] / m; uy += dys[i] / m
        }
        if (ex.size < 12) return null
        // Search candidate centres around the guess, on a half-pixel grid.
        val span = (radius * 0.8f).coerceAtLeast(2f)
        val step = 0.5f
        val nx = (2 * span / step).toInt() + 1
        val scores = FloatArray(nx * nx)
        var best = -1f; var bi = 0; var bj = 0
        for (j in 0 until nx) for (i in 0 until nx) {
            val cx = gx - span + i * step
            val cy = gy - span + j * step
            if (cx < 1 || cy < 1 || cx > w - 2 || cy > h - 2) continue
            var acc = 0f
            for (k in ex.indices) {
                val dx = ex[k] - cx; val dy = ey[k] - cy
                val d = sqrt(dx * dx + dy * dy)
                if (d < 1e-3f || d > 1.8f * radius) continue
                // Edges at the iris border point outward from dark to light.
                val dot = (dx * ux[k] + dy * uy[k]) / d
                if (dot > 0f) acc += dot * dot
            }
            // Darker centres are likelier the iris.
            val dark = 255f - sample(b, w, h, cx, cy)
            val s = acc * dark
            scores[j * nx + i] = s
            if (s > best) { best = s; bi = i; bj = j }
        }
        if (best <= 0f) return null
        // Sub-step peak by a quadratic through the neighbours.
        fun at(i: Int, j: Int) = scores[j.coerceIn(0, nx - 1) * nx + i.coerceIn(0, nx - 1)]
        val ox = peak(at(bi - 1, bj), at(bi, bj), at(bi + 1, bj))
        val oy = peak(at(bi, bj - 1), at(bi, bj), at(bi, bj + 1))
        val cx = gx - span + (bi + ox) * step
        val cy = gy - span + (bj + oy) * step
        return darkCentre(b, w, h, cx, cy, radius)
    }

    /**
     * Fine step: the centre of the dark pixels around ([cx], [cy]), weighted by how much darker
     * than the iris edge level they are, a few rounds. Sub-pixel on a round dark iris; eyelids
     * cut its top and bottom, which shifts y more than x (x is what reading needs).
     */
    private fun darkCentre(g: FloatArray, w: Int, h: Int, cx0: Float, cy0: Float, radius: Float): Pair<Float, Float> {
        var cx = cx0; var cy = cy0
        val reach = 1.35f * radius
        // Iris and white levels from the darkest and lightest parts of the neighbourhood.
        val vals = ArrayList<Float>()
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            if (dx * dx + dy * dy <= (2f * radius) * (2f * radius)) vals += g[y * w + x]
        }
        if (vals.size < 20) return cx to cy
        vals.sort()
        val dark = vals[(vals.size * 0.1f).toInt()]
        val light = vals[(vals.size * 0.9f).toInt()]
        if (light - dark < 10f) return cx to cy
        val level = (dark + light) / 2f
        repeat(4) {
            var sw = 0f; var sx = 0f; var sy = 0f
            val x0 = (cx - reach).toInt().coerceAtLeast(0); val x1 = (cx + reach).toInt().coerceAtMost(w - 1)
            val y0 = (cy - reach).toInt().coerceAtLeast(0); val y1 = (cy + reach).toInt().coerceAtMost(h - 1)
            for (y in y0..y1) for (x in x0..x1) {
                val dx = x - cx; val dy = y - cy
                if (dx * dx + dy * dy > reach * reach) continue
                val wt = (level - g[y * w + x]).coerceAtLeast(0f)
                sw += wt; sx += wt * x; sy += wt * y
            }
            if (sw <= 0f) return cx to cy
            val nx = sx / sw; val ny = sy / sw
            if (kotlin.math.abs(nx - cx0) > radius || kotlin.math.abs(ny - cy0) > radius) return cx0 to cy0
            cx = nx; cy = ny
        }
        return cx to cy
    }

    private fun peak(a: Float, b: Float, c: Float): Float {
        val d = a - 2 * b + c
        return if (d >= -1e-6f) 0f else (0.5f * (a - c) / d).coerceIn(-0.5f, 0.5f)
    }

    private fun sample(g: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
        val xi = x.toInt().coerceIn(0, w - 2); val yi = y.toInt().coerceIn(0, h - 2)
        val fx = (x - xi).coerceIn(0f, 1f); val fy = (y - yi).coerceIn(0f, 1f)
        val a = g[yi * w + xi]; val b = g[yi * w + xi + 1]; val c = g[(yi + 1) * w + xi]; val d = g[(yi + 1) * w + xi + 1]
        return a * (1 - fx) * (1 - fy) + b * fx * (1 - fy) + c * (1 - fx) * fy + d * fx * fy
    }

    private fun blur(g: FloatArray, w: Int, h: Int): FloatArray {
        val t = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val l = g[y * w + (x - 1).coerceAtLeast(0)]; val r = g[y * w + (x + 1).coerceAtMost(w - 1)]
            t[y * w + x] = (l + 2 * g[y * w + x] + r) / 4f
        }
        val o = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val u = t[(y - 1).coerceAtLeast(0) * w + x]; val d = t[(y + 1).coerceAtMost(h - 1) * w + x]
            o[y * w + x] = (u + 2 * t[y * w + x] + d) / 4f
        }
        return o
    }
}
