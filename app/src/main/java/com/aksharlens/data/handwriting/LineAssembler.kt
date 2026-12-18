package com.aksharlens.data.handwriting

import java.math.BigDecimal
import java.math.RoundingMode

/** One character read on a line: [x] is its centre in line-image pixels. */
data class ReadChar(val c: Char, val p: Double, val x: Double)

/** One letter of a word as written. [reversed]: the reader saw it written backwards. */
data class ReadLetter(val letter: Char, val p: Double, val x: Double, val reversed: Boolean = false)

/** One word read from a line, spelling kept exactly as written. [sure]: every letter read confidently. */
data class ReadWord(val literal: String, val letters: List<ReadLetter>, val conf: Double, val sure: Boolean, val x0: Int, val x1: Int)

/** Letter probabilities for a line from one CTC model: [probs] is T × classes (blank = 0), [width] the model input width used. */
class LineProbs(val probs: Array<FloatArray>, val width: Int)

/**
 * Turns what the models read on one line into words (port of read_line in
 * ml/handwriting-ocr/page_ctc.py, the reader scored on the real pages): CTC decoding, the
 * backwards-letter model's marks, the letter-by-letter vote with PP-OCRv5, spaces checked
 * against the paper, and run-together words split with the meant-word guesser. Pure Kotlin, so
 * tests check it against the Python reader's own outputs.
 */
object LineAssembler {
    /** Classes after the CTC blank; `*` marks "the letter before was written backwards". */
    val CHARSET: List<Char> = "abcdefghijklmnopqrstuvwxyz0123456789.,!?'- *".toList()
    const val MIRROR = '*'
    private val KNOWN = CHARSET.toSet()

    const val GAP_KEEP = 0.4
    const val SPACE_SURE = 0.85
    const val SURE_P = 0.9
    const val MIRROR_MIN = 0.5
    const val SUB_MARGIN = 0.0
    const val DROP_BELOW = 0.3
    const val INSERT_ABOVE = 0.8
    const val LEAD_COVER = 0.6
    const val LEAD_MARGIN = -0.1
    const val SPLIT_PENALTY = 16.0

    /** Greedy CTC decoding; x is mapped back to the line image ([imageWidth] pixels wide). */
    fun decode(lp: LineProbs, imageWidth: Int): List<ReadChar> {
        val t = minOf(lp.probs.size, Math.ceil(lp.width / 4.0).toInt() + 1)
        val scale = imageWidth.toDouble() / lp.width
        val out = ArrayList<ReadChar>()
        var prev = 0
        for (k in 0 until t) {
            val row = lp.probs[k]
            var sum = 0.0
            for (v in row) sum += v + 1e-9
            var best = 0
            for (i in row.indices) if (row[i] > row[best]) best = i
            val conf = (row[best] + 1e-9) / sum
            if (best != prev && best != 0) out += ReadChar(CHARSET[best - 1], conf, (k + 0.5) * 4 * scale)
            prev = best
        }
        return out
    }

    /**
     * [main], [mirror]: our line model and the backwards-letter model. [paddle]: PP-OCRv5's
     * characters on the same line (null when it is not loaded). [inkColumns]: true where a column
     * of the line image has ink. [letterH]: typical letter height on the page, or null for a
     * single line. [splitter] splits run-together words (null: never split).
     */
    fun assemble(
        main: LineProbs, mirror: LineProbs?, paddle: List<ReadChar>?,
        imageWidth: Int, imageHeight: Int, letterH: Double?, inkColumns: BooleanArray,
        splitter: ((String) -> List<Int>)?,
    ): List<ReadWord> {
        var chars: MutableList<ReadChar> = decode(main, imageWidth).toMutableList()
        if (mirror != null) {
            chars = chars.filter { it.c != MIRROR }.toMutableList()
            val mch = decode(mirror, imageWidth)
            for (k in mch.indices) {
                if (mch[k].c != MIRROR || k == 0) continue
                val (letter, pL, xL) = mch[k - 1]
                if (letter !in 'a'..'z') continue
                // The main model usually misreads a backwards letter (a backwards c looks like d),
                // so the mirror model's letter replaces it at that spot.
                if (chars.isEmpty()) continue
                var near = 0
                for (i in chars.indices) if (Math.abs(chars[i].x - xL) < Math.abs(chars[near].x - xL)) near = i
                if (Math.abs(chars[near].x - xL) < 0.6 * (letterH ?: (imageHeight * 0.5))) {
                    chars[near] = ReadChar(letter, pL, chars[near].x)
                    chars.add(near + 1, ReadChar(MIRROR, mch[k].p, chars[near].x + 1e-3))
                }
            }
        }
        if (paddle != null) {
            val pp = paddle.mapNotNull { r -> r.c.lowercaseChar().takeIf { it in KNOWN }?.let { ReadChar(it, r.p, r.x) } }
            chars = combine(chars, pp).toMutableList()
        }
        // cut at the spaces; remember how confident each space was
        val words = ArrayList<List<ReadChar>>()
        val spaces = ArrayList<Double>()
        var cur = ArrayList<ReadChar>()
        var lastSpace = 0.0
        for (c in chars + ReadChar(' ', 1.0, Double.NaN)) {
            if (c.c == ' ') {
                if (cur.isNotEmpty()) { words += cur; spaces += lastSpace }
                cur = ArrayList(); lastSpace = c.p
            } else cur += c
        }
        val lh = letterH ?: (imageHeight * 0.5)
        val out = ArrayList<ReadWord>()
        for (wc in fixSpaces(inkColumns, words, lh, spaces)) {
            val letters = ArrayList<ReadLetter>()
            for (c in wc) {
                if (c.c == MIRROR) { // the reader saw the letter before it written backwards
                    if (letters.isNotEmpty() && c.p >= MIRROR_MIN) letters[letters.size - 1] = letters.last().copy(reversed = true)
                    continue
                }
                letters += ReadLetter(c.c, round3(c.p), c.x)
            }
            if (letters.isEmpty()) continue
            for (part in split(letters, splitter)) out += word(part, imageWidth, lh)
        }
        return out
    }

    private fun split(letters: List<ReadLetter>, splitter: ((String) -> List<Int>)?): List<List<ReadLetter>> {
        val w = letters.joinToString("") { it.letter.toString() }
        if (splitter == null || w.length < 6 || !w.all { it in 'a'..'z' }) return listOf(letters)
        val out = ArrayList<List<ReadLetter>>()
        var i = 0
        for (n in splitter(w)) { out += letters.subList(i, i + n); i += n }
        return out
    }

    private fun word(letters: List<ReadLetter>, imageWidth: Int, lh: Double): ReadWord {
        val xs = letters.map { ((it.x - 0.3 * lh).toInt() + (it.x + 0.3 * lh).toInt()) / 2.0 }
        val x0 = maxOf(0, (xs.min() - 0.5 * lh).toInt())
        val x1 = minOf(imageWidth, (xs.max() + 0.5 * lh).toInt())
        val conf = letters.minOf { it.p }
        return ReadWord(letters.joinToString("") { it.letter.toString() }, letters, conf, conf >= SURE_P, x0, x1)
    }

    /**
     * Children space letters unevenly. A space the reader wrote is kept only when the paper
     * between the two words is empty for at least GAP_KEEP letter heights, or the space itself
     * was read with confidence.
     */
    fun fixSpaces(ink: BooleanArray, words: List<List<ReadChar>>, lh: Double, spaces: List<Double>): List<List<ReadChar>> {
        val keep = words.indices.filter { i -> words[i].any { it.c.isLetterOrDigit() } } // drop lone marks
        val ws = keep.map { words[it] }
        val sp = keep.map { spaces[it] }
        if (ws.size < 2) return ws
        val out = arrayListOf(ws[0])
        for (k in 1 until ws.size) {
            val w = ws[k]
            val a = out.last().last().x.toInt()
            val z = w[0].x.toInt()
            var run = 0; var best = 0
            for (col in maxOf(0, a) until minOf(ink.size, maxOf(a, z))) {
                run = if (ink[col]) 0 else run + 1
                if (run > best) best = run
            }
            if (best >= GAP_KEEP * lh || sp[k] >= SPACE_SURE) out += w else out[out.size - 1] = out.last() + w
        }
        return out
    }

    /**
     * Which reader leads on this line: the one more confident on average (PP-OCRv5 only when it
     * read at least LEAD_COVER of our letters; it sometimes stops early). The other one then
     * corrects the leader letter by letter. Our backwards-letter marks are always kept.
     */
    fun combine(ours: List<ReadChar>, paddle: List<ReadChar>): List<ReadChar> {
        val mo = ours.sumOf { it.p } / maxOf(1, ours.size)
        val mp = paddle.sumOf { it.p } / maxOf(1, paddle.size)
        if (paddle.isNotEmpty() && mp > mo + LEAD_MARGIN && paddle.size >= LEAD_COVER * ours.size) {
            val led = vote(paddle, ours.filter { it.c != MIRROR }).toMutableList()
            for (m in ours.filter { it.c == MIRROR }) {
                val k = led.indices.lastOrNull { led[it].x <= m.x } ?: continue
                led.add(k + 1, m)
            }
            return led
        }
        return vote(ours, paddle)
    }

    /** Letter-by-letter vote: where the readers differ keep the more confident letter, drop
     * unsure extra letters, add the other reader's letter only when it is very sure. */
    fun vote(ours: List<ReadChar>, paddle: List<ReadChar>): List<ReadChar> {
        val out = ArrayList<ReadChar>()
        for (op in align(ours.map { it.c }, paddle.map { it.c })) {
            val i = op.i; val j = op.j
            when (op.kind) {
                Kind.SAME -> out += ours[i]
                Kind.SUB -> out += if (paddle[j].p > ours[i].p + SUB_MARGIN) paddle[j] else ours[i]
                Kind.SWAP -> { out += ours[i]; out += ours[i + 1] }
                Kind.MISS -> if (ours[i].p >= DROP_BELOW || ours[i].c == MIRROR) out += ours[i]
                Kind.EXTRA -> if (paddle[j].p >= INSERT_ABOVE) out += paddle[j]
            }
        }
        return out
    }

    enum class Kind { SAME, SUB, SWAP, MISS, EXTRA }
    data class Op(val kind: Kind, val i: Int, val j: Int)

    /** Levenshtein with adjacent swaps, with the edit path (hwocr.align). */
    fun align(a: List<Char>, b: List<Char>): List<Op> {
        val n = a.size; val m = b.size
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j
        for (i in 1..n) for (j in 1..m) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] != b[j - 1]) 1 else 0)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] && a[i - 1] != a[i - 2]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        val ops = ArrayList<Op>()
        var i = n; var j = m
        while (i > 0 || j > 0) {
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] && a[i - 1] != a[i - 2] && d[i][j] == d[i - 2][j - 2] + 1) {
                ops += Op(Kind.SWAP, i - 2, j - 2); i -= 2; j -= 2
            } else if (i > 0 && j > 0 && d[i][j] == d[i - 1][j - 1] + if (a[i - 1] != b[j - 1]) 1 else 0) {
                ops += Op(if (a[i - 1] == b[j - 1]) Kind.SAME else Kind.SUB, i - 1, j - 1); i--; j--
            } else if (i > 0 && d[i][j] == d[i - 1][j] + 1) {
                ops += Op(Kind.MISS, i - 1, j); i--
            } else {
                ops += Op(Kind.EXTRA, i, j - 1); j--
            }
        }
        return ops.reversed()
    }

    private val digitAsLetter = mapOf('0' to 'o', '1' to 'l', '5' to 's')

    /**
     * A handwritten o, l or s inside a word is often read as 0, 1 or 5 ("z00"). In a word that
     * is mostly letters they are put back as letters, so they aren't dropped with the digits.
     * Real numbers ("10", "2024") are left alone.
     */
    fun fixDigits(letters: List<ReadLetter>): List<ReadLetter> {
        val latin = letters.count { it.letter in 'a'..'z' }
        val swappable = letters.count { it.letter in digitAsLetter }
        if (swappable == 0 || latin < 1 || swappable > latin + 1 || letters.size < 2) return letters
        return letters.map { l -> digitAsLetter[l.letter]?.let { l.copy(letter = it) } ?: l }
    }

    /** Python's round(p, 3) (exact value, ties to even), so "sure" matches the scored reader. */
    fun round3(p: Double): Double = BigDecimal(p).setScale(3, RoundingMode.HALF_EVEN).toDouble()
}
