package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang

/** A point in the letter's bounding box: (0,0) its top-left, (1,1) its bottom-right. */
data class GuidePoint(val x: Float, val y: Float)

/** One stroke of the stroke-order guide: drawn as a dashed arrow, numbered at its first point. */
data class StrokeGuide(val points: List<GuidePoint>) {
    val start: GuidePoint get() = points.first()
}

/**
 * One Letter Trace card: the child traces [letter]. [lookalike] is set only for letters that
 * children commonly mix up; it is then shown muted beside the letter (design: "b vs d").
 * [sound] is what the speaker says. [strokes] is empty when we have no stroke-order guide.
 */
data class TraceCard(
    val letter: String,
    val lookalike: String?,
    val lang: Lang,
    val sound: String,
    val strokes: List<StrokeGuide>,
)

/** The letter sets a child can pick. Letter Trace is English only for now (Prabhat, 2026-12-15). */
enum class TraceSet(val label: String) {
    MIXED_UP("Mix-ups"),
    ENGLISH("a – z"),
}

/**
 * Every English letter, with a side-by-side look-alike only for the pairs most often confused:
 * b/d and p/q are the most common reversals; m/w and n/u are the usual upside-down ones
 * (Understood.org, "FAQs about reversing letters"). Strokes come from [TracePaths].
 */
object TraceCards {
    /** Look-alike pairs, both ways round (English only here). */
    val lookalikes: Map<String, String> =
        com.aksharlens.data.progress.Lookalikes.map.filterKeys { it.length == 1 && it[0] in 'a'..'z' }

    private val englishLetters = com.aksharlens.data.progress.Curriculum.englishLetters

    private fun card(letter: String, lang: Lang) =
        TraceCard(letter, lookalikes[letter], lang, letter, TracePaths.forLetter(letter))

    val english: List<TraceCard> = englishLetters.map { card(it, Lang.ENGLISH) }

    private val mixOrder = listOf("b", "d", "p", "q", "m", "w", "n", "u")

    /** Only the mixed-up letters, each pair next to each other (b, d, p, q, …). */
    val mixedUp: List<TraceCard> = mixOrder.mapNotNull { l -> english.firstOrNull { it.letter == l } }

    fun forSet(set: TraceSet): List<TraceCard> = when (set) {
        TraceSet.MIXED_UP -> mixedUp
        TraceSet.ENGLISH -> english
    }

    /** The card for any letter (used by lessons). */
    fun forLetter(letter: String, lang: Lang): TraceCard = english.firstOrNull { it.letter == letter } ?: card(letter, lang)

    /** The default set. */
    val all: List<TraceCard> get() = mixedUp
}
