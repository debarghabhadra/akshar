package com.aksharlens.language.akshara

/**
 * Simple, child-friendly romanisation for the phonetic line under the blocks (TASKS B2).
 * Not ISO 15919: plain ASCII a child's parent can read aloud, e.g. किताब -> ki • taa • b.
 *
 * Schwa deletion (the inherent "a" that Hindi does not say):
 *  1. The last akshara loses its "a" (घर -> gha • r), unless it is the only akshara (न -> na)
 *     or a conjunct (पत्र -> pa • tra, मित्र -> mi • tra).
 *  2. Then, right to left, a middle akshara loses its "a" in the pattern  V C[a] C V :
 *     it is a single consonant with no matra, the akshara before it still has a vowel, and the
 *     akshara after it has a vowel and is not a conjunct. लड़की -> la • r • kii, अपना -> a • p • naa.
 *     Conjunct aksharas keep their "a" (धन्यवाद -> dha • nya • vaa • d).
 */
object HindiRomanizer {

    data class Input(
        val consonant: String,
        val matra: String?,
        val independentVowel: String?,
        val modifiers: List<String>,
        val isConjunct: Boolean,
    )

    fun romanize(parts: List<Input>): List<String> {
        // Which aksharas keep their inherent "a".
        val hasInherent = parts.map { it.consonant.isNotEmpty() && it.matra == null && !it.consonant.endsWith(HALANT) }
        val keepsA = hasInherent.toMutableList()
        val last = parts.lastIndex
        if (parts.size > 1 && hasInherent[last] && !parts[last].isConjunct) keepsA[last] = false
        for (i in last - 1 downTo 1) {
            if (!hasInherent[i] || parts[i].isConjunct || parts[i].modifiers.isNotEmpty()) continue
            val prevHasVowel = vowelOf(parts[i - 1], keepsA[i - 1]) != null
            val next = parts[i + 1]
            val nextHasVowel = vowelOf(next, keepsA[i + 1]) != null
            if (prevHasVowel && nextHasVowel && !next.isConjunct && next.consonant.isNotEmpty()) keepsA[i] = false
        }
        return parts.mapIndexed { i, p -> romanizeOne(p, keepsA[i]) }
    }

    fun romanizeOne(p: Input, keepA: Boolean): String {
        val sb = StringBuilder(consonantCluster(p.consonant))
        vowelOf(p, keepA)?.let { sb.append(it) }
        p.modifiers.forEach { sb.append(MODIFIERS[it] ?: "") }
        return sb.toString()
    }

    private fun vowelOf(p: Input, keepA: Boolean): String? = when {
        p.independentVowel != null -> INDEPENDENT[p.independentVowel] ?: "a"
        p.matra != null -> MATRAS[p.matra] ?: ""
        keepA -> "a"
        else -> null
    }

    /** Romanises a consonant cluster such as "क्ष", "त्र", "ज्ञ", "ड़" or "त्". */
    fun consonantCluster(cluster: String): String {
        if (cluster.isEmpty()) return ""
        SPECIAL_CLUSTERS[cluster.trimEnd(HALANT)]?.let { return it }
        val sb = StringBuilder()
        var i = 0
        while (i < cluster.length) {
            val c = cluster[i]
            if (c == HALANT) { i++; continue }
            if (i + 1 < cluster.length && cluster[i + 1] == NUKTA) {
                sb.append(NUKTA_CONSONANTS[c] ?: CONSONANTS[c] ?: "")
                i += 2
                continue
            }
            // क्ष / ज्ञ inside a longer cluster
            if (i + 2 < cluster.length && cluster[i + 1] == HALANT) {
                SPECIAL_CLUSTERS[cluster.substring(i, i + 3)]?.let { sb.append(it); i += 3; null }
                    ?: run { sb.append(CONSONANTS[c] ?: ""); i++ }
                continue
            }
            sb.append(CONSONANTS[c] ?: PRECOMPOSED_NUKTA[c] ?: "")
            i++
        }
        return sb.toString()
    }

    private const val HALANT = '\u094D'
    private const val NUKTA = '\u093C'

    private val SPECIAL_CLUSTERS = mapOf("क्ष" to "ksh", "ज्ञ" to "gy")

    private val CONSONANTS: Map<Char, String> = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )

    /** Consonant + nukta (decomposed). */
    private val NUKTA_CONSONANTS: Map<Char, String> = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "g", 'ज' to "z", 'ड' to "r", 'ढ' to "rh", 'फ' to "f", 'य' to "y",
    )

    /** In case a precomposed letter slips through without NFC. */
    private val PRECOMPOSED_NUKTA: Map<Char, String> = mapOf(
        '\u0958' to "q", '\u0959' to "kh", '\u095A' to "g", '\u095B' to "z",
        '\u095C' to "r", '\u095D' to "rh", '\u095E' to "f", '\u095F' to "y",
    )

    private val MATRAS: Map<String, String> = mapOf(
        "ा" to "aa", "ि" to "i", "ी" to "ii", "ु" to "u", "ू" to "uu", "ृ" to "ri", "ॄ" to "rii",
        "े" to "e", "ै" to "ai", "ो" to "o", "ौ" to "au", "ॅ" to "e", "ॉ" to "o", "ॆ" to "e", "ॊ" to "o",
    )

    private val INDEPENDENT: Map<String, String> = mapOf(
        "अ" to "a", "आ" to "aa", "इ" to "i", "ई" to "ii", "उ" to "u", "ऊ" to "uu", "ऋ" to "ri", "ॠ" to "rii",
        "ए" to "e", "ऐ" to "ai", "ओ" to "o", "औ" to "au", "ऍ" to "e", "ऑ" to "o", "ऎ" to "e", "ऒ" to "o", "ऌ" to "li",
    )

    private val MODIFIERS: Map<String, String> = mapOf("ं" to "n", "ँ" to "n", "ः" to "h", "ऀ" to "n")
}
