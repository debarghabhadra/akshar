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
    val lookalikes: Map<String, String> = listOf(
        "b" to "d", "p" to "q", "m" to "w", "n" to "u",
        "घ" to "ध", "भ" to "म", "ब" to "व", "प" to "ष", "थ" to "य",
    ).flatMap { (a, b) -> listOf(a to b, b to a) }.toMap()

    private val englishLetters = ('a'..'z').map { it.toString() }
    private val hindiVowels = listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ऋ", "ए", "ऐ", "ओ", "औ")
    private val hindiConsonants = listOf(
        "क", "ख", "ग", "घ", "ङ", "च", "छ", "ज", "झ", "ञ",
        "ट", "ठ", "ड", "ढ", "ण", "त", "थ", "द", "ध", "न",
        "प", "फ", "ब", "भ", "म", "य", "र", "ल", "व",
        "श", "ष", "स", "ह", "क्ष", "त्र", "ज्ञ",
    )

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

    /** The default set (kept for older callers). */
    val all: List<TraceCard> get() = mixedUp
}
