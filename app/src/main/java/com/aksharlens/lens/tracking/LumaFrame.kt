package com.aksharlens.lens.tracking

/**
 * A tiny grey-scale copy of an upright analysis frame (e.g. 120 x 160), used for cheap
 * page tracking, stability and light checks. Values are luma 0..255.
 */
class LumaFrame(val width: Int, val height: Int, val data: IntArray) {
    init {
        require(data.size == width * height) { "data size ${data.size} != $width x $height" }
    }

    operator fun get(x: Int, y: Int): Int = data[y * width + x]

    fun mean(): Float {
        var s = 0L
        for (v in data) s += v
        return if (data.isEmpty()) 0f else s.toFloat() / data.size
    }

    /** Mean absolute difference to [other] (same size), sampling every [step]th pixel. */
    fun meanAbsDiff(other: LumaFrame, step: Int = 2): Float {
        if (other.width != width || other.height != height) return Float.MAX_VALUE
        var s = 0L
        var n = 0
        var i = 0
        while (i < data.size) {
            s += kotlin.math.abs(data[i] - other.data[i])
            n++
            i += step
        }
        return if (n == 0) 0f else s.toFloat() / n
    }

    /**
     * A copy with the brightness and contrast of [reference]. A still photo goes through
     * different camera processing than the analysis stream, and block matching compares raw
     * luma, so the keyframe from a photo is matched to the stream's tone first.
     */
    fun toneMatchedTo(reference: LumaFrame): LumaFrame {
        val m0 = reference.mean()
        val m1 = mean()
        val s0 = reference.std(m0)
        val s1 = std(m1)
        val gain = if (s1 < 1f) 1f else s0 / s1
        val out = IntArray(data.size) { i ->
            ((data[i] - m1) * gain + m0).let { kotlin.math.round(it).toInt().coerceIn(0, 255) }
        }
        return LumaFrame(width, height, out)
    }

    private fun std(mean: Float): Float {
        if (data.isEmpty()) return 0f
        var s = 0.0
        for (v in data) {
            val d = v - mean
            s += d * d
        }
        return kotlin.math.sqrt(s / data.size).toFloat()
    }

    companion object {
        /** Luma from packed ARGB pixels (Bitmap.getPixels order). */
        fun fromArgb(width: Int, height: Int, argb: IntArray): LumaFrame {
            val out = IntArray(width * height)
            for (i in out.indices) {
                val c = argb[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                out[i] = (r * 77 + g * 150 + b * 29) shr 8
            }
            return LumaFrame(width, height, out)
        }
    }
}
