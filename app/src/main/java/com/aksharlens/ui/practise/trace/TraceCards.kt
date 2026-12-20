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
    /** The exact printed letter (rings, even-odd), when known (Hindi from Stroke Studio). */
    val outline: List<List<GuidePoint>> = emptyList(),
    /** Each stroke's exact piece of [outline] (rings, even-odd), in stroke order, when known. */
    val pieces: List<List<List<GuidePoint>>> = emptyList(),
    /** Thickness of the printed letter's strokes, in box units, when known. */
    val strokeWidth: Float? = null,
    /** Per-stroke finger band, when known. */
    val tolerances: List<Float>? = null,
    /** The ruled lines drawn behind the letter. */
    val lines: TraceLines = TraceLines.Notebook,
    /** Stroke Studio group (vowel, consonant, …); empty for English. */
    val group: String = "",
    /** Each stroke's part (stem, body, shirorekha), when known: used to build matras for any letter. */
    val roles: List<String> = emptyList(),
)

/** Ruled lines behind a letter, in box units. */
sealed interface TraceLines {
    /** English four-line notebook ([TracePaths.TOP], MID, BASE, DROP). */
    data object Notebook : TraceLines
    /** Hindi: the headline (shirorekha) and the base line. */
    data class Hindi(val headline: Float, val base: Float) : TraceLines
}

/**
 * The letter sets a child can pick. A set shows only when it has letters: [HINDI] needs Stroke
 * Studio's file or `assets/trace/letters.json`; [CAPITALS] and [MATRAS] need `letters.json`.
 */
enum class TraceSet(val label: String) {
    MIXED_UP("Mix-ups"),
    ENGLISH("a – z"),
    CAPITALS("A – Z"),
    HINDI("हिंदी"),
    MATRAS("मात्रा"),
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

    /**
     * Hindi letters: from Stroke Studio ([loadHindi]) when that file is bundled, otherwise from
     * `assets/trace/letters.json` ([loadLetters]). Empty until one of them finds letters.
     */
    @Volatile
    var hindi: List<TraceCard> = emptyList()
        private set

    /** Matra syllables (का, कि, …) from `assets/trace/letters.json`; empty until [loadLetters]. */
    @Volatile
    var matras: List<TraceCard> = emptyList()
        private set

    /** English capitals A–Z from `assets/trace/letters.json`; empty until [loadLetters]. */
    @Volatile
    var capitals: List<TraceCard> = emptyList()
        private set

    /** Loads `assets/trace/hi_strokes.json` text once. A bad or missing file leaves Hindi hidden. */
    fun loadHindi(read: () -> String?): List<TraceCard> {
        if (hindi.isNotEmpty()) return hindi
        hindi = runCatching { read()?.let { HindiStrokes.parse(it).cards } }.getOrNull().orEmpty()
        return hindi
    }

    /**
     * Loads `assets/trace/letters.json` text once: capitals, matras, and the Hindi letters unless
     * Stroke Studio's file already gave them. A bad or missing file leaves these sets hidden and
     * changes nothing else.
     */
    fun loadLetters(read: () -> String?) {
        if (capitals.isNotEmpty() || matras.isNotEmpty()) return
        val parsed = runCatching { read()?.let { TraceLetterData.parse(it) } }.getOrNull() ?: return
        if (hindi.isEmpty()) hindi = parsed.hindi
        matras = parsed.matras
        capitals = parsed.capitals
    }

    /** True once both files were read (or found missing); set by [loadAll]. */
    @Volatile
    var loaded: Boolean = false
        private set

    /** Reads both letter files once. Disk work: call it off the main thread (CT-13). */
    fun loadAll(readHindi: () -> String?, readLetters: () -> String?) {
        if (loaded) return
        loadHindi(readHindi)
        loadLetters(readLetters)
        loaded = true
    }

    /** Sets that have letters to trace. */
    fun availableSets(): List<TraceSet> = TraceSet.entries.filter { forSet(it).isNotEmpty() }

    fun forSet(set: TraceSet): List<TraceCard> = when (set) {
        TraceSet.MIXED_UP -> mixedUp
        TraceSet.ENGLISH -> english
        TraceSet.CAPITALS -> capitals
        TraceSet.HINDI -> hindi
        TraceSet.MATRAS -> matras
    }

    /** The card for any letter (used by lessons). a–z and Hindi letters come first, as before. */
    fun forLetter(letter: String, lang: Lang): TraceCard =
        english.firstOrNull { it.letter == letter } ?: hindi.firstOrNull { it.letter == letter }
            ?: matras.firstOrNull { it.letter == letter } ?: capitals.firstOrNull { it.letter == letter }
            ?: card(letter, lang)

    /**
     * The other letters a written letter is judged against in the from-memory round: the rest of
     * its own set (Hindi letters and matra syllables together), as before for a–z and Hindi.
     */
    fun neighbours(card: TraceCard): List<List<StrokeGuide>> =
        when {
            card in capitals -> capitals
            // Hindi: judged against its look-alike letters only (घ/ध, ब/व, …). Against all 90 Hindi
            // shapes some letters could never be accepted from memory.
            card.lang == Lang.HINDI -> (hindi + matras).filter { o ->
                com.aksharlens.data.progress.Lookalikes.map[card.letter] == o.letter || com.aksharlens.data.progress.Lookalikes.map[o.letter] == card.letter
            }
            else -> english
        }.filter { it.letter != card.letter }.map { it.strokes }

    /**
     * Whether tracing [card] is recorded in the skill memory: only curriculum letters (a–z and the
     * Hindi letters in the curriculum). Capitals, matra syllables and other juktakhor are practice only, so
     * the lesson planner never picks them.
     */
    fun feedsSkillMemory(card: TraceCard): Boolean =
        card.letter in com.aksharlens.data.progress.Curriculum.letters(card.lang)

    /** The default set. */
    val all: List<TraceCard> get() = mixedUp
}
