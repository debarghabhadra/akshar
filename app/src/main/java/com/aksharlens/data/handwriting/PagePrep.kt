package com.aksharlens.data.handwriting

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cleans a photo of a written page before the line finder sees it. Photos are often taken with
 * the page lying crooked on a dark desk: the desk counts as "ink", and lines that slope 10° make
 * each line's crop tall, so the letters shrink to a few pixels in the line model. Here:
 *  1. the paper is found (largest bright shape) and everything outside it is painted paper colour,
 *  2. light is flattened (shadows across the page),
 *  3. the page is turned so the lines are level (the angle where rows of ink are tightest).
 * [HandwritingReader] reads both this page and the photo as taken, and keeps the reading with more
 * confident letters, so this step can only help. Always returns a new Mat (the caller releases it).
 */
object PagePrep {
    const val MAX_ANGLE = 20.0
    const val STEP = 0.5
    /** Turning must make the ink rows this much tighter than leaving the page as it is. */
    const val TURN_GAIN = 1.05
    const val MIN_TURN = 1.0

    fun prepare(grey: Mat): Mat {
        val cropped = cropToPaper(grey)
        var out = flattenLight(cropped ?: grey)
        cropped?.release()
        // a shadow edge or the paper's edge left in the crop can pull the all-ink angle to itself:
        // when the word-sized ink disagrees by more than SKEW_DISAGREE, the words win
        var angle = skewAngle(out)
        val (pts, size) = wordInk(out)
        val words = bestAngle(pts.first, pts.second, size.first, size.second)
        if (abs(words - angle) > SKEW_DISAGREE) angle = words
        if (abs(angle) >= MIN_TURN) {
            val turned = rotate(out, angle)
            out.release()
            out = turned
        }
        return out
    }

    /** The page with everything outside the paper painted paper colour, cropped to the paper; null if no paper shape is clear. */
    fun cropToPaper(grey: Mat): Mat? {
        val h = grey.rows(); val w = grey.cols()
        val s = minOf(1.0, 1000.0 / maxOf(h, w))
        val small = Mat(); Imgproc.resize(grey, small, Size(maxOf(1.0, w * s), maxOf(1.0, h * s)), 0.0, 0.0, Imgproc.INTER_AREA)
        val blur = Mat(); Imgproc.GaussianBlur(small, blur, Size(5.0, 5.0), 0.0)
        val bin = Mat(); Imgproc.threshold(blur, bin, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
        blur.release()
        val contours = ArrayList<MatOfPoint>()
        val hier = Mat()
        Imgproc.findContours(bin, contours, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        hier.release(); bin.release()
        val best = contours.maxByOrNull { Imgproc.contourArea(it) }
        val frac = best?.let { Imgproc.contourArea(it) / (small.rows().toDouble() * small.cols()) } ?: 0.0
        // No clear paper (the page fills the photo, or nothing bright is big enough): leave it.
        if (best == null || frac < 0.10 || frac > 0.97) {
            contours.forEach { it.release() }; small.release()
            return null
        }
        val maskSmall = Mat.zeros(small.size(), CvType.CV_8UC1)
        Imgproc.drawContours(maskSmall, listOf(best), -1, Scalar(255.0), -1)
        contours.forEach { it.release() }
        // Stay a little inside the paper's edge: the edge and its shadow are not writing.
        val k = maxOf(3, (0.015 * minOf(small.rows(), small.cols())).toInt())
        val el = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(k.toDouble(), k.toDouble()))
        Imgproc.erode(maskSmall, maskSmall, el)
        el.release(); small.release()
        val mask = Mat(); Imgproc.resize(maskSmall, mask, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_NEAREST)
        maskSmall.release()
        return try { cropWithMask(grey, mask) } finally { mask.release() }
    }

    /** [grey] cropped to [mask]'s box, with everything outside the mask painted the paper's median colour; null if the box is tiny. */
    fun cropWithMask(grey: Mat, mask: Mat): Mat? {
        val h = grey.rows(); val w = grey.cols()
        val px = ByteArray(w * h); grey.get(0, 0, px)
        val mk = ByteArray(w * h); mask.get(0, 0, mk)
        val box: Rect = Imgproc.boundingRect(mask)
        if (box.width < 16 || box.height < 16) return null
        val hist = LongArray(256)
        for (i in px.indices) if (mk[i].toInt() != 0) hist[px[i].toInt() and 0xFF]++
        val paper = medianOf(hist)
        val crop = ByteArray(box.width * box.height)
        for (y in 0 until box.height) for (x in 0 until box.width) {
            val i = (box.y + y) * w + box.x + x
            crop[y * box.width + x] = if (mk[i].toInt() != 0) px[i] else paper.toByte()
        }
        return Mat(box.height, box.width, CvType.CV_8UC1).also { it.put(0, 0, crop) }
    }

    // ---- Second clean-up (19 Dec): a paper finder that follows the sheet through shadows ----
    // The first clean-up finds the paper with one brightness cut-off, so a shadow across the
    // page cuts the shadowed half away (and a sheet filling the photo gets half of it painted
    // over). This one grows from the brightest part of the sheet across gentle changes only:
    // a shadow fades slowly, the edge of the paper against the desk is a jump.
    // HandwritingReader reads this page too, and keeps whichever reading is most confident.
    const val GROW_SIDE = 400
    const val GROW_STEP = 4
    const val GROW_FLOOR = 0.45

    /** Like [prepare], with the shadow-following paper finder. Always returns a new Mat. */
    const val SKEW_DISAGREE = 5.0

    fun prepare2(grey: Mat): Mat {
        val cropped = cropToPaper2(grey)
        var out = flattenLight(cropped ?: grey)
        cropped?.release()
        // a shadow edge or the paper's edge left in the crop can pull the all-ink angle to itself:
        // when the word-sized ink disagrees by more than SKEW_DISAGREE, the words win
        var angle = skewAngle(out)
        val (pts, size) = wordInk(out)
        val words = bestAngle(pts.first, pts.second, size.first, size.second)
        if (abs(words - angle) > SKEW_DISAGREE) angle = words
        if (abs(angle) >= MIN_TURN) {
            val turned = rotate(out, angle)
            out.release()
            out = turned
        }
        return out
    }

    /** The sheet cropped out with the grown mask; null when the sheet fills the photo; the first finder when growing finds nothing. */
    fun cropToPaper2(grey: Mat): Mat? {
        val h = grey.rows(); val w = grey.cols()
        val s = GROW_SIDE.toDouble() / maxOf(h, w)
        val sw = maxOf(1, (w * s).toInt()); val sh = maxOf(1, (h * s).toInt())
        val small = Mat(); Imgproc.resize(grey, small, Size(sw.toDouble(), sh.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val k = maxOf(3, (0.03 * maxOf(sw, sh)).toInt() or 1).toDouble()
        val el = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k, k))
        Imgproc.morphologyEx(small, small, Imgproc.MORPH_CLOSE, el) // ink and rules filled in
        el.release()
        Imgproc.medianBlur(small, small, 5)
        val blur = Mat(); Imgproc.GaussianBlur(small, blur, Size(0.0, 0.0), maxOf(sw, sh) / 20.0)
        val seed = Core.minMaxLoc(blur).maxLoc
        blur.release()
        val px = ByteArray(sw * sh); small.get(0, 0, px)
        small.release()
        val v = IntArray(px.size) { px[it].toInt() and 0xFF }
        val grown = grow(v, sw, sh, seed.y.toInt() * sw + seed.x.toInt(), GROW_STEP, GROW_FLOOR)
        val frac = grown.count { it }.toDouble() / grown.size
        if (frac > 0.97) return null // the sheet fills the photo: nothing to cut away
        if (frac < 0.10) return cropToPaper(grey)
        val m = Mat(sh, sw, CvType.CV_8UC1)
        m.put(0, 0, ByteArray(grown.size) { if (grown[it]) 255.toByte() else 0 })
        // fill holes (big ink blots, a sticker) with the outline of the largest piece
        val contours = ArrayList<MatOfPoint>(); val hier = Mat()
        Imgproc.findContours(m, contours, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        hier.release()
        val filled = Mat.zeros(m.size(), CvType.CV_8UC1)
        m.release()
        contours.maxByOrNull { Imgproc.contourArea(it) }?.let { Imgproc.drawContours(filled, listOf(it), -1, Scalar(255.0), -1) }
        contours.forEach { it.release() }
        val e = maxOf(3, (0.015 * minOf(sw, sh)).toInt()).toDouble()
        val el2 = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(e, e))
        Imgproc.erode(filled, filled, el2)
        el2.release()
        val mask = Mat(); Imgproc.resize(filled, mask, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_NEAREST)
        filled.release()
        return try {
            val q = if (PERSPECTIVE) paperQuad(mask) else null
            if (q != null) flattenQuad(grey, q) else cropWithMask(grey, mask)
        } finally { mask.release() }
    }

    // ---- v4 (20 Dec): a flat page photographed at a slant (the far edge looks shorter) ----
    // When the grown paper is clearly four-sided with all four corners inside the photo, the page
    // is stretched back into a rectangle. Anything less certain (a corner hidden, a torn or bent
    // edge, a page already square on) keeps the plain crop. Same as page_prep.paper_quad.
    const val PERSPECTIVE = true
    const val QUAD_FILL = 0.92   // the four corners must hold this much of the paper's outline
    const val QUAD_EDGE = 0.01   // a corner this close to the photo's edge may be the photo's corner
    const val QUAD_SLANT = 3.0   // degrees off square (or 4% side difference) before stretching

    /** The paper's corners (tl, tr, br, bl) when it is a clean slanted quadrilateral, else null. */
    fun paperQuad(mask: Mat): List<DoubleArray>? {
        val h = mask.rows(); val w = mask.cols()
        val contours = ArrayList<MatOfPoint>(); val hier = Mat()
        Imgproc.findContours(mask, contours, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        hier.release()
        try {
            val c = contours.maxByOrNull { Imgproc.contourArea(it) } ?: return null
            val area = Imgproc.contourArea(c)
            if (area < 0.15 * h * w) return null
            val idx = MatOfInt(); Imgproc.convexHull(c, idx)
            val all = c.toArray(); val hullPts = idx.toArray().map { all[it] }
            idx.release()
            val hull2f = MatOfPoint2f(*hullPts.toTypedArray())
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(hull2f, approx, 0.02 * Imgproc.arcLength(hull2f, true), true)
            val qp = approx.toArray()
            hull2f.release(); approx.release()
            if (qp.size != 4) return null
            val qi = MatOfPoint(*qp.map { Point(it.x, it.y) }.toTypedArray())
            val convex = Imgproc.isContourConvex(qi)
            val qArea = Imgproc.contourArea(qi)
            qi.release()
            if (!convex || area < QUAD_FILL * qArea) return null // torn, bent or partly hidden
            val q = orderCorners(qp.map { doubleArrayOf(it.x, it.y) })
            return if (worthFlattening(q, w, h)) q else null
        } finally { contours.forEach { it.release() } }
    }

    /** tl, tr, br, bl (smallest x+y, smallest y-x, largest x+y, largest y-x). Pure Kotlin. */
    fun orderCorners(p: List<DoubleArray>): List<DoubleArray> = listOf(
        p.minByOrNull { it[0] + it[1] }!!, p.minByOrNull { it[1] - it[0] }!!,
        p.maxByOrNull { it[0] + it[1] }!!, p.maxByOrNull { it[1] - it[0] }!!)

    /** All corners inside the photo and the page clearly off square. Pure Kotlin. */
    fun worthFlattening(q: List<DoubleArray>, w: Int, h: Int): Boolean {
        val mx = QUAD_EDGE * w; val my = QUAD_EDGE * h
        for (p in q) if (p[0] <= mx || p[0] >= w - 1 - mx || p[1] <= my || p[1] >= h - 1 - my) return false
        fun len(a: DoubleArray, b: DoubleArray) = Math.hypot(a[0] - b[0], a[1] - b[1])
        fun ang(a: DoubleArray, b: DoubleArray, c: DoubleArray): Double {
            val v1x = a[0] - b[0]; val v1y = a[1] - b[1]; val v2x = c[0] - b[0]; val v2y = c[1] - b[1]
            val cosv = (v1x * v2x + v1y * v2y) / (Math.hypot(v1x, v1y) * Math.hypot(v2x, v2y) + 1e-9)
            return Math.toDegrees(Math.acos(cosv.coerceIn(-1.0, 1.0)))
        }
        val off = (0 until 4).maxOf { k -> abs(90 - ang(q[(k + 3) % 4], q[k], q[(k + 1) % 4])) }
        val side = (0 until 4).map { len(q[it], q[(it + 1) % 4]) }
        val r = minOf(minOf(side[0], side[2]) / maxOf(side[0], side[2]), minOf(side[1], side[3]) / maxOf(side[1], side[3]))
        return !(off < QUAD_SLANT && r > 0.96)
    }

    /** The page inside corners [q] (tl, tr, br, bl) stretched to a rectangle as long as its longer sides. */
    fun flattenQuad(grey: Mat, q: List<DoubleArray>): Mat {
        val (tl, tr, br, bl) = q
        fun len(a: DoubleArray, b: DoubleArray) = Math.hypot(a[0] - b[0], a[1] - b[1])
        val W = maxOf(len(tr, tl), len(br, bl)).roundToInt(); val H = maxOf(len(bl, tl), len(br, tr)).roundToInt()
        val src = MatOfPoint2f(*q.map { Point(it[0], it[1]) }.toTypedArray())
        val dst = MatOfPoint2f(Point(0.0, 0.0), Point(W - 1.0, 0.0), Point(W - 1.0, H - 1.0), Point(0.0, H - 1.0))
        val m = Imgproc.getPerspectiveTransform(src, dst)
        val out = Mat()
        Imgproc.warpPerspective(grey, out, m, Size(W.toDouble(), H.toDouble()), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE)
        src.release(); dst.release(); m.release()
        return out
    }

    /**
     * Pixels joined to [seed] through neighbours (up, down, left, right) that differ by at most
     * [step] and are at least [floorFrac] of the seed's brightness. Pure Kotlin, tested.
     */
    fun grow(v: IntArray, w: Int, h: Int, seed: Int, step: Int, floorFrac: Double): BooleanArray {
        val inside = BooleanArray(v.size)
        if (seed !in v.indices) return inside
        val floor = floorFrac * v[seed]
        val stack = IntArray(v.size); var top = 0
        inside[seed] = true; stack[top++] = seed
        while (top > 0) {
            val i = stack[--top]
            val c = v[i]; val x = i % w; val y = i / w
            fun visit(n: Int) {
                if (!inside[n] && kotlin.math.abs(v[n] - c) <= step && v[n] >= floor) { inside[n] = true; stack[top++] = n }
            }
            if (y > 0) visit(i - w)
            if (y < h - 1) visit(i + w)
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
        }
        return inside
    }

    /** Divides the page by its own blurred brightness, so shadows and uneven light go flat. */
    fun flattenLight(grey: Mat): Mat {
        val k = maxOf(15, ((0.04 * maxOf(grey.rows(), grey.cols())).toInt() / 2) * 2 + 1).toDouble()
        val bg = Mat()
        val el = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k, k))
        Imgproc.morphologyEx(grey, bg, Imgproc.MORPH_CLOSE, el) // ink filled in with the paper around it
        el.release()
        Imgproc.GaussianBlur(bg, bg, Size(0.0, 0.0), k / 4)
        val f = Mat(); grey.convertTo(f, CvType.CV_32F)
        val b = Mat(); bg.convertTo(b, CvType.CV_32F)
        bg.release()
        Core.max(b, Scalar(1.0), b)
        Core.divide(f, b, f, 235.0)
        val out = Mat(); f.convertTo(out, CvType.CV_8U) // saturates to 0..255
        f.release(); b.release()
        return out
    }

    /** Degrees to turn [grey] (counter-clockwise, as OpenCV) so its lines are level; 0 when turning doesn't help. */
    fun skewAngle(grey: Mat): Double {
        val h = grey.rows(); val w = grey.cols()
        val s = minOf(1.0, 800.0 / maxOf(h, w))
        val small = Mat(); Imgproc.resize(grey, small, Size(maxOf(1.0, w * s), maxOf(1.0, h * s)), 0.0, 0.0, Imgproc.INTER_AREA)
        Imgproc.GaussianBlur(small, small, Size(3.0, 3.0), 0.0)
        val ink = Mat(); Imgproc.threshold(small, ink, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        val sw = ink.cols(); val sh = ink.rows()
        val px = ByteArray(sw * sh); ink.get(0, 0, px)
        small.release(); ink.release()
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (y in 0 until sh) for (x in 0 until sw) if (px[y * sw + x].toInt() != 0) { xs += x; ys += y }
        return bestAngle(xs.toIntArray(), ys.toIntArray(), sw, sh)
    }

    /**
     * The angle (degrees) whose turn packs the ink points into the tightest rows: rows of ink are
     * summed and squared, which is largest when each written line falls on as few rows as
     * possible. 0 unless turning beats leaving it by [TURN_GAIN]. Pure Kotlin, tested.
     */
    fun bestAngle(xs: IntArray, ys: IntArray, w: Int, h: Int): Double {
        if (xs.isEmpty()) return 0.0
        val flat = rowScore(xs, ys, w, h, 0.0)
        var best = 0.0; var bestScore = flat
        var a = -MAX_ANGLE
        while (a <= MAX_ANGLE + 1e-9) {
            val sc = rowScore(xs, ys, w, h, a)
            if (sc > bestScore) { bestScore = sc; best = a }
            a += STEP
        }
        return if (abs(best) >= MIN_TURN && bestScore > TURN_GAIN * flat) best else 0.0
    }

    /** Sum of squared ink counts per row after turning the points by [deg] about the page centre (OpenCV's direction). */
    private fun rowScore(xs: IntArray, ys: IntArray, w: Int, h: Int, deg: Double): Double {
        val cx = w / 2.0; val cy = h / 2.0
        val span = (w + h) * 2 + 4
        val r = Math.toRadians(deg)
        val c = cos(r); val sn = sin(r)
        val rows = DoubleArray(span)
        for (i in xs.indices) {
            val y = -(xs[i] - cx) * sn + (ys[i] - cy) * c + cy
            val k = (y.roundToInt() + span / 4).coerceIn(0, span - 1)
            rows[k] += 1.0
        }
        var sum = 0.0
        for (v in rows) sum += v * v
        return sum
    }

    // ---- Pages photographed turned (19 Dec night) ----
    // The team's first real sheets were often shot with the page a quarter turn round or at a
    // steep slant (30-75°); the level-lines search above only looks 20° each way. Here every
    // angle is searched (lines are lines whichever way round), using only word-sized ink, and a
    // sideways page is read both ways round, since the lines don't say which way up it is.
    const val WIDE_STEP = 1.0
    /** An ink shape longer than this share of the page is not a word (paper edge, desk, rule, margin). */
    const val BIG_SHAPE = 0.25
    /** Lines steeper than this (degrees) are only read from the turned pages. */
    const val STEEP = 20.0

    /** Angle in [-90, 90) whose turn packs the ink into the tightest rows: every 1°, then 0.25° round the best. Pure Kotlin, tested. */
    fun bestAngleWide(xs: IntArray, ys: IntArray, w: Int, h: Int): Double {
        if (xs.isEmpty()) return 0.0
        val flat = rowScore(xs, ys, w, h, 0.0)
        var best = 0.0; var bestScore = flat
        var a = -90.0
        while (a < 90.0 - 1e-9) {
            val sc = rowScore(xs, ys, w, h, a)
            if (sc > bestScore) { bestScore = sc; best = a }
            a += WIDE_STEP
        }
        val c = best
        for (k in -4..4) {
            val b = c + k * 0.25
            val sc = rowScore(xs, ys, w, h, b)
            if (sc > bestScore) { bestScore = sc; best = b }
        }
        if (best >= 90.0) best -= 180.0
        return if (abs(best) >= MIN_TURN && bestScore > TURN_GAIN * flat) best else 0.0
    }

    /** Ink points of word-sized shapes on [grey] shrunk to 800 px, and that size. */
    fun wordInk(grey: Mat): Pair<Pair<IntArray, IntArray>, Pair<Int, Int>> {
        val h = grey.rows(); val w = grey.cols()
        val s = minOf(1.0, 800.0 / maxOf(h, w))
        val small = Mat(); Imgproc.resize(grey, small, Size(maxOf(1.0, w * s), maxOf(1.0, h * s)), 0.0, 0.0, Imgproc.INTER_AREA)
        Imgproc.GaussianBlur(small, small, Size(3.0, 3.0), 0.0)
        val ink = Mat(); Imgproc.threshold(small, ink, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        small.release()
        val cc = Components.of(ink)
        val sw = ink.cols(); val sh = ink.rows()
        ink.release()
        val big = maxOf(sw, sh)
        val keep = BooleanArray(cc.n) { it > 0 && maxOf(cc.w[it], cc.h[it]) < BIG_SHAPE * big }
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (y in 0 until sh) for (x in 0 until sw) if (keep[cc.labels[y * sw + x]]) { xs += x; ys += y }
        return (xs.toIntArray() to ys.toIntArray()) to (sw to sh)
    }

    /** The sheet cropped out with the shadow-following finder and flat light, not yet turned. */
    fun flatPage(grey: Mat): Mat {
        val cropped = cropToPaper2(grey)
        val out = flattenLight(cropped ?: grey)
        cropped?.release()
        return out
    }

    /**
     * The angle of the lines on [grey] (any way round) and the pages to read for it: turned level
     * (finished with the small-turn search on all the ink), and for a sideways page (over 45°)
     * also the other way round. The caller releases the Mats.
     */
    fun turnedPages(grey: Mat): Pair<Double, List<Pair<String, Mat>>> {
        val flat = flatPage(grey)
        try {
            val (pts, size) = wordInk(flat)
            val a = bestAngleWide(pts.first, pts.second, size.first, size.second)
            fun level(deg: Double): Mat {
                val page = if (abs(deg) >= MIN_TURN) rotate(flat, deg) else flat.clone()
                val fine = skewAngle(page)
                if (abs(fine) < MIN_TURN) return page
                return rotate(page, fine).also { page.release() }
            }
            val out = ArrayList<Pair<String, Mat>>()
            out += "turned" to level(a)
            if (abs(a) > 45) out += "turned other way" to level(if (a < 0) a + 180.0 else a - 180.0)
            return a to out
        } finally {
            flat.release()
        }
    }

    /** [grey] turned by [deg] degrees, grown so nothing is cut off; new corners are paper colour. */
    fun rotate(grey: Mat, deg: Double): Mat {
        val h = grey.rows(); val w = grey.cols()
        val px = ByteArray(w * h); grey.get(0, 0, px)
        val paper = Stats.percentileU8(px, 90.0)
        val m = Imgproc.getRotationMatrix2D(org.opencv.core.Point(w / 2.0, h / 2.0), deg, 1.0)
        val r = Math.toRadians(deg)
        val nw = (h * abs(sin(r)) + w * abs(cos(r))).toInt()
        val nh = (h * abs(cos(r)) + w * abs(sin(r))).toInt()
        m.put(0, 2, m.get(0, 2)[0] + nw / 2.0 - w / 2.0)
        m.put(1, 2, m.get(1, 2)[0] + nh / 2.0 - h / 2.0)
        val out = Mat()
        Imgproc.warpAffine(grey, out, m, Size(nw.toDouble(), nh.toDouble()), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT, Scalar(paper))
        m.release()
        return out
    }

    private fun medianOf(hist: LongArray): Int {
        val total = hist.sum()
        var seen = 0L
        for (v in 0..255) { seen += hist[v]; if (seen * 2 >= total) return v }
        return 255
    }

    /**
     * How good a page reading is: letters read with confidence count, very unsure ones count
     * against it. A crooked photo read as is gives many unsure scraps; read clean it gives words.
     */
    fun score(words: List<ReadWord>): Double {
        var s = 0.0
        for (w in words) for (l in w.letters) s += when {
            l.p >= LineAssembler.SURE_P -> 1.0
            l.p < 0.5 -> -0.5
            else -> 0.0
        }
        return s
    }
}
