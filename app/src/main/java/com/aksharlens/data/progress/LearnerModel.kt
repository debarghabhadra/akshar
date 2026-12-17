package com.aksharlens.data.progress

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The on-device learning model (plan section D). Pure Kotlin, no libraries, nothing leaves the
 * phone. Three small parts work together:
 *
 *  - [Forgetting]: half-life regression (as in Duolingo's HLR). Each item gets a half-life from
 *    how its tries went; the weights are tuned on the phone by SGD after every answer.
 *  - [Mastery]: Bayesian Knowledge Tracing per item, with the guess rate set by how many choices
 *    the child saw. Parent bands come from this.
 *  - [ActivityArms]: Thompson sampling over activity types per skill kind, credited when the child
 *    does better on that item next time.
 *
 * Everything is stored in the skill file (SkillCodec v2). None of it is shown to the child.
 */

/**
 * Extra facts about one try, beyond the outcome. All optional; a missing value means "not known".
 * [choices] = how many options the child saw (sets the guess rate); [lens] = the child asked Ollie
 * about it in Live Lens; [reReads] = Silent Reading look-backs.
 */
data class Evidence(
    val responseMs: Long? = null,
    val replays: Int = 0,
    val hints: Int = 0,
    val choices: Int? = null,
    val lens: Boolean = false,
    val reReads: Int = 0,
) {
    /** A slow pick, or a lot of looking back while reading. */
    val slow: Boolean get() = (responseMs ?: 0L) > SLOW_MS || reReads >= SLOW_RE_READS

    companion object {
        /** A pick that took longer than this counts as a slow answer (measured silently). */
        const val SLOW_MS = 6_000L
        const val SLOW_RE_READS = 3
        val NONE = Evidence()
    }
}

/** Half-life regression: p(recall) = 2^(-days / h), h = 2^(θ·x) days. */
object Forgetting {
    const val FEATURES = 6
    const val MIN_HALF_LIFE_DAYS = 15.0 / (24 * 60)
    const val MAX_HALF_LIFE_DAYS = 274.0

    /** Starting weights: bias, right, helped, hard, slow share, lens asks. Tuned by SGD on the phone. */
    val PRIOR: List<Double> = listOf(1.4, 1.0, -0.3, -1.0, -0.5, -0.4)

    /** Tries closer together than this say nothing about forgetting (same lesson), so no SGD step. */
    const val MIN_LAG_MS = 10 * 60_000L
    private const val LEARNING_RATE = 0.02
    private const val L2 = 0.01
    private const val MAX_STEP = 0.1

    fun features(s: SkillState): DoubleArray {
        val n = (s.right + s.helped + s.hard).coerceAtLeast(1)
        return doubleArrayOf(
            1.0,
            sqrt(1.0 + s.right),
            sqrt(1.0 + s.helped),
            sqrt(1.0 + s.hard),
            s.slow.toDouble() / n,
            sqrt(1.0 + s.lens),
        )
    }

    fun halfLifeDays(s: SkillState, w: List<Double>): Double {
        val x = features(s)
        var dot = 0.0
        for (i in x.indices) dot += w.getOrElse(i) { 0.0 } * x[i]
        return 2.0.pow(dot).coerceIn(MIN_HALF_LIFE_DAYS, MAX_HALF_LIFE_DAYS)
    }

    fun recall(s: SkillState, nowMs: Long, w: List<Double>): Double {
        val days = (nowMs - s.lastMs).coerceAtLeast(0) / SkillRules.DAY_MS.toDouble()
        return 2.0.pow(-days / halfLifeDays(s, w))
    }

    /** Days until predicted recall falls to [target]. */
    fun daysUntil(s: SkillState, target: Double, w: List<Double>): Double = halfLifeDays(s, w) * -ln(target) / ln(2.0)

    /**
     * One SGD step on squared recall error, with an L2 pull back toward [PRIOR] so a few odd days
     * never run the weights away. [observed] is how the try went (0..1); [before] is the item as it
     * was before this try. Returns the new weights.
     */
    fun sgd(w: List<Double>, before: SkillState, atMs: Long, observed: Double): List<Double> {
        val lagMs = atMs - before.lastMs
        if (before.tries == 0 || lagMs < MIN_LAG_MS) return w
        val days = lagMs / SkillRules.DAY_MS.toDouble()
        val x = features(before)
        val h = halfLifeDays(before, w)
        val p = 2.0.pow(-days / h)
        // d p / d w_i = p * ln2^2 * (days / h) * x_i
        val common = 2.0 * (p - observed) * p * LN2 * LN2 * (days / h)
        return w.indices.map { i ->
            val g = common * x[i] + L2 * (w[i] - PRIOR[i])
            w[i] - (LEARNING_RATE * g).coerceIn(-MAX_STEP, MAX_STEP)
        }
    }

    private val LN2 = ln(2.0)
}

/**
 * Bayesian Knowledge Tracing per item. The outcome is used as soft evidence (an easy try is a
 * clear "knows it", a helped try is half-way). The guess rate is 1/choices for pick activities.
 */
object Mastery {
    data class Params(val init: Double, val learn: Double, val slip: Double, val guess: Double)

    /** Guess rate when the activity is not a pick (tracing, building, writing, reading). */
    const val FREE_GUESS = 0.1
    const val SLIP = 0.1

    /** Chance of learning an item from one try (BKT's P(T)); a typical value from the BKT literature. */
    const val LEARN = 0.1

    /** One slip never drops mastery by more than this, so a good run is not wiped out by one hard moment. */
    const val MAX_DROP = 0.15

    /**
     * [helped] = Ollie showed it first or gave a hint: a right answer then says less, so the
     * guess rate rises the same way [predictSuccess] expects success to rise.
     */
    fun params(kind: SkillKind, choices: Int?, helped: Boolean = false): Params {
        val base = choices?.takeIf { it >= 2 }?.let { 1.0 / it } ?: when (kind) {
            // Quick Check rounds and older records do not say how many choices there were.
            SkillKind.LETTER_SOUND, SkillKind.LOOKALIKE, SkillKind.RHYME, SkillKind.FIRST_SOUND -> 0.25
            else -> FREE_GUESS
        }
        val guess = if (helped) base + (1 - base) * HELP_BOOST else base
        return Params(init = 0.5, learn = LEARN, slip = SLIP, guess = guess)
    }

    /** How much "Ollie shows it first" raises the chance of getting it right without knowing it. */
    const val HELP_BOOST = 0.5

    /** Posterior P(known) after one try, then the learning step. [prior] already includes forgetting. */
    fun update(prior: Double, outcome: Outcome, p: Params): Double {
        val c = outcome.value.toDouble()
        val likeKnown = c * (1 - p.slip) + (1 - c) * p.slip
        val likeUnknown = c * p.guess + (1 - c) * (1 - p.guess)
        val post = prior * likeKnown / (prior * likeKnown + (1 - prior) * likeUnknown)
        val next = post + (1 - post) * p.learn
        return next.coerceAtLeast(prior - MAX_DROP).coerceIn(0.01, 0.99)
    }

    /** Chance the child gets a try right first time, for choosing difficulty. */
    fun predictSuccess(known: Double, choices: Int?, easier: Boolean): Double {
        val g = choices?.takeIf { it >= 2 }?.let { 1.0 / it } ?: FREE_GUESS
        val p = known * (1 - SLIP) + (1 - known) * g
        // Easier = Ollie shows it first: roughly halves what is left to get right.
        return if (easier) p + (1 - p) * HELP_BOOST else p
    }
}

/** Beta(α, β) counts for one activity type on one skill kind. */
data class Arm(val wins: Double = 0.0, val losses: Double = 0.0) {
    val alpha: Double get() = 1.0 + wins
    val beta: Double get() = 1.0 + losses
    val mean: Double get() = alpha / (alpha + beta)
}

/** Thompson sampling over activity types, per skill kind. */
object ActivityArms {
    fun key(kind: SkillKind, activity: String) = "${kind.name}/$activity"

    /** Old evidence fades slowly, so a type that helped once is not favoured forever. */
    private const val KEEP = 0.98

    fun credit(arms: Map<String, Arm>, kind: SkillKind, activity: String, improved: Boolean): Map<String, Arm> {
        val k = key(kind, activity)
        val a = arms[k] ?: Arm()
        val next = Arm(a.wins * KEEP + if (improved) 1 else 0, a.losses * KEEP + if (improved) 0 else 1)
        return arms + (k to next)
    }

    /** Draws once from each candidate's Beta and returns the best. */
    fun choose(arms: Map<String, Arm>, kind: SkillKind, candidates: List<String>, rnd: Random): String {
        if (candidates.size == 1) return candidates[0]
        return candidates.maxBy { c -> (arms[key(kind, c)] ?: Arm()).let { beta(it.alpha, it.beta, rnd) } }
    }

    /** "Does better next time": higher than last try, or easy again. */
    fun improved(before: Outcome, after: Outcome): Boolean = after == Outcome.EASY || after.value > before.value + 1e-6

    fun beta(a: Double, b: Double, rnd: Random): Double {
        val x = gamma(a, rnd)
        val y = gamma(b, rnd)
        return if (x + y == 0.0) 0.5 else x / (x + y)
    }

    /** Marsaglia–Tsang gamma sampler (shape ≥ 1 here, since α, β ≥ 1). */
    private fun gamma(shape: Double, rnd: Random): Double {
        if (shape < 1.0) return gamma(shape + 1.0, rnd) * rnd.nextDouble().coerceAtLeast(1e-12).pow(1.0 / shape)
        val d = shape - 1.0 / 3.0
        val c = 1.0 / sqrt(9.0 * d)
        while (true) {
            var x: Double
            var v: Double
            do {
                x = normal(rnd)
                v = 1.0 + c * x
            } while (v <= 0.0)
            v = v * v * v
            val u = rnd.nextDouble()
            if (u < 1 - 0.0331 * x * x * x * x) return d * v
            if (ln(u.coerceAtLeast(1e-300)) < 0.5 * x * x + d * (1 - v + ln(v))) return d * v
        }
    }

    private fun normal(rnd: Random): Double {
        val u1 = rnd.nextDouble().coerceAtLeast(1e-12)
        val u2 = rnd.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)
    }
}

/** The per-child learned parts: HLR weights and activity arms. Stored in the skill file. */
data class LearnerModel(
    val weights: List<Double> = Forgetting.PRIOR,
    val arms: Map<String, Arm> = emptyMap(),
) {
    companion object {
        val DEFAULT = LearnerModel()
    }
}
