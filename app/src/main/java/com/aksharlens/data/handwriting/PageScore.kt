package com.aksharlens.data.handwriting

/**
 * Developer mode scoring for Show Ollie my writing (grown-up and team use only, never shown to
 * a child). A test sheet has planned misspellings, so the truth is exact: each word is the
 * letters as written plus the word meant. Pure Kotlin, tested; the same scores as
 * ml/handwriting-ocr/score_pack.py.
 */
data class TestSheet(val number: Int, val lines: List<List<Pair<String, String>>>) {
    val words: List<Pair<String, String>> get() = lines.flatten()
}

object TestSheets {
    /** Parses assets/handwriting/test_sheets.txt ("## n" starts a sheet; "written | meant" per line; # comments). */
    fun parse(text: String): List<TestSheet> {
        val out = ArrayList<TestSheet>()
        var num = -1
        var lines = ArrayList<List<Pair<String, String>>>()
        fun flush() { if (num >= 0) out += TestSheet(num, lines) }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("## ")) { flush(); num = line.drop(3).trim().toInt(); lines = ArrayList(); continue }
            if (line.startsWith("#") || num < 0 || '|' !in line) continue
            val (w, m) = line.split('|').map { s -> s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() } }
            lines += pair(w, m)
        }
        flush()
        return out
    }

    /** Written words paired with meant words; a written word that runs two meant words together ("wantto") takes both. */
    private fun pair(w: List<String>, m: List<String>): List<Pair<String, String>> {
        if (w.size == m.size) return w.zip(m)
        val out = ArrayList<Pair<String, String>>(); var j = 0
        for (x in w) {
            if (j + 1 < m.size && x.length > m[j].length + 1 && (m[j] + m[j + 1]).lowercase().startsWith(x.lowercase())) {
                out += x to (m[j] + " " + m[j + 1]); j += 2
            } else { out += x to m.getOrElse(j) { "" }; j++ }
        }
        return out
    }
}

data class PageScore(
    val words: Int = 0, val wordsOk: Int = 0,
    val misspelt: Int = 0, val kept: Int = 0, val hidden: Int = 0,
    val correct: Int = 0, val correctOk: Int = 0,
    val sure: Int = 0, val sureOk: Int = 0,
    val chars: Int = 0, val charErrors: Int = 0,
) {
    operator fun plus(o: PageScore) = PageScore(
        words + o.words, wordsOk + o.wordsOk, misspelt + o.misspelt, kept + o.kept, hidden + o.hidden,
        correct + o.correct, correctOk + o.correctOk, sure + o.sure, sureOk + o.sureOk, chars + o.chars, charErrors + o.charErrors,
    )

    private fun pc(a: Int, b: Int) = if (b == 0) "-" else "${(100.0 * a / b).let { Math.round(it * 10) / 10.0 }}%"

    /** One line for the team: words read exactly, letter error, misspellings kept / hidden, correct words kept, sure words right. */
    fun summary(): String =
        "words ${pc(wordsOk, words)} ($wordsOk/$words) · letter error ${pc(charErrors, chars)} · " +
            "misspellings kept ${pc(kept, misspelt)}, hidden $hidden · correct words ${pc(correctOk, correct)} · sure right ${pc(sureOk, sure)}"

    companion object {
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

        /** Scores [read] (the reader's words in page order, with "sure") against [truth] (written, meant). */
        fun of(truth: List<Pair<String, String>>, read: List<Pair<String, Boolean>>): PageScore {
            val tw = truth.map { norm(it.first) }
            val rw = read.map { norm(it.first) }
            val match = alignWords(tw, rw)
            var s = PageScore(words = tw.size, sure = read.count { it.second })
            for ((i, p) in truth.withIndex()) {
                val w = tw[i]; val meant = norm(p.second)
                val j = match[i]; val got = j?.let { rw[it] }
                val ok = got == w
                s = s.copy(wordsOk = s.wordsOk + if (ok) 1 else 0)
                s = if (w != meant) s.copy(misspelt = s.misspelt + 1, kept = s.kept + if (ok) 1 else 0, hidden = s.hidden + if (got == meant) 1 else 0)
                else s.copy(correct = s.correct + 1, correctOk = s.correctOk + if (ok) 1 else 0)
                if (ok && j?.let { read[it].second } == true) s = s.copy(sureOk = s.sureOk + 1)
            }
            val a = tw.joinToString(""); val b = rw.joinToString("")
            return s.copy(chars = a.length, charErrors = distance(a.toList(), b.toList()))
        }

        /** For each truth word, the index of the read word it lines up with (same or changed), or null when missed. */
        fun <T> alignWords(a: List<T>, b: List<T>): Array<Int?> {
            val n = a.size; val m = b.size
            val d = Array(n + 1) { IntArray(m + 1) }
            for (i in 0..n) d[i][0] = i
            for (j in 0..m) d[0][j] = j
            for (i in 1..n) for (j in 1..m) d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            val out = arrayOfNulls<Int>(n)
            var i = n; var j = m
            while (i > 0 && j > 0) {
                when {
                    d[i][j] == d[i - 1][j - 1] + (if (a[i - 1] == b[j - 1]) 0 else 1) -> { out[i - 1] = j - 1; i--; j-- }
                    d[i][j] == d[i - 1][j] + 1 -> i--
                    else -> j--
                }
            }
            return out
        }

        fun <T> distance(a: List<T>, b: List<T>): Int {
            var prev = IntArray(b.size + 1) { it }
            for (i in 1..a.size) {
                val cur = IntArray(b.size + 1); cur[0] = i
                for (j in 1..b.size) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = cur
            }
            return prev[b.size]
        }
    }
}
