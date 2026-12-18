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
        // Unless it sits in a short run between words that do pair up (or between one and the end of
        // the page): then it is the word in that place, just written or read very differently.
        val pairs = out.reversed()
        val alike = pairs.map { (m, w) -> m.isNotEmpty() && w.isNotEmpty() && (distance(m, w) <= 0.34f || (distance(m, w) <= 0.5f && startsAlike(m, w))) }
        val anchored = anchoredRuns(pairs.map { (m, w) -> m.isNotEmpty() && w.isNotEmpty() }, alike)
        return pairs.mapIndexed { k, (m, w) -> if (m.isNotEmpty() && w.isNotEmpty() && !alike[k] && !anchored[k]) "" to w else m to w }
    }

    /** Longest run of unlike pairs kept in place between like pairs. */
    const val MAX_RUN = 2

    /**
     * True for an unlike pair ([paired] but not [alike]) in a run of at most [MAX_RUN] such pairs
     * with like pairs on both sides, or on one side and the start or end of the page, and only when
     * at least half of all pairs are alike (otherwise the words are too far off to trust places).
     */
    fun anchoredRuns(paired: List<Boolean>, alike: List<Boolean>): List<Boolean> {
        val n = paired.size
        val out = BooleanArray(n)
        if (alike.count { it } * 2 < paired.count { it }) return out.toList()
        var i = 0
        while (i < n) {
            if (!paired[i] || alike[i]) { i++; continue }
            var j = i
            while (j < n && paired[j] && !alike[j]) j++
            val before = if (i == 0) null else alike[i - 1]
            val after = if (j == n) null else alike[j]
            val ok = j - i <= MAX_RUN && before != false && after != false && (before == true || after == true)
            if (ok) for (k in i until j) out[k] = true
            i = j
        }
        return out.toList()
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
