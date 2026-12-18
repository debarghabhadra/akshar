package com.aksharlens.ui.practise.write

import com.aksharlens.data.progress.WordCheck
import com.aksharlens.data.progress.WritingCheck

/**
 * Turns what the recogniser read in each box into one answer for the word (Write what you hear).
 *
 * A box Ollie could not read is never counted as the letter the child meant: a scribble used to
 * get that benefit of the doubt, so gibberish passed as right. Now the word is right only when
 * every letter was read as the meant one.
 */
object WriteReading {

    /**
     * [read] holds, per box, the letter read with confidence, or null when unclear. [written] says
     * which boxes have ink. Any unclear box makes the word [WordCheck.Status.UNREADABLE]: nothing is
     * learned about spelling from it, and the child is shown Ollie's word to try again.
     */
    fun check(word: String, units: List<String>, written: List<Boolean>, read: List<String?>): WordCheck {
        val joined = units.indices.joinToString("") { i ->
            when {
                written.getOrNull(i) != true -> ""
                else -> read.getOrNull(i) ?: "?"
            }
        }
        val unclear = units.indices.any { written.getOrNull(it) == true && read.getOrNull(it) == null }
        return if (unclear) WordCheck(word, joined, WordCheck.Status.UNREADABLE) else WritingCheck.check(word, joined)
    }

    /**
     * Hindi boxes that look like no writing of the meant akshara or its close variants (a
     * scribble, a blob) or were left empty. The recogniser cannot tell aksharas apart reliably,
     * so this only stops gibberish; the child still compares the rest with Ollie's word.
     */
    fun hindiUnclear(rec: HandwritingRecognizer, units: List<String>, boxes: List<List<List<Pt>>>): List<Int> =
        units.indices.filter { i ->
            val strokes = boxes.getOrNull(i).orEmpty()
            strokes.isEmpty() || rec.closest(strokes, WriteCandidates.forUnit(units[i], hindi = true)) > rec.config.maxScore
        }
}
