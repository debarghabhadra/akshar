package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang

/** A point in the letter's bounding box: (0,0) its top-left, (1,1) its bottom-right. */
data class GuidePoint(val x: Float, val y: Float)

/** One stroke of the stroke-order guide: drawn as a dashed arrow, numbered at its first point. */
data class StrokeGuide(val points: List<GuidePoint>) {
    val start: GuidePoint get() = points.first()
}

/**
 * One Letter Trace card: the child traces [letter]; [lookalike] is shown muted beside it
 * (design: "b vs d"). [sound] is what the speaker says for Hear Sound and when the card is done.
 */
data class TraceCard(
    val letter: String,
    val lookalike: String,
    val lang: Lang,
    val sound: String,
    val strokes: List<StrokeGuide>,
)

private fun s(vararg xy: Float) = StrokeGuide(xy.toList().chunked(2).map { GuidePoint(it[0], it[1]) })

/**
 * The 8 cards (design: "Card 4 of 8"): letters children commonly mix up. Stroke guides are
 * approximate and only steer the start and direction; coverage is checked on the real glyph.
 * Devanagari: body first, then the head line (shirorekha) left to right, as taught in class 1.
 */
object TraceCards {
    val all: List<TraceCard> = listOf(
        TraceCard("b", "d", Lang.ENGLISH, "b", listOf(s(0.12f, 0f, 0.12f, 1f), s(0.12f, 0.55f, 0.6f, 0.42f, 0.92f, 0.7f, 0.6f, 0.98f, 0.12f, 0.9f))),
        TraceCard("d", "b", Lang.ENGLISH, "d", listOf(s(0.88f, 0.55f, 0.4f, 0.42f, 0.08f, 0.7f, 0.4f, 0.98f, 0.88f, 0.9f), s(0.88f, 0f, 0.88f, 1f))),
        TraceCard("p", "q", Lang.ENGLISH, "p", listOf(s(0.12f, 0f, 0.12f, 1f), s(0.12f, 0.1f, 0.6f, 0f, 0.92f, 0.28f, 0.6f, 0.56f, 0.12f, 0.45f))),
        TraceCard("q", "p", Lang.ENGLISH, "q", listOf(s(0.88f, 0.1f, 0.4f, 0f, 0.08f, 0.28f, 0.4f, 0.56f, 0.88f, 0.45f), s(0.88f, 0f, 0.88f, 1f))),
        TraceCard("घ", "ध", Lang.HINDI, "घ", listOf(s(0.15f, 0.2f, 0.3f, 0.55f, 0.55f, 0.4f, 0.75f, 0.2f, 0.75f, 1f), s(0f, 0.04f, 1f, 0.04f))),
        TraceCard("ध", "घ", Lang.HINDI, "ध", listOf(s(0.2f, 0.12f, 0.15f, 0.5f, 0.5f, 0.55f, 0.75f, 0.35f, 0.75f, 1f), s(0.2f, 0.04f, 0.6f, 0.04f))),
        TraceCard("ब", "व", Lang.HINDI, "ब", listOf(s(0.1f, 0.2f, 0.2f, 0.75f, 0.55f, 0.55f, 0.72f, 0.3f, 0.72f, 0.1f, 0.72f, 1f), s(0f, 0.04f, 1f, 0.04f))),
        TraceCard("भ", "म", Lang.HINDI, "भ", listOf(s(0.15f, 0.2f, 0.25f, 0.6f, 0.5f, 0.45f, 0.7f, 0.2f, 0.7f, 1f), s(0f, 0.04f, 1f, 0.04f))),
    )
}
