package com.aksharlens.ui.practise.write

import com.aksharlens.data.progress.Lookalikes
import com.aksharlens.data.progress.MatraPairs

/**
 * What a written box could be, besides the letter the child meant (plan W6). English: all 26
 * letters. Hindi: the intended akshara and its close variants only (look-alike consonant, short
 * vs long matra, matra left out), because comparing against all Hindi aksharas is unreliable.
 */
object WriteCandidates {
    private val MATRAS = setOf("ा", "ि", "ी", "ु", "ू", "ृ", "े", "ै", "ो", "ौ")

    fun forUnit(unit: String, hindi: Boolean): List<String> {
        if (!hindi) return ('a'..'z').map { it.toString() }
        val out = LinkedHashSet<String>()
        out += unit
        val first = unit.take(1)
        val rest = unit.drop(1)
        Lookalikes.map[first]?.let { out += it + rest }
        val matra = rest.firstOrNull { it.toString() in MATRAS }?.toString()
        if (matra != null) {
            val base = unit.replace(matra, "")
            if (base.isNotEmpty()) out += base
            MatraPairs.pairs.firstOrNull { (a, b) -> a == matra || b == matra }?.let { (a, b) ->
                out += unit.replace(matra, if (matra == a) b else a)
            }
        }
        return out.toList()
    }

    /** English letters of a word; Hindi aksharas come from the word decoder. */
    fun englishUnits(word: String): List<String> = word.lowercase().filter { it in 'a'..'z' }.map { it.toString() }
}
