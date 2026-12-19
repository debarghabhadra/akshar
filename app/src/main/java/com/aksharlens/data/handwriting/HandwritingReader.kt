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
)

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
    /** Which page the last [read] kept ("as taken", "cleaned", "cleaned through shadows"), for Developer mode. */
    @Volatile var lastHow: String = ""
        private set

    /**
     * Reads every line of [page]; words in reading order. With [cleanPage], the page is also read
     * cropped to the paper, with flat light and level lines ([PagePrep.prepare], and
     * [PagePrep.prepare2] which follows the sheet through shadows), and the reading with the most
     * confident letters is kept.
     */
    fun read(page: Bitmap, guessMeant: Boolean = true, cleanPage: Boolean = true): List<HandwrittenWord> {
        val rgba = Mat(); Utils.bitmapToMat(page, rgba)
        val grey = Mat(); Imgproc.cvtColor(rgba, grey, Imgproc.COLOR_RGBA2GRAY)
        rgba.release()
        val t0 = System.currentTimeMillis()
        var words = readPage(grey)
        var how = "as taken"
        if (cleanPage) {
            // Two clean-ups: the first finds the paper with one brightness cut-off, the second
            // follows the sheet through shadows. Each reading is kept only if it beats the best so far.
            var best = PagePrep.score(words.map { it.second })
            val preps = listOf<Pair<String, (Mat) -> Mat>>("cleaned" to PagePrep::prepare, "cleaned through shadows" to PagePrep::prepare2)
            for ((name, prep) in preps) {
                runCatching {
                    val clean = prep(grey)
                    try { readPage(clean) } finally { clean.release() }
                }.onFailure { DevLog.w("data", "handwriting: page clean-up ($name) stopped (${it.message})") }
                    .getOrNull()?.let { cleaned ->
                        val sc = PagePrep.score(cleaned.map { it.second })
                        DevLog.i("data", "handwriting: $how scores $best, $name page $sc")
                        if (sc > best) { words = cleaned; how = name; best = sc }
                    }
            }
        }
        grey.release()
        val out = ArrayList<HandwrittenWord>()
        for ((n, w) in words) {
            val letters = LineAssembler.fixDigits(w.letters)
            if (letters.none { it.letter.isLetter() }) continue // numbers and marks: nothing to compare
            // only letters are compared, so the reader's punctuation is dropped here
            val keep = letters.filter { it.letter.isLetter() }
            val written = keep.joinToString("") { it.letter.toString() }
            val alts = if (guessMeant) guesser.guess(written) else emptyList()
            out += HandwrittenWord(written, keep.indices.filter { keep[it].reversed }, w.sure, alts, n)
        }
        lastHow = how
        DevLog.i("data", "handwriting: ${out.size} words ($how page) in ${System.currentTimeMillis() - t0} ms")
        return out
    }

    /** Every word on [grey] with its line number. */
    private fun readPage(grey: Mat): List<Pair<Int, ReadWord>> {
        val lines = LineFinder.find(grey)
        val out = ArrayList<Pair<Int, ReadWord>>()
        lines.forEachIndexed { n, line ->
            try {
                for (w in readLine(line.image, line.letterH)) out += n to w
            } finally {
                line.image.release()
            }
        }
        return out
    }

    fun readLine(img: Mat, letterH: Double?): List<ReadWord> {
        val p = main.read(img)
        val m = mirror.read(img)
        val pp = paddle?.read(img)
        return LineAssembler.assemble(p, m, pp, img.cols(), img.rows(), letterH, LinePrep.inkColumns(img)) {
            guesser.split(it, LineAssembler.SPLIT_PENALTY)
        }
    }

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
