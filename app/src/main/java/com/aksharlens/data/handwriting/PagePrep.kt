package com.aksharlens.data.handwriting

import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Cleans a phone photo of a page before lines are looked for. A photo is not a scan: the desk
 * around the sheet, the phone's shadow and uneven light turn into "ink" once the page is
 * thresholded, and a sheet lying at a slant splits each written line in two. So, when a sheet
 * is clearly seen on a darker background:
 *  1. keep only what is on the sheet;
 *  2. even out uneven light by dividing by the paper's own brightness;
 *  3. turn the sheet level and crop to it.
 * A page that fills the photo is left as it is. On a real child's page photographed on a dark
 * desk (18 Dec) this took the reading from 2 of 10 words right to 8 of 10.
 */
object PagePrep {
    private const val UNEVEN = 30.0
    private const val PAPER = 235.0

    class Sheet(val mask: Mat, val angle: Double)

    /** [grey]: CV_8UC1. Returns a new Mat (the caller releases both). */
    fun clean(grey: Mat): Mat {
        val sheet = findSheet(grey) ?: return grey.clone()
        val h = grey.rows(); val w = grey.cols()
        val mask = sheet.mask
        val k = maxOf(15, (minOf(h, w) / 20) or 1)
        val bg = Mat()
        val el = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble()))
        Imgproc.morphologyEx(grey, bg, Imgproc.MORPH_CLOSE, el) // the paper's brightness, ink closed over
        el.release()
        Imgproc.GaussianBlur(bg, bg, Size(0.0, 0.0), k / 3.0)
        val bgPx = ByteArray(h * w); bg.get(0, 0, bgPx); bg.release()
        val mPx = ByteArray(h * w); mask.get(0, 0, mPx)
        val px = ByteArray(h * w); grey.get(0, 0, px)

        var n = 0
        for (v in mPx) if (v != 0.toByte()) n++
        val onPaper = ByteArray(n).also { var j = 0; for (i in mPx.indices) if (mPx[i] != 0.toByte()) it[j++] = bgPx[i] }
        val uneven = Stats.percentileU8(onPaper, 95.0) - Stats.percentileU8(onPaper, 5.0) > UNEVEN
        if (uneven) for (i in px.indices) {
            val b = maxOf(1, bgPx[i].toInt() and 0xFF)
            px[i] = minOf(255.0, (px[i].toInt() and 0xFF).toDouble() / b * PAPER).toInt().toByte()
        }
        val paperPx = ByteArray(n).also { var j = 0; for (i in mPx.indices) if (mPx[i] != 0.toByte()) it[j++] = px[i] }
        val paper = Stats.percentileU8(paperPx, 90.0).toInt().toByte()
        for (i in px.indices) if (mPx[i] == 0.toByte()) px[i] = paper
        var out = Mat(h, w, CvType.CV_8UC1).also { it.put(0, 0, px) }
        var m = mask
        if (Math.abs(sheet.angle) > 1.0) {
            val r = Imgproc.getRotationMatrix2D(Point(w / 2.0, h / 2.0), sheet.angle, 1.0)
            val o2 = Mat(); val m2 = Mat()
            Imgproc.warpAffine(out, o2, r, Size(w.toDouble(), h.toDouble()), Imgproc.INTER_LINEAR, org.opencv.core.Core.BORDER_CONSTANT, Scalar((paper.toInt() and 0xFF).toDouble()))
            Imgproc.warpAffine(m, m2, r, Size(w.toDouble(), h.toDouble()), Imgproc.INTER_NEAREST)
            r.release(); out.release(); m.release()
            out = o2; m = m2
        }
        val box = Imgproc.boundingRect(m)
        m.release()
        if (box.width < 2 || box.height < 2) return out
        val crop = Mat(out, Rect(box.x, box.y, box.width, box.height)).clone()
        out.release()
        return crop
    }

    /**
     * The sheet: the largest bright region, clearly brighter than around it, as a filled
     * outline, and the angle (degrees) its most level edge leans. Null when no sheet stands out
     * or it fills almost all of the photo.
     */
    fun findSheet(grey: Mat): Sheet? {
        val h = grey.rows(); val w = grey.cols()
        val s = 600.0 / maxOf(h, w)
        val g = Mat()
        Imgproc.resize(grey, g, Size(maxOf(1, (w * s).toInt()).toDouble(), maxOf(1, (h * s).toInt()).toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        Imgproc.GaussianBlur(g, g, Size(9.0, 9.0), 0.0)
        val b = Mat()
        Imgproc.threshold(g, b, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
        val k15 = Mat.ones(15, 15, CvType.CV_8U)
        Imgproc.morphologyEx(b, b, Imgproc.MORPH_CLOSE, k15) // close over the writing
        k15.release()
        val cc = Components.of(b)
        b.release()
        if (cc.n < 2) { g.release(); return null }
        val i = (1 until cc.n).maxBy { cc.area[it] }
        val total = g.rows() * g.cols()
        if (cc.area[i] < 0.12 * total || cc.area[i] > 0.9 * total) { g.release(); return null }
        val gp = ByteArray(total); g.get(0, 0, gp)
        var inS = 0.0; var inN = 0; var outS = 0.0; var outN = 0
        for (p in 0 until total) {
            val v = (gp[p].toInt() and 0xFF).toDouble()
            if (cc.labels[p] == i) { inS += v; inN++ } else { outS += v; outN++ }
        }
        if (outN == 0 || inS / inN - outS / outN < 40) { g.release(); return null }
        val sel = ByteArray(total) { if (cc.labels[it] == i) 255.toByte() else 0 }
        val one = Mat(g.rows(), g.cols(), CvType.CV_8UC1).also { it.put(0, 0, sel) }
        val contours = ArrayList<MatOfPoint>(); val hier = Mat()
        Imgproc.findContours(one, contours, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        hier.release(); one.release()
        val c = contours.maxByOrNull { Imgproc.contourArea(it) } ?: run { g.release(); return null }
        val hullIdx = org.opencv.core.MatOfInt()
        Imgproc.convexHull(c, hullIdx)
        val pts = c.toArray()
        val hull = MatOfPoint(*hullIdx.toArray().map { pts[it] }.toTypedArray())
        hullIdx.release()
        val small = Mat.zeros(g.size(), CvType.CV_8UC1)
        Imgproc.fillConvexPoly(small, hull, Scalar(255.0))
        hull.release()
        val k9 = Mat.ones(9, 9, CvType.CV_8U)
        Imgproc.erode(small, small, k9) // stay inside the edge, off the sheet's border and shadow
        k9.release()
        val rect = Imgproc.minAreaRect(MatOfPoint2f(*pts))
        contours.forEach { it.release() }
        val corners = arrayOfNulls<Point>(4); rect.points(corners)
        var angle = 0.0; var bestFlat = Double.NEGATIVE_INFINITY
        for (e in 0 until 4) {
            val a = corners[e]!!; val z = corners[(e + 1) % 4]!!
            val dx = z.x - a.x; val dy = z.y - a.y
            val flat = Math.abs(dx) - Math.abs(dy)
            if (flat > bestFlat) { bestFlat = flat; angle = Math.toDegrees(Math.atan2(dy, dx)) }
        }
        if (angle > 90) angle -= 180
        if (angle < -90) angle += 180
        if (Math.abs(angle) > 30) angle = 0.0
        val mask = Mat()
        Imgproc.resize(small, mask, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_NEAREST)
        small.release(); g.release()
        return Sheet(mask, angle)
    }
}
