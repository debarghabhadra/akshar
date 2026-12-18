package com.aksharlens.data.handwriting

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Line preparation, as line_model.prep_line and line_model.variants. */
object LinePrep {
    const val LH = 40
    const val LW = 480

    /** Grey line -> model input (1, LH, LW, 1), ink bright, contrast stretched, left aligned; and the width used. */
    fun prepLine(img: Mat): Pair<ByteBuffer, Int> {
        val h = img.rows(); val w = img.cols()
        val px = ByteArray(h * w); img.get(0, 0, px)
        val lo = Stats.percentileU8(px, 2.0); val hi = Stats.percentileU8(px, 98.0)
        val span = maxOf(1.0, hi - lo).toFloat()
        val g = FloatArray(h * w) { (((hi - (px[it].toInt() and 0xFF)).toFloat()) / span).coerceIn(0f, 1f) }
        val nw = maxOf(8, minOf(LW, Math.rint(w * LH.toDouble() / h).toInt()))
        val src = Mat(h, w, CvType.CV_32FC1); src.put(0, 0, g)
        val dst = Mat()
        Imgproc.resize(src, dst, Size(nw.toDouble(), LH.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val r = FloatArray(nw * LH); dst.get(0, 0, r)
        src.release(); dst.release()
        val buf = ByteBuffer.allocateDirect(4 * LH * LW).order(ByteOrder.nativeOrder())
        val fb = buf.asFloatBuffer()
        for (y in 0 until LH) for (x in 0 until LW) fb.put(if (x < nw) r[y * nw + x] else 0f)
        buf.rewind()
        return buf to nw
    }

    /** Leaning left and right, thicker and thinner: same width, so time steps line up. */
    fun variants(img: Mat): List<Mat> {
        val h = img.rows(); val w = img.cols()
        val px = ByteArray(h * w); img.get(0, 0, px)
        val paper = Stats.percentileU8(px, 90.0).toInt().toDouble()
        val out = ArrayList<Mat>()
        for (sh in listOf(-0.15, 0.15)) {
            val m = Mat(2, 3, CvType.CV_32FC1)
            m.put(0, 0, floatArrayOf(1f, sh.toFloat(), (-sh * h / 2).toFloat(), 0f, 1f, 0f))
            val o = Mat()
            Imgproc.warpAffine(img, o, m, Size(w.toDouble(), h.toDouble()), Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT, Scalar(paper))
            m.release(); out += o
        }
        val k = Mat.ones(2, 2, CvType.CV_8UC1)
        out += Mat().also { Imgproc.erode(img, it, k) }   // dark ink grows: thicker strokes
        out += Mat().also { Imgproc.dilate(img, it, k) }  // thinner strokes
        k.release()
        return out
    }

    /** True for each column of the line that has ink (Otsu on a light blur), for checking spaces. */
    fun inkColumns(img: Mat): BooleanArray {
        val g = Mat(); Imgproc.GaussianBlur(img, g, Size(3.0, 3.0), 0.0)
        val b = Mat(); Imgproc.threshold(g, b, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        val h = b.rows(); val w = b.cols()
        val px = ByteArray(h * w); b.get(0, 0, px)
        g.release(); b.release()
        return BooleanArray(w) { x -> (0 until h).any { y -> px[y * w + x].toInt() != 0 } }
    }
}
