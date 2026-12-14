package com.aksharlens.language.akshara

import com.aksharlens.core.contracts.AksharaParts
import com.aksharlens.core.contracts.AksharaSplitter

/**
 * Rule-based Devanagari akshara splitter (TASKS B1).
 *
 * One akshara is either
 *  - C(+nukta) (+ halant C(+nukta))* (+ matra) (+ ं ँ ः …)   e.g. कि, क्ष, त्रि, स्कू, हिं
 *  - C(+nukta) (+ halant C)* + halant at the end of the word  e.g. त् in जगत्
 *  - an independent vowel (+ ं ँ ः)                         e.g. अ, ई, आँ
 *
 * Rules
 *  - Input is NFC-normalised, so ड़ (U+095C) and ड + ़ give the same result (decomposed form).
 *  - ZWJ / ZWNJ are dropped (they only change how a conjunct is drawn, not what is said).
 *  - Punctuation (। ॥ , . ? ! quotes), digits, spaces and Latin letters are dropped.
 *  - A stray matra with no consonant before it (OCR noise) becomes its own akshara with an
 *    empty consonant, so nothing the child sees is silently lost.
 *  - A halant followed by a consonant joins them into one conjunct; a halant that is not followed
 *    by a consonant (end of word) stays on the consonant: [AksharaParts.consonant] is then "त्".
 *
 * [AksharaParts.romanized] is filled by [HindiRomanizer], which needs the whole word for schwa deletion.
 */
class DevanagariAksharaSplitter : AksharaSplitter {

    override fun split(word: String): List<AksharaParts> {
        val chars = Devanagari.normalise(word).filter { Devanagari.isDevanagari(it) && !Devanagari.isJoiner(it) }
        val parts = mutableListOf<Raw>()
        var i = 0
        while (i < chars.length) {
            val c = chars[i]
            when {
                Devanagari.isConsonant(c) -> {
                    val cluster = StringBuilder()
                    var consonants = 0
                    i = readConsonant(chars, i, cluster)
                    consonants++
                    // halant + consonant => conjunct
                    while (i < chars.length && chars[i] == Devanagari.HALANT) {
                        if (i + 1 < chars.length && Devanagari.isConsonant(chars[i + 1])) {
                            cluster.append(Devanagari.HALANT)
                            i = readConsonant(chars, i + 1, cluster)
                            consonants++
                        } else {
                            cluster.append(Devanagari.HALANT) // visible final halant
                            i++
                            break
                        }
                    }
                    var matra: String? = null
                    if (i < chars.length && Devanagari.isMatra(chars[i]) && !cluster.endsWith(Devanagari.HALANT)) {
                        matra = chars[i].toString()
                        i++
                    }
                    val mods = mutableListOf<String>()
                    i = readModifiers(chars, i, mods)
                    parts += Raw(cluster.toString(), matra, null, mods, isConjunct = consonants > 1)
                }
                Devanagari.isIndependentVowel(c) -> {
                    i++
                    val mods = mutableListOf<String>()
                    i = readModifiers(chars, i, mods)
                    parts += Raw("", null, c.toString(), mods, isConjunct = false)
                }
                Devanagari.isMatra(c) -> {
                    // Stray matra (OCR noise): keep it visible as its own block.
                    i++
                    val mods = mutableListOf<String>()
                    i = readModifiers(chars, i, mods)
                    parts += Raw("", c.toString(), null, mods, isConjunct = false)
                }
                Devanagari.isModifier(c) -> {
                    // Modifier with nothing before it in this akshara: attach to the previous one.
                    val last = parts.lastOrNull()
                    if (last != null) parts[parts.lastIndex] = last.copy(modifiers = last.modifiers + c.toString())
                    i++
                }
                else -> i++ // danda, digits, avagraha, stray nukta/halant: not part of a readable akshara
            }
        }
        val romans = HindiRomanizer.romanize(parts.map { it.toRomanInput() })
        return parts.mapIndexed { idx, r ->
            AksharaParts(
                text = r.consonant + (r.independentVowel ?: "") + (r.matra ?: "") + r.modifiers.joinToString(""),
                consonant = r.consonant,
                matra = r.matra,
                independentVowel = r.independentVowel,
                modifiers = r.modifiers,
                isConjunct = r.isConjunct,
                hasLeftMatra = r.matra == Devanagari.LEFT_MATRA.toString() && r.consonant.isNotEmpty(),
                romanized = romans[idx],
            )
        }
    }

    /** Reads one consonant and an optional nukta; returns the next index. */
    private fun readConsonant(chars: String, start: Int, out: StringBuilder): Int {
        var i = start
        out.append(chars[i++])
        if (i < chars.length && chars[i] == Devanagari.NUKTA) out.append(chars[i++])
        return i
    }

    private fun readModifiers(chars: String, start: Int, out: MutableList<String>): Int {
        var i = start
        while (i < chars.length && Devanagari.isModifier(chars[i])) out += chars[i++].toString()
        return i
    }

    private data class Raw(
        val consonant: String,
        val matra: String?,
        val independentVowel: String?,
        val modifiers: List<String>,
        val isConjunct: Boolean,
    ) {
        fun toRomanInput() = HindiRomanizer.Input(consonant, matra, independentVowel, modifiers, isConjunct)
    }
}
