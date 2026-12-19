package com.aksharlens.ui.practise.write

import com.aksharlens.data.progress.Lookalikes

/**
 * Turns the letter readers' probabilities for one box into what Ollie says (Write what you hear).
 * Pure, so the rules are tested on the JVM and tuned on real handwriting (ml/letter-reader).
 *
 * The child meant [expected]. Its letter counts unless the box clearly shows something else:
 *  - a classic swap (b/d, p/q, m/w, n/u) that is more likely than the meant letter;
 *  - another letter that is far more likely than the meant one;
 *  - a scribble, or nothing recognisable at all ("couldn't read").
 */
object LetterDecision {
    /** Class order of the models: a..z, then "not a letter". */
    val CLASSES: List<String> = ('a'..'z').map { it.toString() } + NOT_A_LETTER
    const val NOT_A_LETTER = "#"

    data class Rules(
        /** The meant letter counts when it has at least this probability... */
        val acceptMin: Float = 0.10f,
        /** ...unless another letter has this much more (ratio) and at least [otherMin]. */
        val otherRatio: Float = 6f,
        val otherMin: Float = 0.70f,
        /** A classic swap is reported when it beats the meant letter by this ratio. */
        val swapRatio: Float = 1.5f,
        /** "Not a letter" above this, and above every letter, means a scribble. */
        val scribbleMin: Float = 0.5f,
    )

    var rules = Rules()

    fun decide(p: FloatArray, expected: String?): HandwritingRecognizer.Result {
        val r = rules
        val order = CLASSES.indices.sortedByDescending { p[it] }
        val top = order[0]
        val topLetter = order.first { it < 26 }
        val second = order.first { it < 26 && it != topLetter }
        fun res(best: Int, other: Int, sure: Boolean, clear: Boolean = sure) =
            HandwritingRecognizer.Result(CLASSES[best], CLASSES[other], 1f - p[best], 1f - p[other], sure, clear)
        if (CLASSES[top] == NOT_A_LETTER && p[top] >= r.scribbleMin) return res(topLetter, second, sure = false)
        val e = CLASSES.indexOf(expected)
        if (e !in 0 until 26) return res(topLetter, second, sure = p[topLetter] >= 0.5f)
        if (topLetter == e) return res(e, second, sure = true, clear = p[e] >= 0.8f)
        val pe = p[e]; val pt = p[topLetter]
        val swap = Lookalikes.map[expected] == CLASSES[topLetter] || Lookalikes.map[CLASSES[topLetter]] == expected
        return when {
            swap && pt >= r.swapRatio * pe -> res(topLetter, e, sure = true, clear = false)
            pt >= r.otherMin && pt >= r.otherRatio * pe -> res(topLetter, e, sure = true, clear = false)
            pe >= r.acceptMin -> res(e, topLetter, sure = true, clear = false)
            // Something else is more likely but not clearly: Ollie isn't sure.
            else -> res(topLetter, e, sure = false)
        }
    }
}
