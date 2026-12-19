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

    /**
     * Reads every line of [page]; words in reading order. With [cleanPage], the page is also read
     * cropped to the paper, with flat light and level lines ([PagePrep]), and the reading with more
     * confident letters is kept, so a photo the reader already read well is never made worse.
     */
    fun read(page: Bitmap, guessMeant: Boolean = true, cleanPage: Boolean = true): List<HandwrittenWord> {
        val rgba = Mat(); Utils.bitmapToMat(page, rgba)
        val grey = Mat(); Imgproc.cvtColor(rgba, grey, Imgproc.COLOR_RGBA2GRAY)
        rgba.release()
        val t0 = System.currentTimeMillis()
        var words = readPage(grey)
        var how = "as taken"
        if (cleanPage) {
            runCatching {
                val clean = PagePrep.prepare(grey)
                try { readPage(clean) } finally { clean.release() }
            }.onFailure { DevLog.w("data", "handwriting: page clean-up stopped (${it.message})") }
                .getOrNull()?.let { cleaned ->
                    val a = PagePrep.score(words.map { it.second }); val b = PagePrep.score(cleaned.map { it.second })
                    DevLog.i("data", "handwriting: photo as taken scores $a, cleaned page $b")
                    if (b > a) { words = cleaned; how = "cleaned" }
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
        DevLog.i("data", "handwriting: ${out.size} words ($how page) in ${System.currentTimeMillis() - t0} ms")
        return out
    }

    /**
     * Every word on [grey] with its line number. Lines that are shadows, paper edges or stray
     * marks rather than writing are dropped ([NoiseGate]), so they never come back as words.
     */
    private fun readPage(grey: Mat): List<Pair<Int, ReadWord>> {
        val lines = LineFinder.find(grey)
        val read = ArrayList<NoiseGate.Line>()
        for (line in lines) {
            try {
                val (ink, paper) = inkAndPaper(line.image)
                read += NoiseGate.Line(ink, paper, readLine(line.image, line.letterH))
            } finally {
                line.image.release()
            }
        }
        val kept = NoiseGate.filter(read)
        val dropped = read.sumOf { it.words.size } - kept.sumOf { it.size }
        if (dropped > 0) DevLog.i("data", "handwriting: $dropped marks that are not writing left out")
        val out = ArrayList<Pair<Int, ReadWord>>()
        kept.forEachIndexed { n, words -> for (w in words) out += n to w }
        return out
    }

    private fun inkAndPaper(img: Mat): Pair<Double, Double> {
        val b = Mat()
        Imgproc.GaussianBlur(img, b, org.opencv.core.Size(3.0, 3.0), 0.0)
        val px = ByteArray(b.rows() * b.cols()); b.get(0, 0, px); b.release()
        return NoiseGate.inkAndPaper(px)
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
