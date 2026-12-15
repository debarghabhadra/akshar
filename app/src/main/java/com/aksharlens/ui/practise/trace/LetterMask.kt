package com.aksharlens.ui.practise.trace

/**
 * The shape of one letter as a coarse grid of cells, made from the glyph the app font actually
 * draws (so any letter works without hand-drawn outlines). Pure Kotlin: the screen renders the
 * glyph to a bitmap and passes its alpha channel to [fromAlpha].
 *
 * Coordinates are normalised to the letter box: (0,0) top-left, (1,1) bottom-right.
 */
class LetterMask(val cols: Int, val rows: Int, private val cells: BooleanArray) {
    init {
        require(cols > 0 && rows > 0 && cells.size == cols * rows) { "bad mask size" }
    }

    /** Number of letter cells. */
    val size: Int = cells.count { it }

    /** A copy of the cells, row-major (for thinning into a template). */
    fun cellsCopy(): BooleanArray = cells.copyOf()

    operator fun get(c: Int, r: Int): Boolean =
        c in 0 until cols && r in 0 until rows && cells[r * cols + c]

    fun cellOf(x: Float, y: Float): Pair<Int, Int> =
        (x * cols).toInt().coerceIn(0, cols - 1) to (y * rows).toInt().coerceIn(0, rows - 1)

    /** True if (x, y) is on the letter or within [tolerance] cells of it. */
    fun near(x: Float, y: Float, tolerance: Int = 1): Boolean {
        if (x < 0f || y < 0f || x > 1f || y > 1f) return false
        val (c, r) = cellOf(x, y)
        for (dr in -tolerance..tolerance) for (dc in -tolerance..tolerance) if (this[c + dc, r + dr]) return true
        return false
    }

    /** Bounding box of the letter cells in normalised coordinates (left, top, right, bottom). */
    val bounds: FloatArray by lazy {
        var l = cols; var t = rows; var rgt = -1; var b = -1
        for (r in 0 until rows) for (c in 0 until cols) if (cells[r * cols + c]) {
            if (c < l) l = c; if (c > rgt) rgt = c; if (r < t) t = r; if (r > b) b = r
        }
        if (rgt < 0) floatArrayOf(0f, 0f, 1f, 1f)
        else floatArrayOf(l / cols.toFloat(), t / rows.toFloat(), (rgt + 1) / cols.toFloat(), (b + 1) / rows.toFloat())
    }

    companion object {
        /**
         * Builds a [cols] x [rows] mask from a rendered glyph's alpha values (0..255, row-major,
         * [width] x [height]). A cell is part of the letter if enough of its pixels are inked.
         */
        fun fromAlpha(width: Int, height: Int, alpha: IntArray, cols: Int = 40, rows: Int = 40, minInk: Float = 0.12f): LetterMask {
            require(alpha.size == width * height) { "alpha size" }
            val out = BooleanArray(cols * rows)
            for (r in 0 until rows) for (c in 0 until cols) {
                val x0 = c * width / cols; val x1 = maxOf(x0 + 1, (c + 1) * width / cols)
                val y0 = r * height / rows; val y1 = maxOf(y0 + 1, (r + 1) * height / rows)
                var inked = 0; var n = 0
                for (y in y0 until minOf(y1, height)) for (x in x0 until minOf(x1, width)) {
                    n++
                    if (alpha[y * width + x] >= 128) inked++
                }
                out[r * cols + c] = n > 0 && inked >= n * minInk
            }
            return LetterMask(cols, rows, out)
        }
    }
}
