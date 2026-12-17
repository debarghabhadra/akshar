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

/** One try. [activity] = which lesson activity it was (for crediting activity types), if any. */
data class Attempt(val atMs: Long, val outcome: Outcome, val detail: String? = null, val activity: String? = null)

/**
 * What the phone knows about one item. [strength] is the mastery estimate (Bayesian Knowledge
 * Tracing, P(known) at [lastMs]); the counts feed the forgetting model (half-life regression).
 */
data class SkillState(
    val id: SkillId,
    val strength: Float,
    val tries: Int,
    val firstMs: Long,
    val lastMs: Long,
    val history: List<Attempt>,
    val right: Int = 0,
    val helped: Int = 0,
    val hard: Int = 0,
    val slow: Int = 0,
    val lens: Int = 0,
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

    /** Forgetting never takes more than half of what was learned: it shows "time to review". */
    const val FORGET_FLOOR = 0.5

    /** An item comes back for review when predicted recall drops to this. */
    const val RECALL_TARGET = 0.75

    /**
     * Updates mastery (BKT) from one try, starting from today's estimate with forgetting applied,
     * and counts the try for the forgetting model. One slip never drops mastery by more than
     * [Mastery.MAX_DROP].
     */
    fun update(s: SkillState, a: Attempt, ev: Evidence = Evidence.NONE, weights: List<Double> = Forgetting.PRIOR): SkillState {
        val prior = if (s.tries == 0) s.strength.toDouble() else effective(s, a.atMs, weights).toDouble()
        val next = Mastery.update(prior, a.outcome, Mastery.params(s.id.kind, ev.choices, helped = ev.hints > 0))
        return s.copy(
            strength = next.toFloat(),
            tries = s.tries + 1,
            lastMs = maxOf(s.lastMs, a.atMs),
            history = (s.history + a).takeLast(SkillState.HISTORY),
            right = s.right + if (a.outcome == Outcome.EASY || a.outcome == Outcome.OK) 1 else 0,
            helped = s.helped + if (a.outcome == Outcome.HELPED) 1 else 0,
            hard = s.hard + if (a.outcome == Outcome.STRUGGLED) 1 else 0,
            slow = s.slow + if (ev.slow) 1 else 0,
            lens = s.lens + if (ev.lens) 1 else 0,
        )
    }

    /** Predicted recall now, from the item's half-life (1 right after practice). */
    fun recall(s: SkillState, nowMs: Long, weights: List<Double> = Forgetting.PRIOR): Float =
        Forgetting.recall(s, nowMs, weights).toFloat()

    /**
     * Mastery now: the BKT estimate scaled by predicted recall, so items fade without practice
     * (replaces the old fixed daily fade), but never below [FORGET_FLOOR] of what was learned.
     */
    fun effective(s: SkillState, nowMs: Long, weights: List<Double> = Forgetting.PRIOR): Float =
        (s.strength * (FORGET_FLOOR + (1 - FORGET_FLOOR) * Forgetting.recall(s, nowMs, weights))).toFloat().coerceIn(0f, 1f)

    /** Spaced review: weak items are due again now, others when predicted recall reaches [RECALL_TARGET]. */
    fun reviewAfterMs(s: SkillState, weights: List<Double> = Forgetting.PRIOR): Long =
        if (s.strength < 0.5f) 0L else (Forgetting.daysUntil(s, RECALL_TARGET, weights) * DAY_MS).toLong()

    fun isDue(s: SkillState, nowMs: Long, weights: List<Double> = Forgetting.PRIOR): Boolean = nowMs - s.lastMs >= reviewAfterMs(s, weights)

    /** Parent bands from mastery (BKT P(known)); 0.5 is "not sure yet", the starting point. */
    fun band(strength: Float): Band = when {
        strength < 0.5f -> Band.SUPPORT
        strength < 0.8f -> Band.GETTING_THERE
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
