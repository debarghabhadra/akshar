package com.aksharlens.data.handwriting

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.FloatBuffer

/**
 * Our CTC line model (TFLite, ml/handwriting-ocr/line_model.py): a line, grey, dark on light,
 * any width -> letter probabilities. The line is also read leaning left and right, thicker and
 * thinner, and the five readings averaged (test-time augmentation), as on the scored pages.
 */
class CtcLineModel(model: ByteBuffer) : Closeable {
    private val it = Interpreter(model, Interpreter.Options().setNumThreads(2))
    private val classes = it.getOutputTensor(0).shape()[2]
    private val steps = it.getOutputTensor(0).shape()[1]

    fun read(img: Mat, tta: Boolean = true): LineProbs {
        var (p, w) = probs(img)
        if (tta) {
            for (v in LinePrep.variants(img)) {
                val q = probs(v).first
                v.release()
                for (t in p.indices) for (c in p[t].indices) p[t][c] += q[t][c]
            }
            for (row in p) for (c in row.indices) row[c] /= 5f
        }
        return LineProbs(p, w)
    }

    /** Softmax over the model's classes, padded to the full charset (the main model has no mirror mark) and renormalised. */
    private fun probs(img: Mat): Pair<Array<FloatArray>, Int> {
        val (x, w) = LinePrep.prepLine(img)
        val out = Array(1) { Array(steps) { FloatArray(classes) } }
        it.run(x, out)
        val full = LineAssembler.CHARSET.size + 1
        val p = Array(steps) { t ->
            val row = out[0][t]
            var mx = Float.NEGATIVE_INFINITY
            for (v in row) if (v > mx) mx = v
            val e = FloatArray(full)
            var s = 0f
            for (c in row.indices) { e[c] = Math.exp((row[c] - mx).toDouble()).toFloat(); s += e[c] }
            for (c in row.indices) e[c] /= s
            var s2 = 0f
            for (v in e) s2 += v
            for (c in e.indices) e[c] /= s2
            e
        }
        return p to w
    }

    override fun close() = it.close()
}

/** PP-OCRv5 mobile English line recogniser (ONNX, Apache 2.0): the second opinion on each line. */
class PaddleLineModel(model: java.nio.ByteBuffer, dict: List<String>) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(model, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
    private val chars: List<String>

    init {
        val nOut = (session.outputInfo.values.first().info as ai.onnxruntime.TensorInfo).shape.last().toInt()
        var lines = dict
        if (lines.size + 2 > nOut && lines.isNotEmpty() && lines[0] == "") lines = lines.drop(1) // some copies start with an empty line
        chars = listOf("<blank>") + lines + listOf(" ")
    }

    /** Characters read, each with its confidence and x centre in line-image pixels. */
    fun read(img: Mat): List<ReadChar> {
        val h = img.rows(); val w = img.cols()
        // An empty crop would divide by zero; a very long one would allocate without limit.
        if (h <= 0 || w <= 0) return emptyList()
        val nw = Math.rint(w * 48.0 / h).toInt().coerceIn(16, 3200)
        val r = Mat()
        Imgproc.resize(img, r, Size(nw.toDouble(), 48.0))
        val px = ByteArray(nw * 48); r.get(0, 0, px); r.release()
        val buf = FloatBuffer.allocate(3 * 48 * nw)
        val plane = FloatArray(48 * nw) { ((px[it].toInt() and 0xFF) / 255f - 0.5f) / 0.5f }
        repeat(3) { buf.put(plane) }
        buf.rewind()
        val out = OnnxTensor.createTensor(env, buf, longArrayOf(1, 3, 48, nw.toLong())).use { x ->
            session.run(mapOf(session.inputNames.first() to x)).use { res ->
                @Suppress("UNCHECKED_CAST")
                (res[0].value as Array<Array<FloatArray>>)[0]
            }
        }
        val step = w.toDouble() / out.size
        val got = ArrayList<ReadChar>()
        var prev = 0
        for (t in out.indices) {
            val row = out[t]
            var best = 0
            for (i in row.indices) if (row[i] > row[best]) best = i
            if (best != prev && best != 0) {
                val s = chars.getOrNull(best).orEmpty()
                if (s.length == 1) got += ReadChar(s[0], row[best].toDouble(), (t + 0.5) * step)
            }
            prev = best
        }
        return got
    }

    override fun close() { session.close() }
}
