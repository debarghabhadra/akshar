package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/** What kind of difference a written word shows against the word the child meant to write. */
enum class WritingPattern(val parentLabel: String) {
    LOOKALIKE("Look-alike letters swapped"),
    MATRA_SWAP("Short and long matras swapped"),
    MATRA_MISSING("Matra left out or added"),
    ORDER("Letters in a different order"),
    REVERSED("Word written back to front"),
    SOUNDS_LIKE("Spelt the way it sounds"),
    LETTER_MISSING("Letter left out"),
    LETTER_EXTRA("Extra letter"),
    OTHER("Other change"),
}

/** One pattern in one word. [key] names the letters involved ("b|d", "ि|ी", "ph|f"). */
data class PatternHit(val pattern: WritingPattern, val key: String)

data class WordCheck(
    val intended: String,
    val written: String,
    val status: Status,
    val hits: List<PatternHit> = emptyList(),
) {
    enum class Status { SAME, DIFFERENT, UNREADABLE }

    /** Parent-facing example, e.g. "gril for girl". */
    val example: String get() = "$written for $intended"
}

/**
 * Compares a written word with the intended word (plan "Check my writing", W1) and names the
 * patterns: look-alike swaps, matra swaps, letter order, back-to-front words, sounds-like spellings,
 * missing and extra letters. Works on characters, so in Hindi a matra is its own unit and a
 * dropped ि is one change. Pure Kotlin; never shown to the child.
 */
object WritingCheck {

    private val MATRAS: Set<Char> = setOf('ा', 'ि', 'ी', 'ु', 'ू', 'ृ', 'े', 'ै', 'ो', 'ौ', 'ं', 'ँ', 'ः')

    /** English spellings that sound alike, as (in the word, as written). */
    private val SOUND_SWAPS: List<Pair<String, String>> = listOf(
        "ph" to "f", "ck" to "k", "c" to "k", "c" to "s", "k" to "c", "s" to "c", "sch" to "sk", "ch" to "k",
        "ee" to "ea", "ea" to "ee", "oo" to "u", "ai" to "ay", "ay" to "ai", "igh" to "i", "wh" to "w",
        "x" to "ks", "qu" to "kw", "y" to "i", "ie" to "y", "ou" to "ow", "ow" to "ou", "ss" to "s", "ll" to "l",
    )

    private const val VOWELS = "aeiou"

    fun normalise(word: String): String =
        word.lowercase().filter { it.isLetter() || it in 'ऀ'..'ॿ' }.filterNot { it in '।'..'९' }

    fun check(intended: String, written: String): WordCheck {
        val a = normalise(intended)
        val b = normalise(written)
        if (b.isEmpty() || a.isEmpty()) return WordCheck(intended, written, WordCheck.Status.UNREADABLE)
        if (a == b) return WordCheck(intended, written, WordCheck.Status.SAME)
        if (a.length >= 3 && b == a.reversed()) {
            return WordCheck(intended, written, WordCheck.Status.DIFFERENT, listOf(PatternHit(WritingPattern.REVERSED, "reversed")))
        }
        soundsLike(a, b)?.let { return WordCheck(intended, written, WordCheck.Status.DIFFERENT, listOf(it)) }
        val ops = align(a, b)
        val changes = ops.count { it !is Op.Keep }
        if (changes > maxOf(1, a.length / 2)) return WordCheck(intended, written, WordCheck.Status.UNREADABLE)
        // Same letters, different order (more than one adjacent swap): jumbled.
        if (a.length >= 3 && a.toList().sorted() == b.toList().sorted() && ops.none { it is Op.Swap }) {
            return WordCheck(intended, written, WordCheck.Status.DIFFERENT, listOf(PatternHit(WritingPattern.ORDER, "order")))
        }
        val hits = ops.mapIndexedNotNull { i, op -> classify(op, a, ops, i) }.distinct()
        return WordCheck(intended, written, WordCheck.Status.DIFFERENT, hits)
    }

    /** Checks for a page or a dictation: every intended word with what was written for it. */
    fun checkAll(pairs: List<Pair<String, String>>): List<WordCheck> = pairs.map { (i, w) -> check(i, w) }

    private fun classify(op: Op, a: String, ops: List<Op>, index: Int): PatternHit? = when (op) {
        is Op.Keep -> null
        is Op.Swap -> PatternHit(WritingPattern.ORDER, "order")
        is Op.Sub -> {
            val x = op.from.toString()
            val y = op.to.toString()
            when {
                Lookalikes.map[x] == y -> PatternHit(WritingPattern.LOOKALIKE, Lookalikes.pairKey(x, y))
                op.from in MATRAS && op.to in MATRAS -> {
                    val pair = MatraPairs.pairs.firstOrNull { (p, q) -> (p == x && q == y) || (p == y && q == x) }
                    if (pair != null) PatternHit(WritingPattern.MATRA_SWAP, MatraPairs.key(pair))
                    else PatternHit(WritingPattern.MATRA_SWAP, "$x|$y")
                }
                else -> PatternHit(WritingPattern.OTHER, "$x|$y")
            }
        }
        is Op.Del -> when {
            op.ch in MATRAS -> PatternHit(WritingPattern.MATRA_MISSING, matraKey(op.ch))
            else -> PatternHit(WritingPattern.LETTER_MISSING, op.ch.toString())
        }
        is Op.Ins -> when {
            op.ch in MATRAS -> PatternHit(WritingPattern.MATRA_MISSING, matraKey(op.ch))
            else -> PatternHit(WritingPattern.LETTER_EXTRA, op.ch.toString())
        }
    }

    private fun matraKey(c: Char): String {
        val s = c.toString()
        return MatraPairs.pairs.firstOrNull { (p, q) -> p == s || q == s }?.let(MatraPairs::key) ?: s
    }

    private fun soundsLike(a: String, b: String): PatternHit? {
        if (a.any { it in 'ऀ'..'ॿ' }) return null
        for ((from, to) in SOUND_SWAPS) {
            var i = a.indexOf(from)
            while (i >= 0) {
                if (a.substring(0, i) + to + a.substring(i + from.length) == b) {
                    return PatternHit(WritingPattern.SOUNDS_LIKE, "$from|$to")
                }
                i = a.indexOf(from, i + 1)
            }
        }
        // Silent e at the end left out: "make" -> "mak".
        if (a.length > 3 && a.endsWith("e") && a[a.length - 2] !in VOWELS && a[a.length - 3] in VOWELS && a.dropLast(1) == b) return PatternHit(WritingPattern.SOUNDS_LIKE, "silent e")
        return null
    }

    sealed interface Op {
        data class Keep(val ch: Char) : Op
        data class Sub(val from: Char, val to: Char) : Op
        data class Del(val ch: Char) : Op      // in the intended word, not written
        data class Ins(val ch: Char) : Op      // written, not in the intended word
        data class Swap(val first: Char, val second: Char) : Op
    }

    /** Optimal string alignment (Damerau-Levenshtein with adjacent swaps), with the edit path. */
    fun align(a: String, b: String): List<Op> {
        val n = a.length
        val m = b.length
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j
        for (i in 1..n) for (j in 1..m) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] && a[i - 1] != a[i - 2]) v = minOf(v, d[i - 2][j - 2] + 1)
            d[i][j] = v
        }
        val out = ArrayList<Op>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && a[i - 1] == b[j - 1] && d[i][j] == d[i - 1][j - 1] -> { out += Op.Keep(a[i - 1]); i--; j-- }
                i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] && a[i - 1] != a[i - 2] && d[i][j] == d[i - 2][j - 2] + 1 -> {
                    out += Op.Swap(a[i - 2], a[i - 1]); i -= 2; j -= 2
                }
                i > 0 && j > 0 && d[i][j] == d[i - 1][j - 1] + 1 -> { out += Op.Sub(a[i - 1], b[j - 1]); i--; j-- }
                i > 0 && d[i][j] == d[i - 1][j] + 1 -> { out += Op.Del(a[i - 1]); i-- }
                else -> { out += Op.Ins(b[j - 1]); j-- }
            }
        }
        return out.reversed()
    }

    fun langOf(word: String): Lang = Lookalikes.langOf(word)
}
