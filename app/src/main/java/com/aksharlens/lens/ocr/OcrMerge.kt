package com.aksharlens.lens.ocr

/**
 * Merges the two bundled ML Kit passes over the same page photo (DECISIONS 2026-12-15):
 * the Devanagari model reads Hindi lines well, the Latin model reads English lines better
 * (it keeps "b/d/p/q", capitals and apostrophes that the Devanagari model sometimes trips on).
 *
 *  - A Hindi (or mixed) line from the Devanagari pass is always kept.
 *  - An English line from the Devanagari pass is replaced by the Latin lines that sit on it.
 *  - A Latin line that sits on no Devanagari-pass line is added (text the first pass missed),
 *    unless it is not English (the Latin model turns Devanagari into junk letters).
 *
 * Pure Kotlin, unit tested without ML Kit.
 */
object OcrMerge {

    /** Is it worth running the Latin model? Only when the first pass found English lines. */
    fun hasEnglish(lines: List<OcrLine>): Boolean = lines.any { isEnglish(it) }

    fun merge(deva: List<OcrLine>, latin: List<OcrLine>): List<OcrLine> {
        val used = BooleanArray(latin.size)
        val out = ArrayList<OcrLine>(deva.size + latin.size)
        for (d in deva) {
            if (!isEnglish(d)) {
                // Latin lines on a Hindi line are junk: mark them used so they are not added.
                latin.forEachIndexed { i, l -> if (sameLine(d, l)) used[i] = true }
                out += d
                continue
            }
            val match = latin.indices.filter { !used[it] && sameLine(d, latin[it]) && isEnglish(latin[it]) }
            if (match.isEmpty()) {
                out += d
            } else {
                match.forEach { used[it] = true }
                out += match.map { latin[it] }
            }
        }
        latin.forEachIndexed { i, l ->
            if (!used[i] && isEnglish(l) && deva.none { sameLine(it, l) }) out += l
        }
        return out
    }

    /** Mostly Latin letters and no Devanagari letters. */
    fun isEnglish(line: OcrLine): Boolean {
        var lat = 0
        var dev = 0
        for (w in line.words) for (c in w.text) {
            when {
                c in 'A'..'Z' || c in 'a'..'z' -> lat++
                (c in 'ऀ'..'ॿ' && c !in '।'..'९') || c in '꣠'..'ꣿ' -> dev++
            }
        }
        return lat > 0 && dev == 0
    }

    /** Boxes overlap sideways and share at least half of the shorter line's height. */
    internal fun sameLine(a: OcrLine, b: OcrLine): Boolean {
        if (a.words.isEmpty() || b.words.isEmpty()) return false
        val at = a.words.minOf { it.top }
        val ab = a.words.maxOf { it.bottom }
        val bt = b.words.minOf { it.top }
        val bb = b.words.maxOf { it.bottom }
        val al = a.words.minOf { it.left }
        val ar = a.words.maxOf { it.right }
        val bl = b.words.minOf { it.left }
        val br = b.words.maxOf { it.right }
        if (minOf(ar, br) <= maxOf(al, bl)) return false
        val overlap = minOf(ab, bb) - maxOf(at, bt)
        val shorter = minOf(ab - at, bb - bt)
        return shorter > 0 && overlap * 2 >= shorter
    }
}
