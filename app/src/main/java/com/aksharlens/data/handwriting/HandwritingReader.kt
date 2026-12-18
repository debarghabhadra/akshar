package com.aksharlens.data.handwriting

import android.content.Context
import android.graphics.Bitmap
import com.aksharlens.core.debug.DevLog
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.Closeable
import java.io.FileInputStream
import java.nio.channels.FileChannel

/** One word on the page, as written, with what the child most likely meant. */
data class HandwrittenWord(
    val written: String,
    /** Indices in [written] of letters the reader saw written backwards. */
    val backwards: List<Int>,
    /** Every letter was read confidently. When false, a grown-up should check the word. */
    val sure: Boolean,
    /** Likely meant words, best first (empty when the guesser was not asked). */
    val maybeMeant: List<String>,
    val line: Int,
    /** The least confident letter's probability (0-1): very low means the reading is a guess. */
    val conf: Double = 1.0,
    /** What the line model saw for this word, so a known meant word can be checked against it. */
    val evidence: WordEvidence? = null,
    /** The word as it is on the page (only its own line's ink), for the grown-up to look at. Kept in memory only. */
    val image: Bitmap? = null,
) {
    /** Below this the reading is mostly a guess: the grown-up types the word from its picture. */
    val guess: Boolean get() = conf < GUESS_BELOW

    companion object {
        const val GUESS_BELOW = 0.5
    }
}

/**
 * On-phone English handwriting reader for a page a child wrote: finds the lines, reads each with
 * our CTC line model (5 readings averaged), our backwards-letter model and PP-OCRv5, votes
 * letter by letter, and keeps the child's spelling exactly as written. The same reader that was
 * scored on the real pages in ml/handwriting-ocr (README there). Everything runs offline; the
 * photo is never saved.
 */
class HandwritingReader private constructor(
    private val main: CtcLineModel,
    private val mirror: CtcLineModel,
    private val paddle: PaddleLineModel?,
    val guesser: SpellGuesser,
) : Closeable {

    /** Reads every line of [page]; words in reading order. */
    fun read(page: Bitmap, guessMeant: Boolean = true): List<HandwrittenWord> {
        val rgba = Mat(); Utils.bitmapToMat(page, rgba)
        val raw = Mat(); Imgproc.cvtColor(rgba, raw, Imgproc.COLOR_RGBA2GRAY)
        rgba.release()
        val t0 = System.currentTimeMillis()
        // a photo, not a scan: keep only the paper and even out shadows before looking for ink
        val grey = runCatching { PagePrep.clean(raw) }.onFailure { DevLog.w("data", "handwriting: page clean-up stopped: ${it.message}") }.getOrNull()
        if (grey != null) raw.release()
        val page = grey ?: raw
        val lines = LineFinder.find(page)
        page.release()
        val out = ArrayList<HandwrittenWord>()
        lines.forEachIndexed { n, line ->
            try {
                val (words, probs) = readLineWithProbs(line.image, line.letterH)
                for (w in words) {
                    if (w.literal.none { it.isLetter() }) continue // numbers and marks: nothing to compare
                    // only letters are compared, so the reader's punctuation is dropped here
                    val keep = w.letters.filter { it.letter.isLetter() }
                    val written = keep.joinToString("") { it.letter.toString() }
                    val conf = keep.minOfOrNull { it.p } ?: 0.0
                    val alts = if (guessMeant) guesser.guess(written) else emptyList()
                    out += HandwrittenWord(
                        written, keep.indices.filter { keep[it].reversed }, w.sure, alts, n,
                        conf = conf, evidence = evidence(probs, line.image.cols(), w), image = crop(line.image, w),
                    )
                }
            } finally {
                line.image.release()
            }
        }
        DevLog.i("data", "handwriting: ${lines.size} lines, ${out.size} words in ${System.currentTimeMillis() - t0} ms")
        return out
    }

    fun readLine(img: Mat, letterH: Double?): List<ReadWord> = readLineWithProbs(img, letterH).first

    private fun readLineWithProbs(img: Mat, letterH: Double?): Pair<List<ReadWord>, LineProbs> {
        val p = main.read(img)
        val m = mirror.read(img)
        val pp = paddle?.read(img)
        return LineAssembler.assemble(p, m, pp, img.cols(), img.rows(), letterH, LinePrep.inkColumns(img)) {
            guesser.split(it, LineAssembler.SPLIT_PENALTY)
        } to p
    }

    /** The time steps of [lp] that cover the word (as LineAssembler.decode maps steps to pixels). */
    private fun evidence(lp: LineProbs, imageWidth: Int, w: ReadWord): WordEvidence {
        val px = 4.0 * imageWidth / lp.width // pixels per time step
        val steps = minOf(lp.probs.size, Math.ceil(lp.width / 4.0).toInt() + 1)
        val t0 = maxOf(0, Math.floor(w.x0 / px).toInt())
        val t1 = minOf(steps, Math.ceil(w.x1 / px).toInt() + 1)
        return WordEvidence(lp.probs, t0, maxOf(t0 + 1, t1))
    }

    private fun crop(line: Mat, w: ReadWord): Bitmap? = runCatching {
        val x0 = w.x0.coerceIn(0, line.cols() - 1); val x1 = w.x1.coerceIn(x0 + 1, line.cols())
        val part = Mat(line, org.opencv.core.Rect(x0, 0, x1 - x0, line.rows()))
        val rgba = Mat(); Imgproc.cvtColor(part, rgba, Imgproc.COLOR_GRAY2RGBA)
        val bmp = Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rgba, bmp)
        rgba.release(); part.release()
        bmp
    }.getOrNull()

    override fun close() {
        main.close(); mirror.close(); paddle?.close()
    }

    companion object {
        private const val DIR = "handwriting"

        @Volatile private var opencvReady = false

        /** Loads the bundled models (a second or two; call off the main thread). Null if anything is missing. */
        fun open(context: Context): HandwritingReader? = runCatching {
            if (!opencvReady) {
                check(org.opencv.android.OpenCVLoader.initLocal()) { "OpenCV did not load" }
                opencvReady = true
            }
            val am = context.assets
            fun mapped(name: String) = am.openFd("$DIR/$name").use { fd ->
                FileInputStream(fd.fileDescriptor).channel.use { it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
            }
            fun lines(name: String) = am.open("$DIR/$name").bufferedReader().use { it.readLines() }
            val guesser = SpellGuesser.load(lines("spell_costs.tsv").asSequence(), lines("lexicon.tsv").asSequence())
            val paddle = runCatching {
                PaddleLineModel(am.open("$DIR/ppocr_en_rec.onnx").use { it.readBytes() }, lines("ppocr_en_dict.txt"))
            }.onFailure { DevLog.w("data", "handwriting: PP-OCR not loaded (${it.message}); our model reads alone") }.getOrNull()
            HandwritingReader(CtcLineModel(mapped("lines.tflite")), CtcLineModel(mapped("lines_mirror.tflite")), paddle, guesser)
        }.onFailure { DevLog.w("data", "handwriting reader not loaded: ${it.message}") }.getOrNull()
    }
}
