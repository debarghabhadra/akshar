package com.aksharlens.lens.tracking

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * TEST ONLY: a printed-looking page (lines of dark "words" on light paper) that can be filmed
 * through a moving, tilting and zooming camera, with sensor noise. Coordinates are tracker
 * pixels (a 120 x 160 frame); the page is larger than the frame so nothing runs out.
 */
class SyntheticPage(seed: Int = 11, private val w: Int = 120, private val h: Int = 160) {
    private val scale = 4 // page detail is finer than a frame pixel
    private val pw = (w + 120) * scale
    private val ph = (h + 120) * scale
    private val ink = FloatArray(pw * ph) { 225f }

    init {
        val rnd = Random(seed)
        var y = 6 * scale
        while (y < ph - 12 * scale) {
            val lineH = (5 + rnd.nextInt(3)) * scale
            var x = 4 * scale
            while (x < pw - 20 * scale) {
                val wordW = (6 + rnd.nextInt(14)) * scale
                // Letters: vertical strokes with gaps, of varying height.
                var cx = x
                while (cx < x + wordW) {
                    val lw = (1 + rnd.nextInt(2)) * scale / 2 + 1
                    val top = y + rnd.nextInt(lineH / 3 + 1)
                    for (yy in top until y + lineH) for (xx in cx until minOf(cx + lw, pw)) ink[yy * pw + xx] = 40f + rnd.nextInt(30)
                    // A cross bar now and then (like a shirorekha or a crossbar).
                    if (rnd.nextInt(3) == 0) for (xx in cx until minOf(cx + 3 * scale, pw)) ink[(top) * pw + xx] = 50f
                    cx += lw + scale / 2 + rnd.nextInt(scale + 1)
                }
                x += wordW + (3 + rnd.nextInt(4)) * scale
            }
            y += lineH + (6 + rnd.nextInt(4)) * scale
        }
    }

    /** Camera pose: page point P (frame pixels, page at rest) appears at s R P + t, about the frame centre. */
    data class Pose(val tx: Float = 0f, val ty: Float = 0f, val angle: Float = 0f, val scale: Float = 1f) {
        fun map(x: Float, y: Float, cx: Float, cy: Float): Pair<Float, Float> {
            val c = cos(angle) * scale
            val s = sin(angle) * scale
            val dx = x - cx
            val dy = y - cy
            return (c * dx - s * dy + cx + tx) to (s * dx + c * dy + cy + ty)
        }

        fun unmap(x: Float, y: Float, cx: Float, cy: Float): Pair<Float, Float> {
            val c = cos(-angle) / scale
            val s = sin(-angle) / scale
            val dx = x - cx - tx
            val dy = y - cy - ty
            return (c * dx - s * dy + cx) to (s * dx + c * dy + cy)
        }
    }

    fun frame(pose: Pose, noise: Float = 3f, rnd: Random = Random(0)): LumaFrame {
        val cx = w / 2f
        val cy = h / 2f
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            // Average 2x2 page samples per pixel (a little optical blur).
            var v = 0f
            for (sy in 0..1) for (sx in 0..1) {
                val (px, py) = pose.unmap(x + 0.25f + 0.5f * sx, y + 0.25f + 0.5f * sy, cx, cy)
                v += sample((px + 60f) * scale, (py + 60f) * scale)
            }
            val n = (rnd.nextFloat() - 0.5f) * 2f * noise
            out[y * w + x] = (v / 4f + n).toInt().coerceIn(0, 255)
        }
        return LumaFrame(w, h, out)
    }

    private fun sample(x: Float, y: Float): Float {
        val x0 = floor(x).toInt().coerceIn(0, pw - 2)
        val y0 = floor(y).toInt().coerceIn(0, ph - 2)
        val fx = (x - x0).coerceIn(0f, 1f)
        val fy = (y - y0).coerceIn(0f, 1f)
        val a = ink[y0 * pw + x0]
        val b = ink[y0 * pw + x0 + 1]
        val c = ink[(y0 + 1) * pw + x0]
        val d = ink[(y0 + 1) * pw + x0 + 1]
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy
    }
}
