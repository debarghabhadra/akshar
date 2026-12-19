package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * The numbers behind the parent report's charts (Debargha, 2026-12-19: "more data, in a visual
 * form, so parents understand better"). Pure Kotlin, built from the skill memory, practice
 * minutes and the daily log. Parents only; nothing here is shown to the child.
 */
data class WeekCompare(val thisWeek: Int, val lastWeek: Int)

/** Share of tries done without help (0..100), or null with no tries. */
data class SmoothCompare(val thisWeek: Int?, val lastWeek: Int?)

data class FeatureCount(val feature: Feature, val tries: Int)

/** One area: average mastery now and at the start of the comparison ([then] null if too early). */
data class AreaChange(val kind: SkillKind, val now: Float, val then: Float?) {
    val band: Band get() = SkillRules.band(now)
}

/** One letter on the letter grid; [band] null when not practised yet. */
data class LetterCell(val letter: String, val band: Band?)

/** A word from the book Ollie helped with: [asked] per try, oldest first (true = asked Ollie). */
data class WordTrail(val word: String, val lang: Lang, val asked: List<Boolean>, val status: WordStatus)

enum class WordStatus(val parentText: String) { ALONE("Reading alone"), EASIER("Getting easier"), ASKING("Still asking") }

/**
 * One Silent Reading: reading time, words a minute (null when too short to say) and how often the
 * eyes left the page. Lines kept and look-backs are not measured, so they are not shown.
 */
data class SilentPage(val words: Int, val seconds: Int, val wordsPerMinute: Int?, val lookAways: Int)

data class ProgressCharts(
    val days: WeekCompare,
    val minutes: WeekCompare,
    val smooth: SmoothCompare,
    /** Minutes per day for 4 weeks, Monday first, oldest week first; -1 for days still to come. */
    val calendar: List<Long>,
    val features: List<FeatureCount>,
    val areas: List<AreaChange>,
    /** How many days back [AreaChange.then] is (up to 28), or 0 when there is nothing to compare yet. */
    val thenDaysAgo: Int,
    val letters: Map<Lang, List<LetterCell>>,
    /** Share done without help per week, last 6 weeks, oldest first (null = no practice that week). */
    val weeklySmooth: List<Int?>,
    /** Epoch day each of [weeklySmooth]'s weeks starts on (Monday). */
    val weekStarts: List<Long>,
    val words: List<WordTrail>,
    val silent: List<SilentPage>,
)

object ProgressChartsBuilder {
    private const val DAY = SkillRules.DAY_MS

    /** Monday of the week [day] is in (epoch day 0 was a Thursday). */
    fun mondayOf(day: Long): Long = day - Math.floorMod(day + 3, 7L)

    fun build(
        skills: Map<SkillId, SkillState>,
        days: Map<Long, Long>,
        log: Map<Long, DayStats>,
        nowMs: Long,
        weights: List<Double> = Forgetting.PRIOR,
    ): ProgressCharts {
        val all = skills.values.toList()
        val today = nowMs / DAY
        val thisMonday = mondayOf(today)
        val attempts = all.flatMap { s -> s.history.map { s to it } }

        // Tries per day: the daily log where it exists, else what the skill history still holds.
        fun stats(day: Long): DayStats = log[day] ?: attempts.filter { it.second.atMs / DAY == day }.fold(DayStats()) { acc, (s, a) ->
            acc.add(Feature.of(s.id, a.activity, a.detail, Evidence.NONE).name, a.outcome, s.id.kind, 0f).copy(areas = emptyMap())
        }
        fun range(from: Long, to: Long) = (from..to).map { stats(it) }
        fun pct(list: List<DayStats>): Int? {
            val t = list.sumOf { it.tries }
            return if (t == 0) null else Math.round(100.0 * list.sumOf { it.smooth } / t).toInt()
        }

        val thisWeek = range(today - 6, today)
        val lastWeek = range(today - 13, today - 7)
        fun daysIn(from: Long, to: Long) = days.count { (d, ms) -> ms > 0 && d in from..to }
        fun minutesIn(from: Long, to: Long): Int {
            val ms = days.filterKeys { it in from..to }.values.sum()
            return if (ms <= 0) 0 else maxOf(1, Math.round(ms / 60_000.0).toInt())
        }

        val calStart = thisMonday - 21
        val calendar = (calStart until calStart + 28).map { d -> if (d > today) -1L else days[d] ?: 0L }

        val features = thisWeek.flatMap { it.features.entries }
            .groupBy({ it.key }, { it.value }).mapNotNull { (k, v) -> Feature.parse(k)?.let { FeatureCount(it, v.sum()) } }
            .filter { it.tries > 0 }.sortedByDescending { it.tries }

        // Areas: mastery now (with forgetting) against the area's level about 4 weeks ago.
        val firstLogDay = log.keys.minOrNull()
        val thenDay = firstLogDay?.let { maxOf(it, today - 28) }
        val thenDaysAgo = if (thenDay == null || today - thenDay < 7) 0 else (today - thenDay).toInt()
        val areas = all.groupBy { it.id.kind }.toSortedMap().map { (kind, list) ->
            val now = list.map { SkillRules.effective(it, nowMs, weights) }.average().toFloat()
            val then = if (thenDaysAgo == 0) null else {
                val sorted = log.toSortedMap()
                (sorted.headMap(thenDay!! + 1).values.lastOrNull { kind in it.areas } ?: sorted.values.firstOrNull { kind in it.areas })?.areas?.get(kind)
            }
            AreaChange(kind, now, then)
        }

        val letters = mapOf(Lang.ENGLISH to letterCells(ENGLISH, Lang.ENGLISH, all, nowMs, weights), Lang.HINDI to letterCells(HINDI, Lang.HINDI, all, nowMs, weights))

        val weekStarts = (5 downTo 0).map { thisMonday - 7L * it }
        val weeklySmooth = weekStarts.map { m -> pct(range(m, minOf(m + 6, today))) }

        val words = all.filter { it.id.kind == SkillKind.WORD && it.history.isNotEmpty() }
            .sortedWith(compareByDescending<SkillState> { it.history.size }.thenByDescending { it.lastMs })
            .take(5)
            .map { s ->
                val asked = s.history.map { !it.outcome.smooth }
                val status = when {
                    asked.takeLast(2).size == 2 && asked.takeLast(2).none { it } -> WordStatus.ALONE
                    asked.size >= 3 && asked.takeLast(asked.size / 2).count { it } < asked.take(asked.size - asked.size / 2).count { it } -> WordStatus.EASIER
                    else -> WordStatus.ASKING
                }
                WordTrail(s.id.key, s.id.lang, asked, status)
            }

        val silent = all.filter { it.id.kind == SkillKind.READING_FLOW }.flatMap { it.history }.sortedBy { it.atMs }
            .mapNotNull { a -> parseSilent(a.detail) }.takeLast(6)

        return ProgressCharts(
            days = WeekCompare(daysIn(today - 6, today), daysIn(today - 13, today - 7)),
            minutes = WeekCompare(minutesIn(today - 6, today), minutesIn(today - 13, today - 7)),
            smooth = SmoothCompare(pct(thisWeek), pct(lastWeek)),
            calendar = calendar,
            features = features,
            areas = areas,
            thenDaysAgo = thenDaysAgo,
            letters = letters,
            weeklySmooth = weeklySmooth,
            weekStarts = weekStarts,
            words = words,
            silent = silent,
        )
    }

    private val silentRx = Regex("read (\\d+) words in (\\d+) s, (?:(\\d+) words a minute, )?looked away (\\d+)")

    /**
     * Reads "read 48 words in 40 s, 72 words a minute, looked away 1". Older readings that claimed
     * lines kept and look-backs ("followed 9 of 10 lines, looked back 2") are skipped.
     */
    fun parseSilent(detail: String?): SilentPage? {
        val m = silentRx.find(detail ?: return null) ?: return null
        val (w, s, wpm, away) = m.destructured
        return SilentPage(w.toInt(), s.toInt(), wpm.toIntOrNull(), away.toInt())
    }

    val ENGLISH = ('a'..'z').map { it.toString() }
    val HINDI = listOf(
        "अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ", "औ",
        "क", "ख", "ग", "घ", "च", "छ", "ज", "झ", "ट", "ठ", "ड", "ढ", "ण",
        "त", "थ", "द", "ध", "न", "प", "फ", "ब", "भ", "म", "य", "र", "ल", "व", "श", "ष", "स", "ह",
    )

    /** A letter's band from its shape and sound items, and any look-alike pair it is in. */
    private fun letterCells(letters: List<String>, lang: Lang, all: List<SkillState>, nowMs: Long, weights: List<Double>): List<LetterCell> {
        val mine = all.filter { it.id.lang == lang && it.id.kind in setOf(SkillKind.LETTER_SHAPE, SkillKind.LETTER_SOUND, SkillKind.LOOKALIKE) && it.tries > 0 }
        return letters.map { l ->
            val items = mine.filter { s -> if (s.id.kind == SkillKind.LOOKALIKE) l in s.id.key.split('|') else s.id.key == l }
            LetterCell(l, if (items.isEmpty()) null else SkillRules.band(items.map { SkillRules.effective(it, nowMs, weights) }.average().toFloat()))
        }
    }

    /**
     * One warm sentence for the top of the report, from what changed. Never a label; [name] is
     * the child's first name.
     */
    fun summary(c: ProgressCharts, report: ParentReport, name: String): String {
        if (!report.hasData) return "When $name starts practising, this page shows how it is going."
        val parts = mutableListOf<String>()
        val d = c.days.thisWeek
        parts += when {
            d == 0 -> "No practice yet this week."
            d >= 4 -> "A good week. $name practised on $d days."
            d == 1 -> "$name practised on 1 day this week."
            else -> "$name practised on $d days this week."
        }
        report.easier.firstOrNull()?.let { parts += "${it.replaceFirstChar { ch -> ch.uppercase() }}." }
        val alone = c.words.count { it.status == WordStatus.ALONE }
        if (alone > 0) parts += if (alone == 1) "One book word is now read without help." else "$alone book words are now read without help."
        return parts.joinToString(" ")
    }
}
