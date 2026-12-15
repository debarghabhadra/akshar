package com.aksharlens.data.progress

/**
 * Pairs the words read from a photo of the child's writing with the words they meant to write
 * (plan W3). Pure Kotlin, unit tested.
 *
 *  - [align]: the intended words are known (copied a page, or a grown-up typed what they read
 *    out). Word-level alignment, so a skipped or extra word doesn't shift every pair after it.
 *  - [guess]: free writing. Each written word is matched to the closest word the app knows; a word
 *    with nothing close is left for the grown-up to type.
 */
object WordPairing {

    /** (intended, written) pairs; a skipped intended word pairs with "". Extra written words are dropped. */
    fun align(intended: List<String>, written: List<String>): List<Pair<String, String>> {
        val a = intended.map(WritingCheck::normalise).filter { it.isNotEmpty() }
        val b = written.map(WritingCheck::normalise).filter { it.isNotEmpty() }
        val n = a.size
        val m = b.size
        val skip = 1f
        val d = Array(n + 1) { FloatArray(m + 1) }
        for (i in 0..n) d[i][0] = i * skip
        for (j in 0..m) d[0][j] = j * skip
        for (i in 1..n) for (j in 1..m) {
            d[i][j] = minOf(d[i - 1][j] + skip, d[i][j - 1] + skip, d[i - 1][j - 1] + 2f * distance(a[i - 1], b[j - 1]))
        }
        val out = ArrayList<Pair<String, String>>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && d[i][j] == d[i - 1][j - 1] + 2f * distance(a[i - 1], b[j - 1]) -> { out += a[i - 1] to b[j - 1]; i--; j-- }
                i > 0 && d[i][j] == d[i - 1][j] + skip -> { out += a[i - 1] to ""; i-- }
                else -> j--
            }
        }
        return out.reversed()
    }

    /** Closest known word for each written word, or null when nothing is close (at most half the letters changed). */
    fun guess(written: List<String>, vocabulary: Collection<String>): List<Pair<String?, String>> {
        val vocab = vocabulary.map(WritingCheck::normalise).filter { it.isNotEmpty() }.distinct()
        return written.map(WritingCheck::normalise).filter { it.isNotEmpty() }.map { w ->
            if (w in vocab) return@map w to w
            val best = vocab.minByOrNull { distance(it, w) }
            val ok = best != null && edits(best, w) <= maxOf(1, best.length / 2) && best.length >= 2
            (if (ok) best else null) to w
        }
    }

    /** 0 = same, 1 = nothing alike. */
    fun distance(a: String, b: String): Float = if (a.isEmpty() && b.isEmpty()) 0f else edits(a, b).toFloat() / maxOf(a.length, b.length)

    fun edits(a: String, b: String): Int = WritingCheck.align(a, b).count { it !is WritingCheck.Op.Keep }
}
