package com.aksharlens.language.readaloud

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudOutcome
import java.text.Normalizer

/**
 * Decides whether what the recogniser heard is the ONE expected word (TASKS B8). Pure Kotlin.
 *
 * Normalisation (both sides): NFC, lower case, ZWJ/ZWNJ removed, nukta removed (ड़ ≈ ड, ज़ ≈ ज),
 * chandrabindu ≈ anusvara (ँ ≈ ं), punctuation and । dropped.
 *
 * MATCHED   the word appears in any hypothesis (as a token, or the hypothesis with spaces removed).
 *           A very short word (under 3 letters: "a", "is", "घर") must be all that was said, so a
 *           sentence that happens to contain "a" or "is" does not count as reading it.
 * CLOSE     the nearest token starts with the same letter and is within a small edit distance:
 *           none for words under 5 letters (so "cap" is not "cat", "पर" is not "घर"), 1 for
 *           5 to 8 letters, 2 for longer words. Letters are Unicode chars, so a matra counts as one.
 * TRY_AGAIN anything else heard. NOTHING_HEARD when there is no text at all.
 * The UI says "Let's listen once more together" for everything but MATCHED; never "wrong".
 */
object ReadAloudMatcher {

    fun outcome(expected: String, hypotheses: List<String>, lang: Lang): ReadAloudOutcome {
        val want = normalise(expected, lang).replace(" ", "")
        val heard = hypotheses.map { normalise(it, lang) }.filter { it.isNotBlank() }
        if (heard.isEmpty()) return ReadAloudOutcome.NOTHING_HEARD
        if (want.isEmpty()) return ReadAloudOutcome.TRY_AGAIN

        val candidates = heard.flatMap { h -> h.split(' ').filter { it.isNotEmpty() } + h.replace(" ", "") }.distinct()
        if (want.length < SHORT) {
            // Only the word itself (said once or repeated), nothing else.
            val tokens = heard.flatMap { it.split(' ') }.filter { it.isNotEmpty() }
            val alone = tokens.all { it == want } || heard.all { it.replace(" ", "") == want }
            if (alone) return ReadAloudOutcome.MATCHED
            return ReadAloudOutcome.TRY_AGAIN
        }
        if (want in candidates) return ReadAloudOutcome.MATCHED

        val limit = closeLimit(want)
        val close = limit > 0 && candidates.any { it.firstOrNull() == want.first() && editDistance(want, it) <= limit }
        return if (close) ReadAloudOutcome.CLOSE else ReadAloudOutcome.TRY_AGAIN
    }

    /** Words shorter than this (in chars) must be said on their own to count. */
    const val SHORT = 3

    /** How many letters may differ for CLOSE. Short words must be read exactly. */
    fun closeLimit(word: String): Int = when {
        word.length < 5 -> 0
        word.length < 9 -> 1
        else -> 2
    }

    fun normalise(s: String, lang: Lang): String {
        var n = Normalizer.normalize(s, Normalizer.Form.NFC)
            .replace("\u200D", "")
            .replace("\u200C", "")
            .replace("\u093C", "") // nukta
            .replace('\u0901', '\u0902') // chandrabindu -> anusvara
        if (lang == Lang.ENGLISH) n = n.lowercase()
        return n.map { c -> if (c.isLetterOrDigit() || c in '\u0900'..'\u0963' || c == '\'') c else ' ' }
            .joinToString("")
            .replace("'", "")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    /** Levenshtein distance on UTF-16 chars (fine for Devanagari, which is all in the BMP). */
    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
}
