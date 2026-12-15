package com.aksharlens.language.syllable

import com.aksharlens.core.contracts.EnglishSyllableSplitter

/**
 * English syllable splitter good enough for primary-school words (TASKS B3).
 *
 * Steps, on the lower-cased word (the original letters and case are kept in the output):
 *  1. Exception map for common irregular words (teacher, elephant, every …).
 *  2. Suffix -ing becomes its own syllable when the stem has a vowel (read·ing, play·ing).
 *     Suffixes -tion / -sion stay one syllable (sta·tion).
 *  3. Prefix re- / un- / pre- splits off when what follows starts with a consonant and still
 *     has a vowel (re·turn, un·til), but not in read, real, rest.
 *  4. Vowel groups: runs of a e i o u (y counts as a vowel unless it starts the word or
 *     comes before a vowel). Silent final e (cake), silent -ed except after t/d (jumped vs
 *     want·ed), silent -es after most consonants (cakes), and consonant + le (ta·ble, lit·tle).
 *  5. Split between vowel groups by the consonants in between:
 *     none → split (li·on), one → V·CV (ti·ger, o·pen), two → VC·CV (hap·py, gar·den),
 *     three or more → keep the longest valid onset on the right (chil·dren, but·ter·fly).
 *     Digraphs ch sh th ph wh count as one consonant; ck, ng and x stay on the left (chick·en).
 * A word with no vowel ("hmm", "Mr") is one syllable. Non-letters (apostrophes) ride along.
 */
class HeuristicEnglishSyllableSplitter : EnglishSyllableSplitter {

    override fun split(word: String): List<String> {
        val w = word.trim()
        if (w.isEmpty() || w.none { it.isLetter() }) return emptyList()
        val lower = w.lowercase()
        if (lower.length != w.length) return listOf(w) // odd Unicode case mapping: don't risk slicing
        val sizes = EXCEPTIONS[lower] ?: splitLower(lower)
        val out = mutableListOf<String>()
        var at = 0
        for (n in sizes) {
            out += w.substring(at, at + n)
            at += n
        }
        return out
    }

    /** Returns syllable lengths for a lower-case word. */
    private fun splitLower(s: String): List<Int> {
        // -ing
        if (s.length > 4 && s.endsWith("ing") && hasVowel(s.dropLast(3))) {
            return splitLower(s.dropLast(3)) + 3
        }
        // prefixes
        for (p in PREFIXES) {
            if (s.length > p.length + 2 && s.startsWith(p)) {
                val rest = s.substring(p.length)
                if (!isVowelAt(rest, 0) && countGroups(rest) >= 1 && rest !in NOT_PREFIXED_STEMS) {
                    return listOf(p.length) + splitLower(rest)
                }
            }
        }
        return splitCore(s)
    }

    private fun splitCore(s: String): List<Int> {
        val vowel = BooleanArray(s.length) { isVowelAt(s, it) }
        val n = s.length

        // Consonant + le at the end is its own syllable: ta·ble, lit·tle, ap·ple, can·dle.
        var leStart = -1
        if (n >= 4 && s.endsWith("le") && !vowel[n - 3] && (0 until n - 3).any { vowel[it] }) {
            vowel[n - 1] = false
            leStart = n - 3
        }
        // silent e / ed / es
        val groupsBefore = { end: Int -> (0 until end).any { vowel[it] } }
        if (leStart < 0) {
            if (n >= 3 && s.endsWith("e") && !vowel[n - 2] && groupsBefore(n - 2) && !s.endsWith("ee")) {
                vowel[n - 1] = false
            } else if (n >= 4 && s.endsWith("ed") && s[n - 3] !in "td" && !vowel[n - 3] && groupsBefore(n - 3)) {
                vowel[n - 2] = false
            } else if (n >= 4 && s.endsWith("es") && !vowel[n - 3] && groupsBefore(n - 3) &&
                s[n - 3] !in "sxzc" && !s.endsWith("ches") && !s.endsWith("shes") && !s.endsWith("ges")
            ) {
                vowel[n - 2] = false
            }
        }

        // vowel groups [start, end)
        val groups = mutableListOf<IntRange>()
        var i = 0
        val limit = if (leStart >= 0) leStart else n
        while (i < limit) {
            if (vowel[i]) {
                var st = i
                while (i < limit && vowel[i]) {
                    // hiatus inside a vowel run: li·on, vi·o·lin, In·di·a (but not -tion, -sion, -cious)
                    if (i > st && s.substring(i - 1, i + 1) in HIATUS && (i < 2 || s[i - 2] !in "tsc")) {
                        groups += st until i
                        st = i
                    }
                    i++
                }
                groups += st until i
            } else {
                i++
            }
        }
        if (groups.isEmpty()) return listOf(n)

        val cuts = mutableListOf<Int>()
        for (g in 0 until groups.size - 1) {
            val cStart = groups[g].last + 1
            val cEnd = groups[g + 1].first // consonants are s[cStart, cEnd)
            cuts += cutBetween(s, cStart, cEnd)
        }
        if (leStart >= 0) cuts += leStart

        val sizes = mutableListOf<Int>()
        var prev = 0
        for (c in cuts) {
            sizes += c - prev
            prev = c
        }
        sizes += n - prev
        return sizes.filter { it > 0 }
    }

    /** Where to cut in the consonant run s[from, to) between two vowel groups. */
    private fun cutBetween(s: String, from: Int, to: Int): Int {
        val units = consonantUnits(s, from, to)
        return when (units.size) {
            0 -> from // hiatus: li·on
            1 -> {
                val u = s.substring(units[0].first, units[0].last + 1)
                if (u in STAY_LEFT) to else from // chick·en, sing·er, tax·i  vs  ti·ger, o·pen
            }
            2 -> units[1].first // hap·py, gar·den, pic·nic
            else -> {
                // keep the longest valid onset (max 3 letters) on the right, at least one unit left
                var cut = units[1].first
                for (k in 1 until units.size) {
                    val onset = s.substring(units[k].first, to)
                    if (onset in ONSETS || (units.size - k == 1)) { cut = units[k].first; break }
                }
                cut
            }
        }
    }

    /** Splits a consonant run into units, keeping digraphs (ch, sh, th, ph, wh, ck, ng, qu) together. */
    private fun consonantUnits(s: String, from: Int, to: Int): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var i = from
        while (i < to) {
            if (i + 1 < to && s.substring(i, i + 2) in DIGRAPHS) {
                out += i..i + 1
                i += 2
            } else {
                out += i..i
                i++
            }
        }
        return out
    }

    private fun hasVowel(s: String) = s.indices.any { isVowelAt(s, it) }

    private fun countGroups(s: String): Int {
        var count = 0
        var inV = false
        for (i in s.indices) {
            val v = isVowelAt(s, i)
            if (v && !inV) count++
            inV = v
        }
        return count
    }

    private fun isVowelAt(s: String, i: Int): Boolean {
        val c = s[i]
        if (c in "aeiou") {
            // u after q is part of the consonant "qu"
            return !(c == 'u' && i > 0 && s[i - 1] == 'q')
        }
        if (c == 'y') return i > 0 && !(i + 1 < s.length && s[i + 1] in "aeiou")
        return false
    }

    private companion object {
        val PREFIXES = listOf("pre", "re", "un")
        val HIATUS = setOf("ia", "io", "iu", "eo")
        val NOT_PREFIXED_STEMS = setOf("cle", "ty", "der", "til", "tty") // uncle, unity, under, until stay whole/natural

        val DIGRAPHS = setOf("ch", "sh", "th", "ph", "wh", "ck", "ng", "qu", "gh")
        val STAY_LEFT = setOf("ck", "ng", "x", "gh", "y") // y between vowels: play·er, cray·on

        val ONSETS = setOf(
            "bl", "br", "cl", "cr", "dr", "fl", "fr", "gl", "gr", "pl", "pr", "sc", "sk", "sl", "sm",
            "sn", "sp", "st", "sw", "tr", "tw", "wr", "thr", "shr", "str", "spr", "spl", "scr", "squ",
            "chr", "phr",
        )

        /** Syllable lengths for irregular primary-school words. */
        val EXCEPTIONS: Map<String, List<Int>> = mapOf(
            "teacher" to listOf(5, 2),
            "hundred" to listOf(3, 4), // hun·dred (-ed here is not a past tense) // teach·er (agentive -er after a digraph)
            "elephant" to listOf(2, 1, 5), // el·e·phant (short e before one consonant)
            "every" to listOf(2, 1, 2), // ev·er·y
            "family" to listOf(3, 1, 2), // fam·i·ly
            "animal" to listOf(2, 1, 3), // an·i·mal
            "seven" to listOf(3, 2), // sev·en
            "river" to listOf(3, 2), // riv·er
            "lemon" to listOf(3, 2), // lem·on
            "people" to listOf(3, 3), // peo·ple
            "orange" to listOf(2, 4), // or·ange
            "little" to listOf(3, 3),
            "because" to listOf(2, 5), // be·cause
            "beautiful" to listOf(4, 2, 3), // beau·ti·ful
            "the" to listOf(3),
            "one" to listOf(3),
            "some" to listOf(4),
            "come" to listOf(4),
            "done" to listOf(4),
            "give" to listOf(4),
            "have" to listOf(4),
            "live" to listOf(4),
            "love" to listOf(4),
            "fire" to listOf(4),
            "hour" to listOf(4),
            "our" to listOf(3),
            "being" to listOf(2, 3),
            "seeing" to listOf(3, 3),
            "going" to listOf(2, 3),
            "doing" to listOf(2, 3),
        )
    }
}
