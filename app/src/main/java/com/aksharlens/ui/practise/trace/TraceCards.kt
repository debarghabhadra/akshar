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

/** The letter sets a child can pick. Labels are short so all four chips fit on a phone. */
enum class TraceSet(val label: String) {
    MIXED_UP("Mix-ups"),
    ENGLISH("a – z"),
    HINDI_VOWELS("अ – औ"),
    HINDI_CONSONANTS("क – ज्ञ"),
}

/**
 * Every letter, with side-by-side look-alikes only for the pairs most often confused.
 *
 * English: b/d and p/q are the most common reversals; m/w and n/u are the usual upside-down
 * ones (Understood.org, "FAQs about reversing letters"). Hindi: the classic look-alike shapes
 * taught apart in class 1–2: घ/ध, भ/म, ब/व, प/ष, थ/य (they differ by one small stroke or loop).
 */
object TraceCards {
    /** Look-alike pairs, both ways round. */
    val lookalikes: Map<String, String> = com.aksharlens.data.progress.Lookalikes.map

    private val englishLetters = com.aksharlens.data.progress.Curriculum.englishLetters
    private val hindiVowels = com.aksharlens.data.progress.Curriculum.hindiVowels
    private val hindiConsonants = com.aksharlens.data.progress.Curriculum.hindiConsonants

    private fun card(letter: String, lang: Lang) =
        TraceCard(letter, lookalikes[letter], lang, letter, TraceGuides.forLetter(letter))

    val english: List<TraceCard> = englishLetters.map { card(it, Lang.ENGLISH) }
    val hindiVowelCards: List<TraceCard> = hindiVowels.map { card(it, Lang.HINDI) }
    val hindiConsonantCards: List<TraceCard> = hindiConsonants.map { card(it, Lang.HINDI) }

    /** Only the mixed-up letters, each pair next to each other (b, d, p, q, …). */
    val mixedUp: List<TraceCard> =
        (english + hindiConsonantCards).filter { it.lookalike != null }
            .sortedBy { c -> listOf("b", "d", "p", "q", "m", "w", "n", "u", "घ", "ध", "भ", "म", "ब", "व", "प", "ष", "थ", "य").indexOf(c.letter) }

    fun forSet(set: TraceSet): List<TraceCard> = when (set) {
        TraceSet.MIXED_UP -> mixedUp
        TraceSet.ENGLISH -> english
        TraceSet.HINDI_VOWELS -> hindiVowelCards
        TraceSet.HINDI_CONSONANTS -> hindiConsonantCards
    }

    /** The card for any letter (used by lessons). */
    fun forLetter(letter: String, lang: Lang): TraceCard = (english + hindiVowelCards + hindiConsonantCards).firstOrNull { it.letter == letter } ?: card(letter, lang)

    /** The default set (kept for older callers). */
    val all: List<TraceCard> get() = mixedUp
}
