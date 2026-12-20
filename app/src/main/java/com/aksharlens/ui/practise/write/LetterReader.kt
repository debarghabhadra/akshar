package com.aksharlens.ui.practise.write

import android.content.Context
import com.aksharlens.core.debug.DevLog
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The trained letter readers for English Write what you hear (ml/letter-reader). Two models
 * vote: one looks at the box as a picture ([LetterRaster]), the other at the finger's path as
 * points ([LetterPoints]). Both are bundled in assets and run on the phone; nothing is sent.
 */
class LetterReader(picture: ByteBuffer, path: ByteBuffer) : Closeable {
    private val pic = Interpreter(picture, Interpreter.Options().setNumThreads(2))
    private val pth = Interpreter(path, Interpreter.Options().setNumThreads(2))
    private val classes = LetterDecision.CLASSES.size

    /** Probabilities over [LetterDecision.CLASSES] (a..z, not a letter), both readers averaged. */
    fun probabilities(strokes: List<List<Pt>>): FloatArray {
        val a = picture(strokes)
        val b = path(strokes)
        return FloatArray(classes) { PICTURE_WEIGHT * a[it] + (1 - PICTURE_WEIGHT) * b[it] }
    }

    /** The picture reader, drawn with three pen sizes and averaged (thin and thick fingers). */
    fun picture(strokes: List<List<Pt>>): FloatArray {
        val sum = FloatArray(classes)
        for (r in RADII) {
            val img = LetterRaster.render(strokes, r)
            val buf = ByteBuffer.allocateDirect(4 * img.size).order(ByteOrder.nativeOrder())
            img.forEach { buf.putFloat(it) }
            buf.rewind()
            val out = Array(1) { FloatArray(classes) }
            pic.run(buf, out)
            for (i in 0 until classes) sum[i] += out[0][i] / RADII.size
        }
        return sum
    }

    fun path(strokes: List<List<Pt>>): FloatArray {
        val f = LetterPoints.features(strokes)
        val buf = ByteBuffer.allocateDirect(4 * f.size).order(ByteOrder.nativeOrder())
        f.forEach { buf.putFloat(it) }
        buf.rewind()
        val out = Array(1) { FloatArray(classes) }
        pth.run(buf, out)
        return out[0]
    }

    fun read(strokes: List<List<Pt>>, expected: String?): Pair<HandwritingRecognizer.Result, FloatArray> {
        val p = probabilities(strokes)
        return LetterDecision.decide(p, expected) to p
    }

    override fun close() { pic.close(); pth.close() }

    companion object {
        const val PICTURE_ASSET = "letters/letter_picture.tflite"
        const val PATH_ASSET = "letters/letter_path.tflite"
        val RADII = floatArrayOf(1.4f, 1.7f, 2.1f)
        const val PICTURE_WEIGHT = 0.6f

        @Volatile private var shared: LetterReader? = null

        /** Loaded once; null when the models are missing (then the old matcher is used). */
        fun get(context: Context): LetterReader? {
            shared?.let { return it }
            return synchronized(this) {
                shared ?: runCatching {
                    LetterReader(load(context, PICTURE_ASSET), load(context, PATH_ASSET))
                }.onFailure { DevLog.w("ui", "letter reader not loaded: ${it.message}") }.getOrNull()?.also { shared = it }
            }
        }

        private fun load(context: Context, name: String): ByteBuffer {
            val bytes = context.assets.open(name).use { it.readBytes() }
            return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        }
    }
}
