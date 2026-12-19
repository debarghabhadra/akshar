package com.aksharlens.ui.practise.write

import android.content.Context
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.progress.Lookalikes
import com.aksharlens.data.progress.MatraPairs
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer

/**
 * The trained Hindi akshara reader (ml/letter-reader): one picture model with two answers, the
 * base letter (vowel, consonant or क्ष/त्र/ज्ञ/श्र) and the matra on it. Bundled, on the phone.
 * Aksharas outside these (other conjuncts, halant, nasal marks) are not read: the child compares.
 */
object HindiAkshara {
    val VOWELS = listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ऋ", "ए", "ऐ", "ओ", "औ")
    val CONSONANTS = listOf(
        "क", "ख", "ग", "घ", "ङ", "च", "छ", "ज", "झ", "ञ", "ट", "ठ", "ड", "ढ", "ण", "त", "थ", "द", "ध", "न",
        "प", "फ", "ब", "भ", "म", "य", "र", "ल", "व", "श", "ष", "स", "ह", "क्ष", "त्र", "ज्ञ",
    )
    /** Model class order (ml/letter-reader/hindi_prep.py); the last base class is "not a letter". */
    val BASES: List<String> = (VOWELS + CONSONANTS + listOf("श्र", "ड़", "ढ़")).map { nfc(it) }
    val MATRAS = listOf("", "ा", "ि", "ी", "ु", "ू", "ृ", "े", "ै", "ो", "ौ")

    fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

    /** (base, matra index) for a unit the model knows, else null. */
    fun split(unit: String): Pair<Int, Int>? {
        val u = nfc(unit)
        BASES.indexOf(u).takeIf { it >= 0 }?.let { return it to 0 }
        for (m in MATRAS.indices.drop(1)) {
            if (u.endsWith(MATRAS[m])) {
                val b = BASES.indexOf(u.dropLast(MATRAS[m].length))
                if (b >= 0 && BASES[b] !in VOWELS) return b to m
            }
        }
        return null
    }

    fun text(base: Int, matra: Int): String = BASES[base] + MATRAS[matra]

    data class Rules(
        val acceptMin: Float = 0.10f,
        val otherRatio: Float = 6f,
        val otherMin: Float = 0.70f,
        val swapRatio: Float = 1.5f,
        val scribbleMin: Float = 0.5f,
    )

    var rules = Rules()

    /** Which of one answer (base or matra) the box shows: the meant one, another, or not sure (null). */
    private fun pick(p: FloatArray, meant: Int, n: Int, isSwap: (Int) -> Boolean): Int? {
        val r = rules
        val top = (0 until n).maxBy { p[it] }
        if (top == meant) return meant
        val pe = p[meant]; val pt = p[top]
        return when {
            isSwap(top) && pt >= r.swapRatio * pe -> top
            pt >= r.otherMin && pt >= r.otherRatio * pe -> top
            pe >= r.acceptMin -> meant
            else -> null
        }
    }

    /** What the box reads as, given the meant [unit]: the akshara text, or null when not sure. */
    fun decide(base: FloatArray, matra: FloatArray, unit: String): String? {
        val (b, m) = split(unit) ?: return null
        val notLetter = BASES.size
        if (base.size > notLetter && base[notLetter] >= rules.scribbleMin && base[notLetter] == base.max()) return null
        val bb = pick(base, b, BASES.size, { o -> Lookalikes.map[BASES[b]] == BASES[o] || Lookalikes.map[BASES[o]] == BASES[b] }) ?: return null
        val pair = MatraPairs.pairs.firstOrNull { (x, y) -> x == MATRAS[m] || y == MATRAS[m] }
        val mm = pick(matra, m, MATRAS.size, { o -> pair != null && (MATRAS[o] == pair.first || MATRAS[o] == pair.second) || o == 0 }) ?: return null
        val out = if (BASES[bb] in VOWELS) BASES[bb] else text(bb, mm)
        // The unit's own spelling when it is the meant akshara, so the screen compares like with like.
        return if (out == nfc(unit)) unit else out
    }
}

class HindiLetterReader(model: ByteBuffer) : Closeable {
    private val it = Interpreter(model, Interpreter.Options().setNumThreads(2))
    private val baseOut: Int
    private val matraOut: Int

    init {
        // Output order in a converted model is not guaranteed: tell them apart by size.
        val sizes = (0 until it.outputTensorCount).map { i -> it.getOutputTensor(i).shape().last() }
        matraOut = sizes.indexOf(HindiAkshara.MATRAS.size)
        baseOut = sizes.indices.first { it != matraOut }
    }

    /** Base and matra probabilities, averaged over three pen sizes. */
    fun probabilities(strokes: List<List<Pt>>): Pair<FloatArray, FloatArray> {
        val nb = it.getOutputTensor(baseOut).shape().last()
        val base = FloatArray(nb); val matra = FloatArray(HindiAkshara.MATRAS.size)
        for (r in LetterReader.RADII) {
            val img = LetterRaster.render(strokes, r)
            val buf = ByteBuffer.allocateDirect(4 * img.size).order(ByteOrder.nativeOrder())
            img.forEach { v -> buf.putFloat(v) }
            buf.rewind()
            val outs = HashMap<Int, Any>()
            val ob = Array(1) { FloatArray(nb) }; val om = Array(1) { FloatArray(matra.size) }
            outs[baseOut] = ob; outs[matraOut] = om
            it.runForMultipleInputsOutputs(arrayOf(buf), outs)
            for (i in base.indices) base[i] += ob[0][i] / LetterReader.RADII.size
            for (i in matra.indices) matra[i] += om[0][i] / LetterReader.RADII.size
        }
        return base to matra
    }

    override fun close() = it.close()

    companion object {
        const val ASSET = "letters/hindi_akshara.tflite"
        @Volatile private var shared: HindiLetterReader? = null

        fun get(context: Context): HindiLetterReader? {
            shared?.let { return it }
            return synchronized(this) {
                shared ?: runCatching {
                    val bytes = context.assets.open(ASSET).use { s -> s.readBytes() }
                    HindiLetterReader(ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { b -> b.rewind() })
                }.onFailure { e -> DevLog.w("ui", "Hindi letter reader not loaded: ${e.message}") }.getOrNull()?.also { r -> shared = r }
            }
        }
    }
}
