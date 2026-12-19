package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import kotlin.math.abs
import kotlin.random.Random

/** Activity type names, stored with each lesson try so the chooser can credit the one that helped. */
object Activity {
    const val TRACE = "trace"
    const val SPOT = "spot"
    const val SPOT_WORD = "spot_word"
    const val HEAR_FIND = "hear_find"
    const val FIRST_SOUND = "first_sound"
    const val MATRA = "matra"
    const val MATRA_WORD = "matra_word"
    const val BUILD = "build"
    const val WRITE = "write"
    const val RHYME = "rhyme"
}

/** Why the planner picked a step. Shown to parents on the "Next lesson" card, never to the child. */
enum class PickReason { TRICKY, GETTING_THERE, FADING, REVIEW, NEW, FROM_BOOK }

/** One step of a "Today with Ollie" lesson. [easier] = Ollie shows it first and there are fewer choices. */
sealed interface LessonStep {
    val skill: SkillId
    val easier: Boolean
    val reason: PickReason
    val activity: String

    /** Trace a letter (Letter Trace card). */
    data class Trace(override val skill: SkillId, override val easier: Boolean, override val reason: PickReason = PickReason.NEW) : LessonStep {
        override val activity: String get() = Activity.TRACE
    }

    /**
     * "Find b": pick the letter from look-alikes. With [word] it is "spot the look-alike" in a
     * real word: [prompt] shows the word with the letter left out ("_ed").
     */
    data class Spot(
        override val skill: SkillId, val target: String, val options: List<String>, override val easier: Boolean,
        val word: String? = null, val prompt: String? = null, override val reason: PickReason = PickReason.NEW,
    ) : LessonStep {
        override val activity: String get() = if (word == null) Activity.SPOT else Activity.SPOT_WORD
    }

    /** Hear a letter's sound and pick it. */
    data class HearFind(override val skill: SkillId, val target: String, val options: List<String>, override val easier: Boolean, override val reason: PickReason = PickReason.NEW) : LessonStep {
        override val activity: String get() = Activity.HEAR_FIND
    }

    /** First sound: hear [word] and pick the letter it starts with ([target]). */
    data class FirstSound(override val skill: SkillId, val word: String, val target: String, val options: List<String>, override val easier: Boolean, override val reason: PickReason = PickReason.NEW) : LessonStep {
        override val activity: String get() = Activity.FIRST_SOUND
    }

    /**
     * Hear कि or की and pick the matching one. With [word] it is "pick the matra in a real word":
     * [prompt] shows the word with that syllable left out ("पा_"), and [target] is its real spelling.
     */
    data class Matra(
        override val skill: SkillId, val target: String, val options: List<String>, override val easier: Boolean,
        val word: String? = null, val prompt: String? = null, override val reason: PickReason = PickReason.NEW,
    ) : LessonStep {
        override val activity: String get() = if (word == null) Activity.MATRA else Activity.MATRA_WORD
    }

    /** Rhyme: hear [word] and pick the word that rhymes with it ([target]). */
    data class Rhyme(override val skill: SkillId, val word: String, val target: String, val options: List<String>, override val easier: Boolean, override val reason: PickReason = PickReason.NEW) : LessonStep {
        override val activity: String get() = Activity.RHYME
    }

    /** Tap a word's syllables in order (the screen splits the word with the decoder). */
    data class BuildWord(override val skill: SkillId, val word: String, override val easier: Boolean, override val reason: PickReason = PickReason.NEW) : LessonStep {
        override val activity: String get() = Activity.BUILD
    }

    /** Ollie says [word]; the child writes it on the screen ("Write what you hear"). */
    data class WriteWord(override val skill: SkillId, val word: String, override val easier: Boolean, override val reason: PickReason = PickReason.NEW) : LessonStep {
        override val activity: String get() = Activity.WRITE
    }
}

/**
 * Builds a short lesson from the skill memory and the child's learned model (plan section D):
 *
 *  - Items: about 60 % weak items (mastery not reached yet) that are due, 30 % review of
 *    mastered items whose predicted recall (half-life regression) has dropped, and one new item
 *    when the child is doing well.
 *  - Activity: per skill kind, Thompson sampling over the activity types that fit the item,
 *    credited when the child did better on that item the next time.
 *  - Difficulty: number of choices and "Ollie shows it first" are set so the predicted chance of
 *    getting it right first time (from BKT mastery) is about [TARGET_SUCCESS].
 *
 * Pure and seeded, so plans are unit-tested and the parent card can preview the next lesson.
 */
object LessonPlanner {
    const val SIZE = 8
    const val TARGET_SUCCESS = 0.75

    /**
     * Seed for the next lesson: changes with the day and with every recorded try, so the parent
     * card's preview and the lesson the child then starts are the same plan.
     */
    fun seedFor(skills: Map<SkillId, SkillState>, nowMs: Long): Long =
        (nowMs / SkillRules.DAY_MS) * 100_003L + skills.values.sumOf { it.tries }

    fun plan(
        skills: Map<SkillId, SkillState>,
        langs: Set<Lang>,
        nowMs: Long,
        seed: Long,
        size: Int = SIZE,
        model: LearnerModel = LearnerModel.DEFAULT,
        bookWords: List<String> = emptyList(),
        check: (String, Lang) -> String? = { word, _ -> word },
    ): List<LessonStep> {
        val rnd = Random(seed)
        val w = model.weights
        // Only correct spellings are taught: a word skill read from a child's own writing
        // ("liek") is left out, and the word it was meant to be ("like") comes in as new.
        fun spelledRight(id: SkillId) = id.kind != SkillKind.WORD || check(id.key, id.lang) == id.key
        val usable = skills.values.filter { it.id.lang in langs && it.id.kind in TEACHABLE && spelledRight(it.id) }
        val meant = skills.keys.filter { it.lang in langs && it.kind == SkillKind.WORD && !spelledRight(it) }
            .mapNotNull { id -> check(id.key, id.lang)?.let { SkillId(SkillKind.WORD, it, id.lang) } }
        val eff = usable.associateWith { SkillRules.effective(it, nowMs, w) }

        // Due = weak now, or predicted recall has dropped to the review point. Weak vs review is
        // decided by mastery at the last try, so a mastered item is not "weak" after one day's fade.
        val due = usable.filter { SkillRules.isDue(it, nowMs, w) }
        val weak = due.filter { it.strength < MASTERED }.sortedBy { eff.getValue(it) }
        val review = due.filter { it.strength >= MASTERED }.sortedBy { it.lastMs }
        val recent = usable.flatMap { it.history }.sortedBy { it.atMs }.takeLast(8).map { it.outcome.value }
        val doingWell = recent.isEmpty() || recent.average() >= 0.55

        val picked = LinkedHashMap<SkillId, PickReason>()
        fun pick(id: SkillId, r: PickReason) { if (id !in picked) picked[id] = r }
        weak.take((size * 0.6).toInt().coerceAtLeast(1)).forEach { pick(it.id, weakReason(it, nowMs)) }
        review.take((size * 0.3).toInt().coerceAtLeast(1)).forEach { pick(it.id, reviewReason(it, nowMs)) }
        // New items: one when doing well; more when the memory is still nearly empty.
        val newCount = when {
            usable.size < 6 -> size - picked.size
            doingWell -> 1
            else -> 0
        }
        val fresh = (meant + langs.flatMap { Curriculum.newItems(it) }).distinct().filter { it !in skills.keys }
        // The language with fewer items so far goes first, so one new item a day takes turns
        // between Hindi and English instead of always coming from the same one.
        val langOrder = langs.sortedWith(compareBy<Lang> { l -> usable.count { it.id.lang == l } }.thenBy { it.ordinal })
        interleaveByLang(fresh, langOrder).take(newCount).forEach { pick(it, PickReason.NEW) }
        // Still short: more weak items, then the least recently practised.
        weak.forEach { if (picked.size < size) pick(it.id, weakReason(it, nowMs)) }
        usable.sortedBy { it.lastMs }.forEach { if (picked.size < size) pick(it.id, reviewReason(it, nowMs)) }
        if (picked.size < size) interleaveByLang(fresh, langOrder).forEach { if (picked.size < size) pick(it, PickReason.NEW) }

        val words = WordSource(skills, bookWords, check)
        val steps = picked.entries.take(size).map { (id, reason) ->
            val s = skills[id]
            val r = if (id.kind == SkillKind.WORD && (s?.lens ?: 0) > 0 && reason != PickReason.NEW) PickReason.FROM_BOOK else reason
            stepFor(id, s, rnd, model, words, nowMs, r)
        }
        return spread(steps, review.map { it.id }.toSet())
    }

    private val TEACHABLE = setOf(
        SkillKind.LETTER_SHAPE, SkillKind.LOOKALIKE, SkillKind.LETTER_SOUND, SkillKind.MATRA, SkillKind.WORD,
        SkillKind.SPELLING, SkillKind.WRITE_WORD, SkillKind.RHYME, SkillKind.FIRST_SOUND,
    )

    /** Mastery (BKT) at or above this counts as learned: the item then only comes back for review. */
    const val MASTERED = 0.75f

    /** Tricky = it needed help this week; otherwise it is still being learned. */
    private fun weakReason(s: SkillState, nowMs: Long): PickReason =
        if (s.history.any { nowMs - it.atMs <= 7 * SkillRules.DAY_MS && it.outcome.value <= Outcome.HELPED.value }) PickReason.TRICKY else PickReason.GETTING_THERE

    /** Not practised for a few days = fading; otherwise a short check. */
    private fun reviewReason(s: SkillState, nowMs: Long): PickReason =
        if (nowMs - s.lastMs >= 3 * SkillRules.DAY_MS) PickReason.FADING else PickReason.REVIEW

    /** True when the last two tries both needed help: show it first and offer fewer choices. */
    fun needsEasier(s: SkillState?): Boolean {
        val h = s?.history ?: return false
        return h.size >= 2 && h.takeLast(2).all { it.outcome.value <= Outcome.HELPED.value }
    }

    data class Difficulty(val choices: Int?, val easier: Boolean)

    /**
     * The setting whose predicted first-try success is closest to [TARGET_SUCCESS]; on a tie the
     * harder one. [maxChoices] null = not a pick activity (only "easier" can change).
     */
    fun difficulty(known: Double, s: SkillState?, maxChoices: Int?): Difficulty {
        if (needsEasier(s)) return Difficulty(maxChoices?.let { 2 }, true)
        // Tracing, building and writing have no choices to tune: only "Ollie shows it first".
        val options = buildList {
            if (maxChoices == null) add(Difficulty(null, false)) else for (n in maxChoices downTo 2) add(Difficulty(n, false))
            add(Difficulty(maxChoices?.let { 2 }, true))
        }
        return options.minBy { abs(Mastery.predictSuccess(known, it.choices, it.easier) - TARGET_SUCCESS) }
    }

    /** Activity types that fit this item (the chooser picks one). */
    fun candidates(id: SkillId, words: WordSource): List<String> = when (id.kind) {
        SkillKind.LOOKALIKE -> listOf(Activity.SPOT) + listOfNotNull(Activity.SPOT_WORD.takeIf { words.forLookalike(id, id.key.split('|')[0]) != null || words.forLookalike(id, id.key.split('|').getOrElse(1) { "" }) != null })
        SkillKind.LETTER_SOUND -> listOf(Activity.HEAR_FIND) + listOfNotNull(Activity.FIRST_SOUND.takeIf { words.startingWith(id.key, id.lang).isNotEmpty() })
        SkillKind.MATRA -> listOf(Activity.MATRA) + listOfNotNull(Activity.MATRA_WORD.takeIf { words.withMatra(id.key).isNotEmpty() })
        SkillKind.WORD -> listOf(Activity.BUILD, Activity.WRITE)
        SkillKind.WRITE_WORD -> listOf(Activity.WRITE)
        SkillKind.RHYME -> listOf(Activity.RHYME)
        SkillKind.FIRST_SOUND -> listOf(Activity.FIRST_SOUND)
        SkillKind.SPELLING -> listOf(if (id.key == "order" || id.key == "reversed") Activity.BUILD else Activity.WRITE)
        // Letter Trace is English only for now; a Hindi letter shape is practised by finding it.
        else -> listOf(if (id.lang == Lang.HINDI) Activity.HEAR_FIND else Activity.TRACE)
    }

    fun stepFor(
        id: SkillId,
        s: SkillState?,
        rnd: Random,
        model: LearnerModel = LearnerModel.DEFAULT,
        words: WordSource = WordSource(emptyMap(), emptyList()),
        nowMs: Long = s?.lastMs ?: 0L,
        reason: PickReason = PickReason.NEW,
    ): LessonStep {
        val known = s?.let { SkillRules.effective(it, nowMs, model.weights).toDouble() } ?: SkillState.new(id, 0).strength.toDouble()
        val activity = ActivityArms.choose(model.arms, id.kind, candidates(id, words), rnd)
        fun pickLevel(max: Int) = difficulty(known, s, max)
        val free = difficulty(known, s, null).easier
        return when (activity) {
            Activity.SPOT, Activity.SPOT_WORD -> {
                val (a, b) = id.key.split('|').let { p -> p[0] to p.getOrElse(1) { p[0] } }
                var target = if (rnd.nextBoolean()) a else b
                var word: String? = null
                if (activity == Activity.SPOT_WORD) {
                    word = words.forLookalike(id, target, rnd) ?: run { target = if (target == a) b else a; words.forLookalike(id, target, rnd) }
                }
                val lvl = pickLevel(4)
                LessonStep.Spot(
                    id, target, choices(target, listOf(if (target == a) b else a), id.lang, lvl.choices!!, rnd), lvl.easier,
                    word, word?.let { blankOut(it, it.indexOf(target), target.length) }, reason,
                )
            }
            Activity.FIRST_SOUND -> {
                val word: String
                val target: String
                if (id.kind == SkillKind.LETTER_SOUND) {
                    target = id.key
                    word = words.startingWith(target, id.lang).let { it[rnd.nextInt(it.size)] }
                } else {
                    val pool = words.all(id.lang).filter { GradeWords.firstLetter(it, id.lang) != null }
                    word = pool[rnd.nextInt(pool.size)]
                    target = GradeWords.firstLetter(word, id.lang)!!
                }
                val lvl = pickLevel(4)
                LessonStep.FirstSound(id, word, target, choices(target, listOfNotNull(Lookalikes.map[target]), id.lang, lvl.choices!!, rnd), lvl.easier, reason)
            }
            Activity.HEAR_FIND -> {
                val lvl = pickLevel(4)
                LessonStep.HearFind(id, id.key, choices(id.key, listOfNotNull(Lookalikes.map[id.key]), id.lang, lvl.choices!!, rnd), lvl.easier, reason)
            }
            Activity.MATRA, Activity.MATRA_WORD -> {
                val (short, long) = id.key.split('|').let { p -> p[0] to p.getOrElse(1) { p[0] } }
                val lvl = pickLevel(2)
                val word = if (activity == Activity.MATRA_WORD) words.withMatra(id.key).let { it[rnd.nextInt(it.size)] } else null
                if (word != null) {
                    val (at, c) = GradeWords.matraSlot(word, id.key)!!
                    val target = word.substring(at, at + 2)
                    LessonStep.Matra(id, target, listOf(c + short, c + long).shuffled(rnd), lvl.easier, word, blankOut(word, at, 2), reason)
                } else {
                    val c = Curriculum.matraCarriers[rnd.nextInt(Curriculum.matraCarriers.size)]
                    val target = c + if (rnd.nextBoolean()) short else long
                    LessonStep.Matra(id, target, listOf(c + short, c + long).shuffled(rnd), lvl.easier, reason = reason)
                }
            }
            Activity.RHYME -> {
                val families = GradeWords.rhymes[id.lang].orEmpty()
                val family = families[rnd.nextInt(families.size)].shuffled(rnd)
                val lvl = pickLevel(3)
                val others = families.filter { it.toSet() != family.toSet() }.flatten().shuffled(rnd)
                val opts = (listOf(family[1]) + others.take(lvl.choices!! - 1)).shuffled(rnd)
                LessonStep.Rhyme(id, family[0], family[1], opts, lvl.easier, reason)
            }
            Activity.BUILD -> LessonStep.BuildWord(id, if (id.kind == SkillKind.SPELLING) spellingWord(id, rnd, words) else id.key, free, reason)
            Activity.WRITE -> LessonStep.WriteWord(id, if (id.kind == SkillKind.SPELLING) spellingWord(id, rnd, words) else id.key, free, reason)
            else -> LessonStep.Trace(SkillId(SkillKind.LETTER_SHAPE, id.key, id.lang), free, reason)
        }
    }

    /**
     * Letter order and back-to-front words: a word to put in order (Build the word).
     * Sounds-like spellings: a word that has the spelling ("ph|f" -> phone).
     */
    private fun spellingWord(id: SkillId, rnd: Random, words: WordSource): String = when (id.key) {
        "order", "reversed" -> words.all(id.lang).filter { it.length in 3..6 }.let { it[rnd.nextInt(it.size)] }
        else -> {
            val pool = Curriculum.soundWords[id.key.substringBefore('|')] ?: Curriculum.starterWords[id.lang].orEmpty()
            pool[rnd.nextInt(pool.size)]
        }
    }

    /** [word] with [len] characters at [at] shown as a gap. */
    private fun blankOut(word: String, at: Int, len: Int): String =
        if (at < 0) word else word.substring(0, at) + "_" + word.substring((at + len).coerceAtMost(word.length))

    /** [target] plus [near] look-alikes, then random letters of the same language, shuffled. */
    private fun choices(target: String, near: List<String>, lang: Lang, n: Int, rnd: Random): List<String> {
        val out = LinkedHashSet<String>().apply { add(target); near.forEach { add(it) } }
        val pool = (Lookalikes.map.keys.filter { Lookalikes.langOf(it) == lang } + Curriculum.letters(lang)).distinct().shuffled(rnd)
        for (p in pool) { if (out.size >= n) break; out += p }
        return out.take(n).shuffled(rnd)
    }

    private fun interleaveByLang(items: List<SkillId>, langs: Collection<Lang>): List<SkillId> {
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
 * Words for the lesson templates, the child's own first: words they asked about in the lens and
 * their tricky words, then the bundled Class 1 to 3 list.
 */
class WordSource(
    skills: Map<SkillId, SkillState>,
    bookWords: List<String>,
    check: (String, Lang) -> String? = { word, _ -> word },
) {
    private val own: Map<Lang, List<String>> = Lang.entries.associateWith { lang ->
        (skills.values.filter { it.id.kind == SkillKind.WORD && it.id.lang == lang }.sortedByDescending { it.lens * 2 + it.hard + it.helped }.map { it.id.key } +
            bookWords.filter { Lookalikes.langOf(it) == lang })
            .map { if (lang == Lang.ENGLISH) it.lowercase() else it }
            .filter { w -> w.isNotBlank() && w.none { it.isWhitespace() || it.isDigit() || it in ".,;:!?'\"()-" } }
            .mapNotNull { check(it, lang) }
            .distinct()
    }

    fun all(lang: Lang): List<String> = (own.getValue(lang) + GradeWords.words(lang)).distinct()

    /** Own words that fit, else bundled ones. */
    private fun fitting(lang: Lang, ok: (String) -> Boolean): List<String> =
        own.getValue(lang).filter(ok).ifEmpty { GradeWords.words(lang).filter(ok) }

    fun startingWith(letter: String, lang: Lang): List<String> = fitting(lang) { GradeWords.firstLetter(it, lang) == letter }

    /**
     * Words with a syllable of [pair] that can be left out. The left-out syllable (in either
     * spelling) must not appear again in the word: in दीदी the second दी would give the answer away.
     */
    fun withMatra(pair: String): List<String> = fitting(Lang.HINDI) { w ->
        val (at, c) = GradeWords.matraSlot(w, pair) ?: return@fitting false
        val rest = w.substring(0, at) + w.substring(at + 2)
        pair.split('|').none { m -> (c + m) in rest }
    }

    /**
     * A word with [letter] in it but not its look-alike partner, so the gap has one clear answer.
     * The letter appears only once, so the rest of the word never shows it ("dad" would read "_ad").
     * In Hindi the letter must stand alone, not be half of a conjunct (वर्षा has ष joined to र).
     */
    fun forLookalike(id: SkillId, letter: String, rnd: Random? = null): String? {
        if (letter.isEmpty()) return null
        val other = id.key.split('|').firstOrNull { it != letter } ?: return null
        val pool = fitting(id.lang) { w ->
            val at = w.indexOf(letter)
            at >= 0 && at == w.lastIndexOf(letter) && other !in w && (id.lang == Lang.ENGLISH || (w.getOrNull(at + letter.length) != '्' && w.getOrNull(at - 1) != '्'))
        }
        if (pool.isEmpty()) return null
        return if (rnd == null) pool.first() else pool[rnd.nextInt(pool.size)]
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

    private fun <T> fewer(options: List<T>, target: T): List<T> =
        options.filter { it == target }.plus(options.filter { it != target }.take(1)).shuffled()

    private fun easierCopy(s: LessonStep): LessonStep = when (s) {
        is LessonStep.Trace -> s.copy(easier = true)
        is LessonStep.Spot -> s.copy(options = fewer(s.options, s.target), easier = true)
        is LessonStep.HearFind -> s.copy(options = fewer(s.options, s.target), easier = true)
        is LessonStep.FirstSound -> s.copy(options = fewer(s.options, s.target), easier = true)
        is LessonStep.Rhyme -> s.copy(options = fewer(s.options, s.target), easier = true)
        is LessonStep.Matra -> s.copy(easier = true)
        is LessonStep.BuildWord -> s.copy(easier = true)
        is LessonStep.WriteWord -> s.copy(easier = true)
    }
}
