package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import kotlin.random.Random

/** One step of a "Today with Ollie" lesson. [easier] = Ollie shows it first and there are fewer choices. */
sealed interface LessonStep {
    val skill: SkillId
    val easier: Boolean

    /** Trace a letter (Letter Trace card). */
    data class Trace(override val skill: SkillId, override val easier: Boolean) : LessonStep

    /** "Find b": pick the letter from look-alikes. */
    data class Spot(override val skill: SkillId, val target: String, val options: List<String>, override val easier: Boolean) : LessonStep

    /** Hear a letter's sound and pick it. */
    data class HearFind(override val skill: SkillId, val target: String, val options: List<String>, override val easier: Boolean) : LessonStep

    /** Hear कि or की and pick the matching one. */
    data class Matra(override val skill: SkillId, val target: String, val options: List<String>, override val easier: Boolean) : LessonStep

    /** Tap a word's syllables in order (the screen splits the word with the decoder). */
    data class BuildWord(override val skill: SkillId, val word: String, override val easier: Boolean) : LessonStep

    /** Ollie says [word]; the child writes it on the screen ("Write what you hear"). */
    data class WriteWord(override val skill: SkillId, val word: String, override val easier: Boolean) : LessonStep
}

/**
 * Builds a short lesson from the skill memory, like Duolingo's practice:
 * about 60 % weak items that are due, 30 % review of items getting easier, and one new item
 * when the child is doing well. Two hard tries in a row on an item make its step easier.
 * Pure and seeded, so plans are unit-tested.
 */
object LessonPlanner {
    const val SIZE = 8

    fun plan(skills: Map<SkillId, SkillState>, langs: Set<Lang>, nowMs: Long, seed: Long, size: Int = SIZE): List<LessonStep> {
        val rnd = Random(seed)
        val usable = skills.values.filter { it.id.lang in langs && it.id.kind in TEACHABLE }
        val eff = usable.associateWith { SkillRules.effective(it, nowMs) }

        val weak = usable.filter { SkillRules.isDue(it, nowMs) && eff.getValue(it) < 0.75f }.sortedBy { eff.getValue(it) }
        val review = usable.filter { eff.getValue(it) >= 0.75f && SkillRules.isDue(it, nowMs) }.sortedBy { it.lastMs }
        val recent = usable.flatMap { it.history }.sortedBy { it.atMs }.takeLast(8).map { it.outcome.value }
        val doingWell = recent.isEmpty() || recent.average() >= 0.55

        val picked = LinkedHashSet<SkillId>()
        weak.take((size * 0.6).toInt().coerceAtLeast(1)).forEach { picked += it.id }
        review.take((size * 0.3).toInt().coerceAtLeast(1)).forEach { picked += it.id }
        // New items: one when doing well; more when the memory is still nearly empty.
        val newCount = when {
            usable.size < 6 -> size - picked.size
            doingWell -> 1
            else -> 0
        }
        val fresh = langs.flatMap { Curriculum.newItems(it) }.filter { it !in skills.keys }
        interleaveByLang(fresh, langs).take(newCount).forEach { picked += it }
        // Still short: more weak items, then the least recently practised.
        (weak + usable.sortedBy { it.lastMs }).forEach { if (picked.size < size) picked += it.id }
        if (picked.size < size) interleaveByLang(fresh, langs).forEach { if (picked.size < size) picked += it }

        val steps = picked.take(size).map { id -> stepFor(id, skills[id], rnd) }
        return spread(steps, review.map { it.id }.toSet())
    }

    private val TEACHABLE = setOf(
        SkillKind.LETTER_SHAPE, SkillKind.LOOKALIKE, SkillKind.LETTER_SOUND, SkillKind.MATRA, SkillKind.WORD,
        SkillKind.SPELLING, SkillKind.WRITE_WORD,
    )

    /** True when the last two tries both needed help: show it first and offer fewer choices. */
    fun needsEasier(s: SkillState?): Boolean {
        val h = s?.history ?: return false
        return h.size >= 2 && h.takeLast(2).all { it.outcome.value <= Outcome.HELPED.value }
    }

    fun stepFor(id: SkillId, s: SkillState?, rnd: Random): LessonStep {
        val easier = needsEasier(s)
        val n = if (easier) 2 else 4
        return when (id.kind) {
            SkillKind.LOOKALIKE -> {
                val (a, b) = id.key.split('|').let { p -> p[0] to p.getOrElse(1) { p[0] } }
                val target = if (rnd.nextBoolean()) a else b
                LessonStep.Spot(id, target, choices(target, listOf(if (target == a) b else a), id.lang, n, rnd), easier)
            }
            SkillKind.LETTER_SOUND -> {
                val near = listOfNotNull(Lookalikes.map[id.key])
                LessonStep.HearFind(id, id.key, choices(id.key, near, id.lang, n, rnd), easier)
            }
            SkillKind.MATRA -> {
                val (short, long) = id.key.split('|').let { p -> p[0] to p.getOrElse(1) { p[0] } }
                val c = Curriculum.matraCarriers[rnd.nextInt(Curriculum.matraCarriers.size)]
                val target = c + if (rnd.nextBoolean()) short else long
                LessonStep.Matra(id, target, listOf(c + short, c + long).shuffled(rnd), easier)
            }
            SkillKind.WORD -> LessonStep.BuildWord(id, id.key, easier)
            SkillKind.WRITE_WORD -> LessonStep.WriteWord(id, id.key, easier)
            SkillKind.SPELLING -> spellingStep(id, easier, rnd)
            // Letter Trace is English only for now; a Hindi letter shape is practised by finding it.
            else -> if (id.lang == Lang.HINDI) {
                LessonStep.HearFind(id, id.key, choices(id.key, listOfNotNull(Lookalikes.map[id.key]), id.lang, n, rnd), easier)
            } else LessonStep.Trace(SkillId(SkillKind.LETTER_SHAPE, id.key, id.lang), easier)
        }
    }

    /**
     * Letter order and back-to-front words: put a word's parts in order (Build the word).
     * Sounds-like spellings: write a word that has the spelling ("ph|f" -> phone).
     */
    private fun spellingStep(id: SkillId, easier: Boolean, rnd: Random): LessonStep {
        val words = Curriculum.starterWords[id.lang].orEmpty()
        return when (id.key) {
            "order", "reversed" -> LessonStep.BuildWord(id, words[rnd.nextInt(words.size)], easier)
            else -> {
                val spelling = id.key.substringBefore('|')
                val pool = Curriculum.soundWords[spelling] ?: words
                LessonStep.WriteWord(id, pool[rnd.nextInt(pool.size)], easier)
            }
        }
    }

    /** [target] plus [near] look-alikes, then random letters of the same language, shuffled. */
    private fun choices(target: String, near: List<String>, lang: Lang, n: Int, rnd: Random): List<String> {
        val out = LinkedHashSet<String>().apply { add(target); near.forEach { add(it) } }
        val pool = (Lookalikes.map.keys.filter { Lookalikes.langOf(it) == lang } + Curriculum.letters(lang)).distinct().shuffled(rnd)
        for (p in pool) { if (out.size >= n) break; out += p }
        return out.take(n).shuffled(rnd)
    }

    private fun interleaveByLang(items: List<SkillId>, langs: Set<Lang>): List<SkillId> {
        if (langs.size < 2) return items
        val byLang = langs.map { l -> items.filter { it.lang == l }.toMutableList() }
        val out = mutableListOf<SkillId>()
        while (byLang.any { it.isNotEmpty() }) byLang.forEach { if (it.isNotEmpty()) out += it.removeAt(0) }
        return out
    }

    /** Start with an easy win (a review item if any), then avoid two steps of the same type in a row. */
    private fun spread(steps: List<LessonStep>, reviewIds: Set<SkillId>): List<LessonStep> {
        val left = steps.toMutableList()
        val out = mutableListOf<LessonStep>()
        left.firstOrNull { it.skill in reviewIds }?.let { out += it; left.remove(it) }
        while (left.isNotEmpty()) {
            val prev = out.lastOrNull()?.let { it::class }
            val next = left.firstOrNull { it::class != prev } ?: left.first()
            out += next; left.remove(next)
        }
        return out
    }
}

/**
 * A running lesson. If a step was hard, a gentler copy of it comes back once at the end
 * ("Let's try that one again together"), so the lesson adapts while it runs.
 */
class LessonSession(steps: List<LessonStep>) {
    private val queue = steps.toMutableList()
    private val retried = mutableSetOf<SkillId>()
    var index = 0
        private set
    var finished = 0
        private set

    val total: Int get() = queue.size
    val current: LessonStep? get() = queue.getOrNull(index)
    val isDone: Boolean get() = index >= queue.size
    val progress: Float get() = if (queue.isEmpty()) 1f else index.toFloat() / queue.size

    fun complete(outcome: Outcome) {
        val step = current ?: return
        if (outcome.value <= Outcome.HELPED.value && step.skill !in retried) {
            retried += step.skill
            queue += easierCopy(step)
        }
        finished++
        index++
    }

    private fun easierCopy(s: LessonStep): LessonStep = when (s) {
        is LessonStep.Trace -> s.copy(easier = true)
        is LessonStep.Spot -> s.copy(options = s.options.filter { it == s.target }.plus(s.options.filter { it != s.target }.take(1)).shuffled(), easier = true)
        is LessonStep.HearFind -> s.copy(options = s.options.filter { it == s.target }.plus(s.options.filter { it != s.target }.take(1)).shuffled(), easier = true)
        is LessonStep.Matra -> s.copy(easier = true)
        is LessonStep.BuildWord -> s.copy(easier = true)
        is LessonStep.WriteWord -> s.copy(easier = true)
    }
}
