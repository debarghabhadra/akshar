package com.aksharlens.data.handwriting

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** One handwritten line: its box on the page and a crop holding only this line's ink. */
class PageLine(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val image: Mat, val letterH: Double)

/**
 * Finds handwritten text lines on a page by grouping ink blobs, not by boxes, so a line's crop
 * holds only its own ink (children's lines crowd and cross each other). Port of
 * ml/handwriting-ocr/page_lines.py with the same OpenCV calls, so lines come out the same.
 */
object LineFinder {
    /** Ink as 255 on 0, with ruled and squared paper lines taken out. [grey]: CV_8UC1. */
    fun inkMask(grey: Mat): Mat {
        val g = Mat()
        Imgproc.GaussianBlur(grey, g, Size(3.0, 3.0), 0.0)
        val b = Mat()
        Imgproc.threshold(g, b, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        g.release()
        val h = b.rows(); val w = b.cols()
        // drop ruled / squared paper lines: long thin runs
        for (k in listOf(Size(maxOf(25, w / 12).toDouble(), 1.0), Size(1.0, maxOf(25, h / 12).toDouble()))) {
            val lines = Mat()
            val el = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, k)
            Imgproc.morphologyEx(b, lines, Imgproc.MORPH_OPEN, el)
            Core.subtract(b, lines, b)
            lines.release(); el.release()
        }
        // sloping rules the straight opening misses: long, nearly flat straight lines
        val segs = Mat()
        Imgproc.HoughLinesP(b, segs, 1.0, Math.PI / 360, maxOf(40, w / 8), (w / 4).toDouble(), maxOf(4, w / 150).toDouble())
        for (r in 0 until segs.rows()) {
            val s = IntArray(4); segs.get(r, 0, s)
            if (Math.abs(s[3] - s[1]) <= 0.12 * Math.abs(s[2] - s[0])) {
                Imgproc.line(b, Point(s[0].toDouble(), s[1].toDouble()), Point(s[2].toDouble(), s[3].toDouble()), Scalar(0.0), 3)
            }
        }
        segs.release()
        // margin rules that lean a little once the page is turned level: long, nearly upright
        // lines (a quarter of the page high; no letter is that tall)
        val vsegs = Mat()
        Imgproc.HoughLinesP(b, vsegs, 1.0, Math.PI / 360, maxOf(40, h / 8), (h / 4).toDouble(), maxOf(4, h / 150).toDouble())
        for (r in 0 until vsegs.rows()) {
            val s = IntArray(4); vsegs.get(r, 0, s)
            if (Math.abs(s[2] - s[0]) <= 0.12 * Math.abs(s[3] - s[1])) {
                Imgproc.line(b, Point(s[0].toDouble(), s[1].toDouble()), Point(s[2].toDouble(), s[3].toDouble()), Scalar(0.0), 3)
            }
        }
        vsegs.release()
        // what is left of the rules after letters cut them: thin dashes along a row or column
        val cc = Components.of(b)
        if (cc.n > 2) {
            val hs = DoubleArray(cc.n - 1) { cc.h[it + 1].toDouble() }
            val p50 = Stats.percentile(hs, 50.0)
            val big = hs.filter { it >= p50 }.toDoubleArray()
            val lh = if (big.isNotEmpty()) Stats.median(big) else 10.0
            val thin = maxOf(3, Stats.roundHalfEven(0.15 * lh).toInt())
            val drop = BooleanArray(cc.n)
            for (i in 1 until cc.n) {
                val w_ = cc.w[i]; val h_ = cc.h[i]
                if ((h_ <= thin && w_ >= 3 * h_) || (w_ <= thin && h_ >= 3 * w_ && h_ > 1.5 * lh)) drop[i] = true
            }
            // a margin rule broken by the letters: thin upright pieces stacked at one x
            val upr = (1 until cc.n).filter { !drop[it] && cc.w[it] <= thin && cc.h[it] >= 2 * cc.w[it] }
            for (i in upr) {
                val same = upr.count { j -> Math.abs((cc.x[j] + cc.w[j] / 2.0) - (cc.x[i] + cc.w[i] / 2.0)) <= 3 }
                if (same >= 3) drop[i] = true
            }
            if (drop.any { it }) {
                val px = ByteArray(w * h); b.get(0, 0, px)
                for (k in px.indices) if (drop[cc.labels[k]]) px[k] = 0
                b.put(0, 0, px)
            }
        }
        // what the notebook printed: dotted rules, tick boxes, paper edges (PageMarks)
        val pm = Components.of(b)
        val gone = PageMarks.drop(pm, w)
        if (gone.any { it }) {
            val px = ByteArray(w * h); b.get(0, 0, px)
            for (k in px.indices) if (gone[pm.labels[k]]) px[k] = 0
            b.put(0, 0, px)
        }
        return b
    }

    fun find(grey: Mat, minAreaFrac: Double = 0.00002): List<PageLine> {
        val b = inkMask(grey)
        val H = b.rows(); val W = b.cols()
        val cc = Components.of(b)
        b.release()
        val st = cc.stats()
        val groups = LineGrouping.group(st, H, W, minAreaFrac) ?: return emptyList()
        val greyPx = ByteArray(W * H); grey.get(0, 0, greyPx)
        val paper = Stats.percentileU8(greyPx, 90.0).toInt()
        val out = ArrayList<PageLine>()
        for (ids in groups.lines) {
            val x0 = ids.minOf { st[it].x }; val y0 = ids.minOf { st[it].y }
            val x1 = ids.maxOf { st[it].x + st[it].w }; val y1 = ids.maxOf { st[it].y + st[it].h }
            val idSet = ids.toHashSet()
            val cw = x1 - x0; val ch = y1 - y0
            val crop = ByteArray(cw * ch) { paper.toByte() }
            for (y in 0 until ch) for (x in 0 until cw) {
                val k = (y0 + y) * W + (x0 + x)
                if (cc.labels[k] in idSet) crop[y * cw + x] = greyPx[k]
            }
            val m = Mat(ch, cw, CvType.CV_8UC1); m.put(0, 0, crop)
            val pad = (0.25 * groups.lh).toInt()
            val padded = Mat()
            Core.copyMakeBorder(m, padded, pad, pad, pad, pad, Core.BORDER_CONSTANT, Scalar(paper.toDouble()))
            m.release()
            out += PageLine(x0, y0, x1, y1, padded, groups.lh)
        }
        return out
    }
}

/** Connected components (8-way) with their boxes and areas; label 0 is the background. */
class Components(val n: Int, val labels: IntArray, val x: IntArray, val y: IntArray, val w: IntArray, val h: IntArray, val area: IntArray) {
    fun stats(): List<LineGrouping.Blob> = (0 until n).map { LineGrouping.Blob(x[it], y[it], w[it], h[it], area[it]) }

    companion object {
        fun of(b: Mat): Components {
            val lab = Mat(); val st = Mat(); val cen = Mat()
            val n = Imgproc.connectedComponentsWithStats(b, lab, st, cen, 8, CvType.CV_32S)
            val labels = IntArray(b.rows() * b.cols()); lab.get(0, 0, labels)
            val s = IntArray(n * 5); st.get(0, 0, s)
            lab.release(); st.release(); cen.release()
            return Components(n, labels,
                IntArray(n) { s[it * 5 + Imgproc.CC_STAT_LEFT] }, IntArray(n) { s[it * 5 + Imgproc.CC_STAT_TOP] },
                IntArray(n) { s[it * 5 + Imgproc.CC_STAT_WIDTH] }, IntArray(n) { s[it * 5 + Imgproc.CC_STAT_HEIGHT] },
                IntArray(n) { s[it * 5 + Imgproc.CC_STAT_AREA] })
        }
    }
}

/** numpy's percentile (linear interpolation) and median, and Python's round. */
object Stats {
    fun percentile(v: DoubleArray, q: Double): Double {
        if (v.isEmpty()) return Double.NaN
        val s = v.sortedArray()
        val pos = q / 100.0 * (s.size - 1)
        val lo = Math.floor(pos).toInt(); val hi = minOf(s.size - 1, lo + 1)
        return s[lo] + (s[hi] - s[lo]) * (pos - lo)
    }

    fun median(v: DoubleArray): Double = percentile(v, 50.0)

    /** Percentile of 8-bit pixels via a histogram (same result as sorting them). */
    fun percentileU8(px: ByteArray, q: Double): Double {
        val hist = LongArray(256)
        for (b in px) hist[b.toInt() and 0xFF]++
        val pos = q / 100.0 * (px.size - 1)
        val lo = Math.floor(pos).toLong()
        fun at(rank: Long): Int { var seen = 0L; for (v in 0..255) { seen += hist[v]; if (rank < seen) return v }; return 255 }
        val a = at(lo); val b = at(minOf(px.size - 1L, lo + 1))
        return a + (b - a) * (pos - lo)
    }

    fun roundHalfEven(x: Double): Double = Math.rint(x)
}

/** The blob grouping of page_lines.find_lines, apart from OpenCV, so tests can check it. */
object LineGrouping {
    // Children space words widely: blobs chain across gaps of up to CHAIN_GAP letter heights,
    // and pieces of one line at the same height join across up to JOIN_GAP.
    private const val CHAIN_GAP = 3.5
    private const val JOIN_GAP = 8.0

    data class Blob(val x: Int, val y: Int, val w: Int, val h: Int, val area: Int)
    class Result(val lines: List<List<Int>>, val lh: Double)

    /** [st]: blobs by label (0 = background). Returns the labels of each line, top to bottom. */
    fun group(st: List<Blob>, H: Int, W: Int, minAreaFrac: Double = 0.00002): Result? {
        val comps = (1 until st.size).filter { st[it].area >= maxOf(8.0, minAreaFrac * H * W) }
        if (comps.isEmpty()) return null
        val hs = comps.map { st[it].h.toDouble() }.toDoubleArray()
        val p25 = Stats.percentile(hs, 25.0)
        val above = hs.filter { it > p25 }.toDoubleArray()
        val lh = if (above.isNotEmpty()) Stats.median(above) else Stats.median(hs) // typical letter height
        // long flat pieces (bits of a ruled line) are not letters: they are placed like dots
        val big = comps.filter { st[it].h >= 0.45 * lh || (st[it].w >= 0.45 * lh && st[it].h >= 0.25 * lh) }
        val bigSet = big.toHashSet()
        val small = comps.filter { it !in bigSet }
        fun mid(i: Int): Double = if (st[i].h < 1.8 * lh) st[i].y + st[i].h / 2.0 else st[i].y + st[i].h - 0.6 * lh
        fun meanMid(ids: List<Int>) = ids.sumOf { mid(it) } / ids.size
        val parent = HashMap<Int, Int>().apply { big.forEach { put(it, it) } }
        fun find(i0: Int): Int {
            var i = i0
            while (parent[i] != i) { parent[i] = parent[parent[i]!!]!!; i = parent[i]!! }
            return i
        }
        // chain blobs into lines: a blob joins its nearest neighbour to the left at about the same height
        val order = big.sortedBy { st[it].x }
        for (i in order) {
            val xi = st[i].x
            var best: Int? = null; var bd = 0.0
            for (j in order) {
                if (j == i) continue
                val rightJ = st[j].x + st[j].w
                if (st[j].x >= xi || xi - rightJ > CHAIN_GAP * lh) continue
                val dy = Math.abs(mid(i) - mid(j))
                if (dy > 0.55 * lh) continue
                val d = maxOf(0, xi - rightJ) + 2 * dy
                if (best == null || d < bd) { best = j; bd = d }
            }
            if (best != null) parent[find(i)] = find(best)
        }
        val groups = LinkedHashMap<Int, MutableList<Int>>()
        for (i in big) groups.getOrPut(find(i)) { ArrayList() } += i
        // dots, apostrophes and other small marks go to the line just below or around them
        for (i in small) {
            val cx = st[i].x + st[i].w / 2.0; val cy = st[i].y + st[i].h / 2.0
            var best: Int? = null; var bd = 0.0
            for ((g, ids) in groups) {
                val x0 = ids.minOf { st[it].x }; val x1 = ids.maxOf { st[it].x + st[it].w }
                if (cx < x0 - lh || cx > x1 + lh) continue
                val d = Math.abs(cy + 0.3 * lh - meanMid(ids))
                if (best == null || d < bd) { best = g; bd = d }
            }
            if (best != null && bd < 1.2 * lh) groups.getValue(best) += i
        }
        // a lone blob joins the nearest line if one is close
        val lines = groups.values.sortedBy { meanMid(it) }
        val merged = ArrayList<MutableList<Int>>()
        for (ids in lines) {
            if (ids.size <= 1 && merged.isNotEmpty()) {
                val ym = meanMid(ids)
                val near = merged.minBy { Math.abs(meanMid(it) - ym) }
                if (Math.abs(meanMid(near) - ym) < 1.0 * lh) { near += ids; continue }
            }
            merged += ArrayList(ids)
        }
        // join pieces of one line that a wide gap or a tall letter split apart
        var changed = true
        while (changed) {
            changed = false
            outer@ for (A in merged) {
                for (B in merged) {
                    if (A === B) continue
                    // measured on letter-sized blobs only, so a stray dash doesn't block the join
                    val ka = A.filter { st[it].h >= 0.45 * lh }.ifEmpty { A }
                    val kb = B.filter { st[it].h >= 0.45 * lh }.ifEmpty { B }
                    val ax1 = ka.maxOf { st[it].x + st[it].w }; val bx0 = kb.minOf { st[it].x }
                    if (bx0 < ax1 - 1.2 * lh || bx0 - ax1 > JOIN_GAP * lh) continue
                    val ra = A.filter { st[it].h >= 0.45 * lh }.maxByOrNull { st[it].x + st[it].w }
                    val lb = B.filter { st[it].h >= 0.45 * lh }.minByOrNull { st[it].x }
                    if (ra == null || lb == null || Math.abs(mid(ra) - mid(lb)) > 1.0 * lh) continue
                    A += B; merged.remove(B); changed = true
                    break@outer
                }
            }
        }
        val sorted = merged.sortedBy { meanMid(it) }
        val total = comps.sumOf { st[it].area.toLong() }
        return Result(sorted.filter { ids -> ids.isNotEmpty() && ids.sumOf { st[it].area.toLong() } >= 0.01 * total }, lh)
    }
}
