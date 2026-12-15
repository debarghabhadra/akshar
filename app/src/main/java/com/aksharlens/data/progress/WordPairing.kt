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
        // A pair that shares almost nothing is not a real pairing: leave the meant word for the grown-up.
        return out.reversed().map { (m, w) -> if (m.isNotEmpty() && w.isNotEmpty() && !(distance(m, w) <= 0.34f || (distance(m, w) <= 0.5f && startsAlike(m, w)))) "" to w else m to w }
    }

    /**
     * Closest known word for each written word, or null when nothing is close. A written word
     * that is already a real word is taken as meant ("he" stays "he"). A guess must start the
     * same way (or sound the same at the start: fone/phone, skol/school) and change at most half
     * its letters. [vocabulary] (the child's own words) is tried with everyday words.
     */
    fun guess(written: List<String>, vocabulary: Collection<String>): List<Pair<String?, String>> {
        val own = vocabulary.map(WritingCheck::normalise).filter { it.isNotEmpty() }.distinct()
        val ownSet = own.toSet()
        val vocab = own + CommonWords.withForms.filter { it !in ownSet }
        return written.map(WritingCheck::normalise).filter { it.isNotEmpty() }.map { w ->
            if (w in ownSet || CommonWords.knows(w)) return@map w to w
            val best = vocab.asSequence()
                .filter { it.length >= 2 && startsAlike(it, w) && edits(it, w) <= maxOf(1, it.length / 2) }
                .minWithOrNull(compareBy<String>({ distance(it, w) }, { if (it in ownSet) 0 else 1 }))
            best to w
        }
    }

    /** Same first letter, or a start that sounds the same (ph/f, c/k/s, wh/w, kn/n, wr/r, g/j). */
    fun startsAlike(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a[0] == b[0]) return true
        if (Lookalikes.map[a.take(1)] == b.take(1)) return true // b/d, घ/ध: the slip itself
        fun sound(x: String): Char = when {
            x.startsWith("ph") -> 'f'
            x.startsWith("wh") -> 'w'
            x.startsWith("kn") -> 'n'
            x.startsWith("wr") -> 'r'
            x[0] == 'c' && x.getOrNull(1) in setOf('e', 'i', 'y') -> 's'
            x[0] == 'c' || x[0] == 'q' -> 'k'
            x[0] == 'j' -> 'g'
            else -> x[0]
        }
        return sound(a) == sound(b)
    }

    /** 0 = same, 1 = nothing alike. */
    fun distance(a: String, b: String): Float = if (a.isEmpty() && b.isEmpty()) 0f else edits(a, b).toFloat() / maxOf(a.length, b.length)

    fun edits(a: String, b: String): Int = WritingCheck.align(a, b).count { it !is WritingCheck.Op.Keep }
}
