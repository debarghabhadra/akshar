package com.aksharlens.data.handwriting

import com.aksharlens.data.progress.WordPairing
import com.aksharlens.data.progress.WritingCheck

/**
 * The line model's letter probabilities for one written word: [probs] are the whole line's
 * (T × classes, blank = 0), [t0] until [t1] the time steps the word covers.
 */
class WordEvidence(val probs: Array<FloatArray>, val t0: Int, val t1: Int)

/** CTC scoring: how likely the line model finds a spelling on a stretch of a line. Pure Kotlin. */
object CtcScore {
    private val INDEX: Map<Char, Int> = LineAssembler.CHARSET.withIndex().associate { (i, c) -> c to i + 1 }

    /** log P(text | probs[t0 until t1]); -Infinity when the text can't fit or has a letter the model doesn't know. */
    fun logLik(probs: Array<FloatArray>, t0: Int, t1: Int, text: String): Double {
        val lab = IntArray(text.length) { INDEX[text[it]] ?: return Double.NEGATIVE_INFINITY }
        val ext = IntArray(2 * lab.size + 1) { if (it % 2 == 1) lab[it / 2] else 0 }
        val s = ext.size
        val a0 = maxOf(0, t0); val a1 = minOf(probs.size, t1)
        if (a1 <= a0) return Double.NEGATIVE_INFINITY
        fun lp(t: Int, k: Int) = Math.log(probs[t][ext[k]] + 1e-9)
        var a = DoubleArray(s) { Double.NEGATIVE_INFINITY }
        a[0] = lp(a0, 0)
        if (s > 1) a[1] = lp(a0, 1)
        var b = DoubleArray(s)
        for (t in a0 + 1 until a1) {
            for (k in 0 until s) {
                var v = a[k]
                if (k >= 1) v = logAdd(v, a[k - 1])
                if (k >= 2 && ext[k] != 0 && ext[k] != ext[k - 2]) v = logAdd(v, a[k - 2])
                b[k] = if (v == Double.NEGATIVE_INFINITY) v else v + lp(t, k)
            }
            val tmp = a; a = b; b = tmp
        }
        return if (s > 1) logAdd(a[s - 1], a[s - 2]) else a[0]
    }

    private fun logAdd(x: Double, y: Double): Double = when {
        x == Double.NEGATIVE_INFINITY -> y
        y == Double.NEGATIVE_INFINITY -> x
        x > y -> x + Math.log1p(Math.exp(y - x))
        else -> y + Math.log1p(Math.exp(x - y))
    }
}

/**
 * When the app knows which word the child meant (they copied a page, or a grown-up read words
 * out), the photo doesn't need to be read from scratch: the reader only has to say which
 * spelling of that word the ink fits best. Candidates are the meant word, every one-letter
 * change of it (left out, doubled, added, changed, two letters swapped) and the free reading;
 * each change costs [EDIT_COST] in log-likelihood, so a spelling other than the meant one wins
 * only when the ink clearly shows it. Letters can then only be ones the child plausibly wrote,
 * never a made-up word.
 */
object KnownWordCheck {
    /**
     * Small on purpose: on a real page (18 Dec) a cost of 5 turned the child's "liek" into
     * "like" and "goeng" into "going", hiding exactly what the report must show. At 2 the
     * mistakes stay and only letters the ink can't decide lean towards the meant word.
     */
    const val EDIT_COST = 2.0
    /** The ink must fit the winning spelling better than any other candidate by this much (log-likelihood) to be sure. */
    const val SURE_MARGIN = 3.0

    /** [spelling] as the ink fits it best; [sure]: clearly better than any other spelling. */
    data class Checked(val spelling: String, val sure: Boolean)

    fun variants(meant: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        out[meant] = 0
        fun add(v: String) { if (v.isNotEmpty() && v !in out) out[v] = 1 }
        val az = 'a'..'z'
        for (i in meant.indices) {
            add(meant.removeRange(i, i + 1))
            add(meant.substring(0, i + 1) + meant.substring(i))
            for (c in az) if (c != meant[i]) add(meant.substring(0, i) + c + meant.substring(i + 1))
            if (i + 1 < meant.length && meant[i] != meant[i + 1]) add(meant.substring(0, i) + meant[i + 1] + meant[i] + meant.substring(i + 2))
        }
        for (i in 0..meant.length) for (c in az) add(meant.substring(0, i) + c + meant.substring(i))
        return out
    }

    fun check(ev: WordEvidence, meant: String, free: String): Checked {
        val m = WritingCheck.normalise(meant).filter { it in 'a'..'z' }
        if (m.isEmpty()) return Checked(free, false)
        val cands = variants(m).toMutableMap()
        val f = free.filter { it in 'a'..'z' }
        if (f.isNotEmpty() && f !in cands) cands[f] = WordPairing.edits(m, f)
        val raw = cands.mapValues { (v, _) -> CtcScore.logLik(ev.probs, ev.t0, ev.t1, v) }
        val best = cands.keys.maxByOrNull { raw.getValue(it) - EDIT_COST * cands.getValue(it) } ?: return Checked(free, false)
        val bestRaw = raw.getValue(best)
        if (bestRaw == Double.NEGATIVE_INFINITY) return Checked(free, false)
        // sure only when the ink itself, without the pull towards the meant word, clearly shows this spelling
        val rival = raw.filterKeys { it != best }.values.maxOrNull() ?: Double.NEGATIVE_INFINITY
        return Checked(best, bestRaw - rival >= SURE_MARGIN)
    }

    /**
     * Pairs the meant words with the words read, in order, using the checked spelling (not the
     * free reading) to judge how well each pair fits, so a misread letter doesn't break the
     * pairing. Returns, for each meant word, the index of its written word and the check, or
     * null when the child seems to have skipped it. Written words left over are dropped.
     */
    fun pair(meant: List<String>, read: List<String>, check: (Int, Int) -> Checked): List<Pair<Int, Checked>?> {
        val n = meant.size; val m = read.size
        val skip = 1f
        val memo = HashMap<Long, Checked>()
        fun ck(i: Int, j: Int) = memo.getOrPut(i.toLong() * 100_003 + j) { check(i, j) }
        fun cost(i: Int, j: Int): Float {
            val a = WritingCheck.normalise(meant[i]); val c = ck(i, j)
            val d = WordPairing.distance(a, c.spelling)
            return if (d > 0.5f) Float.POSITIVE_INFINITY else 2f * d
        }
        // only pairs near the diagonal are scored, so a long page stays quick
        val band = maxOf(6, Math.abs(n - m) + 6)
        val d = Array(n + 1) { FloatArray(m + 1) }
        for (i in 0..n) d[i][0] = i * skip
        for (j in 0..m) d[0][j] = j * skip
        for (i in 1..n) for (j in 1..m) {
            val pairC = if (Math.abs(i * m / maxOf(1, n) - j) > band) Float.POSITIVE_INFINITY else cost(i - 1, j - 1)
            d[i][j] = minOf(d[i - 1][j] + skip, d[i][j - 1] + skip, d[i - 1][j - 1] + pairC)
        }
        val out = arrayOfNulls<Pair<Int, Checked>>(n)
        var i = n; var j = m
        while (i > 0 && j > 0) {
            val inBand = Math.abs(i * m / maxOf(1, n) - j) <= band
            when {
                inBand && d[i][j] == d[i - 1][j - 1] + cost(i - 1, j - 1) -> { out[i - 1] = (j - 1) to ck(i - 1, j - 1); i--; j-- }
                d[i][j] == d[i - 1][j] + skip -> i--
                else -> j--
            }
        }
        return out.toList()
    }
}
