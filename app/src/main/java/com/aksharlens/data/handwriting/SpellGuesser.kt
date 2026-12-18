package com.aksharlens.data.handwriting

/**
 * Guesses the word a child meant from the letters they wrote, for free writing where the app
 * doesn't know the text (port of ml/handwriting-ocr/spell_guess.py). It runs after the reader,
 * never inside it: the reader keeps the letters as written, and the guess only fills in the
 * "meant" side, shown to grown-ups as "Maybe meant", never as a fact.
 *
 * Noisy channel: edit costs learnt from real spelling mistakes (Birkbeck corpora, Holbrook
 * children's writing), a 50,000-word frequency list (wordfreq) and a sound key (metaphone).
 * Pure Kotlin.
 */
class SpellGuesser(
    private val costs: Map<String, Double>,
    private val weightFreq: Double,
    private val weightSound: Double,
    private val weightOwn: Double,
    lexicon: List<Entry>,
) {
    data class Entry(val word: String, val zipf: Double, val sound: String)

    private val freq = HashMap<String, Double>(lexicon.size * 2)
    private val sound = HashMap<String, String>(lexicon.size * 2)
    private val bySound = HashMap<String, MutableList<String>>()
    private val byLength = HashMap<Int, MutableList<String>>()

    init {
        for (e in lexicon) {
            freq[e.word] = e.zipf
            sound[e.word] = e.sound
            bySound.getOrPut(e.sound) { ArrayList() } += e.word
            byLength.getOrPut(e.word.length) { ArrayList() } += e.word
        }
    }

    private val bestCache = object : LinkedHashMap<String, Pair<Double, String?>>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Double, String?>>?) = size > 20_000
    }

    fun zipf(word: String): Double = freq[word] ?: 0.0

    /** Up to [k] likely meant words, best first. */
    fun guess(written: String, k: Int = 3): List<String> {
        val w = written.lowercase().filter { it.isLetter() }
        if (w.isEmpty()) return emptyList()
        val sc = scored(w, candidates(w, 4))
        if (sc.isEmpty()) return listOf(w)
        return rank(w, sc).take(k)
    }

    /** (edit cost from [w] to the word the guesser picks, that word). */
    fun bestScore(w: String): Pair<Double, String?> = synchronized(bestCache) { bestCache[w] } ?: run {
        val sc = scored(w, candidates(w, minOf(4, maxOf(1, w.length / 2))))
        val r = if (sc.isEmpty()) 99.0 to null else {
            val top = rank(w, sc)[0]
            sc.first { it.second == top }.first to top
        }
        synchronized(bestCache) { bestCache[w] = r }
        r
    }

    /**
     * Splits letters written with no spaces into the words most likely meant, allowing for
     * misspelt pieces ("thecotinthe" -> the / cot / in / the). Returns piece lengths; one piece
     * when one word explains the letters better than any split (each extra word costs [penalty]).
     */
    fun split(written: String, penalty: Double): List<Int> {
        val w = written.lowercase()
        val n = w.length
        val score = arrayOfNulls<Double>(n + 1)
        val parts = arrayOfNulls<List<Int>>(n + 1)
        score[0] = 0.0; parts[0] = emptyList()
        for (i in 1..n) {
            for (j in maxOf(0, i - 14) until i) {
                val sj = score[j] ?: continue
                val piece = w.substring(j, i)
                if (piece.length == 1 && piece != "a" && piece != "i") continue
                if (piece.length == 2 && zipf(piece) < 5.0) continue // only common 2-letter words
                val sc = sj + bestScore(piece).first + (if (j > 0) penalty else 0.0)
                val si = score[i]
                if (si == null || sc < si) { score[i] = sc; parts[i] = parts[j]!! + (i - j) }
            }
        }
        return parts[n] ?: listOf(n)
    }

    // ---- the noisy channel ------------------------------------------------------------------

    private fun sub(a: Char, b: Char) = if (a == b) 0.0 else costs["$a$b"] ?: 3.0
    private fun ins(b: Char) = costs["^$b"] ?: 3.0 // letter in the word, missing from what was written
    private fun dele(a: Char) = costs["$a^"] ?: 3.0 // letter written but not in the word
    private fun swap() = costs["~"] ?: 2.0

    /** Weighted edit cost from written [w] to candidate [c]; above [cap] it stops early. */
    fun align(w: String, c: String, cap: Double = 40.0): Double {
        val n = w.length
        val m = c.length
        val d = Array(n + 1) { DoubleArray(m + 1) }
        for (i in 1..n) d[i][0] = d[i - 1][0] + dele(w[i - 1])
        for (j in 1..m) d[0][j] = d[0][j - 1] + ins(c[j - 1])
        for (i in 1..n) {
            var lo = 1e9
            for (j in 1..m) {
                var best = d[i - 1][j - 1] + sub(w[i - 1], c[j - 1])
                var x = d[i - 1][j] + dele(w[i - 1])
                if (x < best) best = x
                x = d[i][j - 1] + ins(c[j - 1])
                if (x < best) best = x
                if (i > 1 && j > 1 && w[i - 1] == c[j - 2] && w[i - 2] == c[j - 1] && w[i - 1] != w[i - 2]) {
                    x = d[i - 2][j - 2] + swap()
                    if (x < best) best = x
                }
                d[i][j] = best
                if (best < lo) lo = best
            }
            if (lo > cap) return cap + 1
        }
        return d[n][m]
    }

    private fun candidates(w: String, k: Int): Set<String> {
        val out = LinkedHashSet<String>()
        for (len in maxOf(1, w.length - k)..(w.length + k)) {
            for (c in byLength[len].orEmpty()) if (levenshteinWithin(w, c, k)) out += c
        }
        bySound[Metaphone.of(w)]?.let { out += it }
        return out
    }

    private fun scored(w: String, cands: Set<String>): List<Pair<Double, String>> = cands.map { align(w, it, 40.0) to it }

    private fun rank(w: String, sc: List<Pair<Double, String>>): List<String> {
        val snd = Metaphone.of(w)
        return sc.map { (d, c) ->
            val f = freq[c] ?: 0.0
            (d - weightFreq * f - (if (sound[c] == snd) weightSound else 0.0) - (if (c == w && f >= 3) weightOwn else 0.0)) to c
        }.sortedWith(compareBy<Pair<Double, String>> { it.first }.thenBy { it.second }).map { it.second }
    }

    companion object {
        /** Plain Levenshtein distance between [a] and [b] is at most [k]. */
        fun levenshteinWithin(a: String, b: String, k: Int): Boolean {
            if (kotlin.math.abs(a.length - b.length) > k) return false
            var prev = IntArray(b.length + 1) { it }
            var cur = IntArray(b.length + 1)
            for (i in 1..a.length) {
                cur[0] = i
                var lo = cur[0]
                for (j in 1..b.length) {
                    val v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                    cur[j] = v
                    if (v < lo) lo = v
                }
                if (lo > k) return false
                val t = prev; prev = cur; cur = t
            }
            return prev[b.length] <= k
        }

        /** Reads the app's spell_costs.tsv and lexicon.tsv (written by ml/handwriting-ocr/export_app.py). */
        fun load(costsTsv: Sequence<String>, lexiconTsv: Sequence<String>): SpellGuesser {
            val costs = HashMap<String, Double>()
            val weights = HashMap<String, Double>()
            for (line in costsTsv) {
                if (line.isBlank() || line.startsWith("#")) continue
                val (k, v) = line.split('\t')
                if (k.startsWith("weight:")) weights[k.removePrefix("weight:")] = v.toDouble() else costs[k] = v.toDouble()
            }
            val lex = lexiconTsv.filter { it.isNotBlank() }.map { l ->
                val p = l.split('\t')
                Entry(p[0], p[1].toDouble(), p.getOrElse(2) { "" })
            }.toList()
            return SpellGuesser(costs, weights.getValue("freq"), weights.getValue("sound"), weights.getValue("own"), lex)
        }
    }
}
