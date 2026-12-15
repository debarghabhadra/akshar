package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * Skill memory: what the child finds easy or hard, item by item, so practice can focus on it
 * (Duolingo-style). Pure Kotlin. Stored only on this phone; never shown to the child as numbers.
 */
enum class SkillKind(val parentArea: String) {
    LETTER_SHAPE("Letter shapes"),
    LOOKALIKE("Look-alike letters"),
    LETTER_SOUND("Letter sounds"),
    MATRA("Matras"),
    RHYME("Hearing rhymes"),
    FIRST_SOUND("First sounds"),
    WORD("Words from the book"),
    READING_FLOW("Reading flow"),
    SPELLING("Spelling and letter order"),
    WRITE_WORD("Writing words"),
}

/**
 * One thing a child can find easy or hard. [key] is the letter ("b"), the pair ("b|d"),
 * the matra pair ("ि|ी"), the word ("किताब") or a fixed name ("rhyme").
 */
data class SkillId(val kind: SkillKind, val key: String, val lang: Lang) {
    /** A short label for parents, e.g. "b and d" or "ि and ी". */
    val label: String get() = key.split('|').joinToString(" and ")
}

/** How one try went, from the child's actions only (never "right/wrong" to the child). */
enum class Outcome(val value: Float) {
    EASY(1f),       // done smoothly, no help
    OK(0.7f),       // done with a little hesitation
    HELPED(0.35f),  // needed a hint, a replay or Ollie's demo
    STRUGGLED(0f),  // picked the look-alike, gave up, or went far off the letter
}

data class Attempt(val atMs: Long, val outcome: Outcome, val detail: String? = null)

data class SkillState(
    val id: SkillId,
    val strength: Float,
    val tries: Int,
    val firstMs: Long,
    val lastMs: Long,
    val history: List<Attempt>,
) {
    companion object {
        const val HISTORY = 10
        fun new(id: SkillId, atMs: Long) = SkillState(id, 0.5f, 0, atMs, atMs, emptyList())
    }
}

/** What parents see per skill or area. Never shown to the child. */
enum class Band(val parentText: String) {
    SUPPORT("May need some support"),
    GETTING_THERE("Getting there"),
    COMFORTABLE("Comfortable"),
}

object SkillRules {
    const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * Moves strength toward the try's value: quickly at first, then more steadily. One slip
     * never drops it by more than 0.15, so a good run is not wiped out by one hard moment.
     */
    fun update(s: SkillState, a: Attempt): SkillState {
        val rate = if (s.tries < 3) 0.4f else 0.25f
        var next = s.strength + rate * (a.outcome.value - s.strength)
        if (next < s.strength - 0.15f) next = s.strength - 0.15f
        return s.copy(
            strength = next.coerceIn(0f, 1f),
            tries = s.tries + 1,
            lastMs = maxOf(s.lastMs, a.atMs),
            history = (s.history + a).takeLast(SkillState.HISTORY),
        )
    }

    /** Strength fades a little each day without practice (at most 0.25), so items come back. */
    fun effective(s: SkillState, nowMs: Long): Float {
        val days = ((nowMs - s.lastMs).coerceAtLeast(0) / DAY_MS.toFloat())
        return (s.strength - minOf(0.25f, days * 0.03f)).coerceIn(0f, 1f)
    }

    /** Spaced review: weak items are due again soon, strong ones wait longer. */
    fun reviewAfterMs(s: SkillState): Long = when {
        s.strength < 0.45f -> 0L
        s.strength < 0.75f -> DAY_MS
        s.strength < 0.9f -> 3 * DAY_MS
        else -> 7 * DAY_MS
    }

    fun isDue(s: SkillState, nowMs: Long): Boolean = nowMs - s.lastMs >= reviewAfterMs(s)

    fun band(strength: Float): Band = when {
        strength < 0.45f -> Band.SUPPORT
        strength < 0.75f -> Band.GETTING_THERE
        else -> Band.COMFORTABLE
    }

    /** Trend over the history: positive means it is getting easier. */
    fun trend(s: SkillState): Float {
        val h = s.history
        if (h.size < 4) return 0f
        val half = h.size / 2
        val early = h.take(half).map { it.outcome.value }.average()
        val late = h.drop(half).map { it.outcome.value }.average()
        return (late - early).toFloat()
    }
}
