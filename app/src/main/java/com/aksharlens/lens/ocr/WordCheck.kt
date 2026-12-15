package com.aksharlens.lens.ocr

/**
 * Bundled English word list (assets/dict/en_words.txt: the public-domain ENABLE list,
 * lower case a–z, sorted). Kept as one string plus offsets so 170k words cost ~2.5 MB, not
 * one object each. Pure Kotlin.
 */
class EnglishWords private constructor(private val blob: String, private val starts: IntArray) {
    val size: Int get() = starts.size

    /** Exact lookup of a lower-case a–z word. */
    fun contains(word: String): Boolean {
        var lo = 0
        var hi = starts.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = compareAt(mid, word)
            when {
                c < 0 -> lo = mid + 1
                c > 0 -> hi = mid - 1
                else -> return true
            }
        }
        return false
    }

    private fun compareAt(i: Int, w: String): Int {
        val s = starts[i]
        val e = if (i + 1 < starts.size) starts[i + 1] - 1 else blob.length
        val n = minOf(e - s, w.length)
        for (k in 0 until n) {
            val d = blob[s + k] - w[k]
            if (d != 0) return d
        }
        return (e - s) - w.length
    }

    companion object {
        /** [text]: one word per line, sorted (byte order). Blank lines are skipped. */
        fun parse(text: String): EnglishWords {
            val words = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val sb = StringBuilder(text.length)
            val starts = IntArray(words.size)
            words.forEachIndexed { i, w ->
                if (i > 0) sb.append('\n')
                starts[i] = sb.length
                sb.append(w)
            }
            return EnglishWords(sb.toString(), starts)
        }

        fun of(vararg words: String) = parse(words.sorted().joinToString("\n"))
    }
}

/**
 * Is this OCR text a whole word a child could be pointing at, or a fragment / misread?
 * Phone test 2026-12-15: a finger on "PERSONAL" produced the card "e • tect" (a cut-off
 * piece of another word). Fragments like that are never spoken.
 */
object WordCheck {
    private val SHORT_WORDS = setOf("a", "i")

    /** Strips punctuation and quotes from both ends ("hydrated," -> "hydrated"). */
    fun clean(text: String): String {
        var s = 0
        var e = text.length
        while (s < e && !isWordChar(text[s])) s++
        while (e > s && !isWordChar(text[e - 1])) e--
        return text.substring(s, e)
    }

    private fun isWordChar(c: Char) = c.isLetter() || isMark(c)

    private fun isMark(c: Char): Boolean {
        val t = Character.getType(c)
        return t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun isDevanagari(c: Char) = c in 'ऀ'..'ॿ'

    /** [dict] null = list not loaded yet: fall back to shape rules only. */
    fun isWord(raw: String, dict: EnglishWords?): Boolean {
        val w = clean(raw)
        if (w.isEmpty()) return false
        if (w.any { it.isDigit() }) return false
        if (w.any { isDevanagari(it) }) {
            // A Hindi piece cut off at the left starts with a matra or virama.
            if (isMark(w[0]) || w[0] == '्') return false
            return w.all { isDevanagari(it) || it == '‍' || it == '‌' }
        }
        if (!w.all { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' || it == '-' || it == '’' }) return false
        val lower = w.lowercase()
        if (lower.length == 1) return lower in SHORT_WORDS
        // don't, isn't, Ravi's, well-known: every part must be a word.
        val parts = lower.replace('’', '\'').split('-').filter { it.isNotEmpty() }.map { p ->
            val apo = p.indexOf('\'')
            if (apo <= 0) listOf(p) else p.substring(0, apo).let { listOf(it, it.dropLast(1)) }
        }
        if (parts.isEmpty()) return false
        fun known(p: String) = (p.length == 1 && p in SHORT_WORDS) || (p.length > 1 && dict?.contains(p) == true)
        if (dict == null) return parts.all { alts -> alts[0].any { it in "aeiouy" } || alts[0] in SHORT_WORDS }
        if (parts.all { alts -> alts.any { known(it) } }) return true
        // Names are not in the list: "Ravi", "Delhi" (Title case, 3+ letters, has a vowel).
        val name = w.length >= 3 && w[0].isUpperCase() && w.drop(1).all { it.isLowerCase() || it == '\'' || it == '’' }
        return name && lower.any { it in "aeiouy" }
    }
}
