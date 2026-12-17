package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * Plain-language report for parents, built from the skill memory. Everything here is for
 * grown-ups only (behind the parent lock) and says "May need some support", never a label.
 */
data class SupportNote(val title: String, val example: String, val tip: String, val kind: SkillKind)

data class AreaRow(
    val kind: SkillKind,
    val band: Band,
    val items: Int,
    /** Last 7 days, oldest first: average of how tries went that day (0..1), or null for no practice. */
    val week: List<Float?>,
    val gettingEasier: Boolean,
)

data class WordGroup(val reason: String, val words: List<String>)

/** "From writing" card: what the last writing checks showed, one example per pattern. */
data class WritingSummary(val lastMs: Long, val wordsChecked: Int, val patterns: List<SupportNote>)

data class ParentReport(
    val support: List<SupportNote>,
    val easier: List<String>,
    val areas: List<AreaRow>,
    val wordGroups: List<WordGroup>,
    val daysThisWeek: Int,
    val minutesThisWeek: Int,
    val totalTries: Int,
    val writing: WritingSummary? = null,
) {
    val hasData: Boolean get() = totalTries > 0
}

object ParentReportBuilder {
    /** Bands come from mastery (BKT) with the child's own forgetting [weights] applied. */
    fun build(skills: Map<SkillId, SkillState>, days: Map<Long, Long>, trickyWords: List<String>, nowMs: Long, weights: List<Double> = Forgetting.PRIOR): ParentReport {
        val all = skills.values.toList()
        val eff = all.associateWith { SkillRules.effective(it, nowMs, weights) }

        val support = all.filter { it.tries >= 2 && eff.getValue(it) < 0.6f }
            .sortedWith(compareBy<SkillState> { eff.getValue(it) }.thenByDescending { it.tries })
            .let { dedupeLetters(it) }
            .take(3)
            .map { note(it) }

        val easier = all.filter { it.tries >= 4 && SkillRules.trend(it) >= 0.25f && eff.getValue(it) >= 0.45f }
            .sortedByDescending { SkillRules.trend(it) }
            .take(3)
            .map { "${what(it.id)} is getting easier" }

        val today = nowMs / SkillRules.DAY_MS
        val areas = all.groupBy { it.id.kind }.toSortedMap().map { (kind, list) ->
            val avg = list.map { eff.getValue(it) }.average().toFloat()
            val attempts = list.flatMap { it.history }
            val week = (6 downTo 0).map { back ->
                val d = today - back
                attempts.filter { it.atMs / SkillRules.DAY_MS == d }.map { it.outcome.value }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            }
            AreaRow(kind, SkillRules.band(avg), list.size, week, list.map { SkillRules.trend(it) }.average() >= 0.2)
        }

        val words = WordKey.distinct(trickyWords + all.filter { it.id.kind == SkillKind.WORD }.sortedByDescending { it.tries }.map { it.id.key })
        val groups = words.groupBy { reasonFor(it) }.map { (r, w) -> WordGroup(r, w.take(8)) }.sortedBy { order.indexOf(it.reason) }

        return ParentReport(
            support, easier, areas, groups,
            PracticeStats.daysThisWeek(days, nowMs), PracticeStats.minutesThisWeek(days, nowMs),
            all.sumOf { it.tries },
            writingSummary(all),
        )
    }

    /** Built from attempts whose detail starts with "wrote " (Signals.writing). */
    fun writingSummary(all: List<SkillState>): WritingSummary? {
        val written = all.flatMap { s -> s.history.filter { it.detail?.startsWith("wrote ") == true }.map { s to it } }
        if (written.isEmpty()) return null
        val words = written.filter { it.first.id.kind == SkillKind.WRITE_WORD }
        val patterns = written.filter { (s, a) -> s.id.kind != SkillKind.WRITE_WORD && a.outcome != Outcome.EASY }
            .groupBy { it.first.id }
            .entries.sortedByDescending { it.value.size }
            .take(4)
            .map { (id, list) -> SupportNote(what(id), "Wrote ${list.maxBy { it.second.atMs }.second.detail!!.removePrefix("wrote ")}.", tipFor(id), id.kind) }
        return WritingSummary(written.maxOf { it.second.atMs }, words.size, patterns)
    }

    /** Keep a look-alike pair and drop its single letters, so one problem is not listed twice. */
    private fun dedupeLetters(list: List<SkillState>): List<SkillState> {
        val pairLetters = list.filter { it.id.kind == SkillKind.LOOKALIKE }.flatMap { it.id.key.split('|') }.toSet()
        return list.filterNot { it.id.kind == SkillKind.LETTER_SHAPE && it.id.key in pairLetters }
    }

    fun what(id: SkillId): String = when (id.kind) {
        SkillKind.LOOKALIKE -> "Telling ${id.label} apart"
        SkillKind.LETTER_SHAPE -> "Writing ${id.key}"
        SkillKind.LETTER_SOUND -> "The sound of ${id.key}"
        SkillKind.MATRA -> "Short and long matras ${id.label}"
        SkillKind.WORD -> "Reading \"${id.key}\""
        SkillKind.RHYME -> "Hearing rhymes"
        SkillKind.FIRST_SOUND -> "Hearing first sounds"
        SkillKind.READING_FLOW -> "Keeping their place while reading"
        SkillKind.SPELLING -> when (id.key) {
            "order" -> "Keeping letters in order when writing"
            "reversed" -> "Writing words left to right"
            "silent e" -> "The silent e at the end of words"
            else -> "Spelling the sound \"${id.key.substringBefore('|')}\""
        }
        SkillKind.WRITE_WORD -> "Writing \"${id.key}\""
    }

    private fun note(s: SkillState): SupportNote {
        val recent = s.history.takeLast(6)
        val hard = recent.count { it.outcome.value <= Outcome.HELPED.value }
        val picks = recent.mapNotNull { it.detail }.filter { it.startsWith("picked") }
        val example = when {
            picks.isNotEmpty() -> "${picks.groupingBy { it }.eachCount().maxBy { it.value }.key.replaceFirstChar { it.uppercase() }} in ${picks.size} of the last ${recent.size} tries."
            recent.any { it.detail?.startsWith("wrote ") == true && it.outcome != Outcome.EASY } ->
                "In writing: ${recent.last { it.detail?.startsWith("wrote ") == true && it.outcome != Outcome.EASY }.detail!!.removePrefix("wrote ")}."
            s.id.kind == SkillKind.WORD -> "Asked Ollie for help with it ${s.tries} times."
            else -> "Needed some help in $hard of the last ${recent.size} tries."
        }
        return SupportNote(what(s.id), example, tipFor(s.id), s.id.kind)
    }

    fun tipFor(id: SkillId): String = when (id.kind) {
        SkillKind.LOOKALIKE -> when (id.key) {
            "b|d" -> "Make a 'bed' with both hands: left thumb up is b, right thumb up is d. b has its line first, then the tummy."
            "p|q" -> "Write p and q on two cards. Trace each with a finger and say the sound together."
            "m|w" -> "m has two hills on top, w has two dips at the bottom. Draw hills and valleys together."
            "n|u" -> "n is a little bridge, u is a cup. Turn the card and talk about what changes."
            else -> "Write ${id.label} big on two cards. Trace each with a finger, point to the small stroke that is different, and say the sound."
        }
        SkillKind.LETTER_SHAPE -> "Trace ${id.key} in the air, then on paper, starting at the same place each time."
        SkillKind.LETTER_SOUND -> "Say the sound of ${id.key} and find it on a page together, 2 to 3 times a day."
        SkillKind.MATRA -> "Clap once for a short sound (${id.key.substringBefore('|')}), hold the clap for a long one (${id.key.substringAfter('|')}). Find both in a book."
        SkillKind.WORD -> "Read the word together slowly, part by part, then point to it in the book."
        SkillKind.RHYME -> "Play rhyme games on the way to school: cat, hat, mat…"
        SkillKind.FIRST_SOUND -> "Play 'I spy something that starts with…' using sounds, not letter names."
        SkillKind.READING_FLOW -> "Let them follow the line with a finger or a bookmark; 1.5x line spacing helps."
        SkillKind.SPELLING -> when (id.key) {
            "order", "reversed" -> "Say the word slowly and tap one finger per sound, then write one letter per tap."
            else -> "Make a small list of words with \"${id.key.substringBefore('|')}\" and spot them in a book together."
        }
        SkillKind.WRITE_WORD -> "Say the word, write it together in big letters, then let them write it once alone."
    }

    private val order = listOf("Long and short matras", "Joined letters (conjuncts)", "Look-alike letters", "Long words", "Other words")

    /** b/d/p/q and the Hindi look-alikes; m/w and n/u are too common to explain a word. */
    private val reversalLetters = setOf("b", "d", "p", "q") + Lookalikes.map.keys.filter { Lookalikes.langOf(it) == Lang.HINDI }

    fun reasonFor(word: String): String {
        val hindi = Lookalikes.langOf(word) == Lang.HINDI
        return when {
            hindi && MatraPairs.inWord(word).isNotEmpty() -> "Long and short matras"
            hindi && '्' in word -> "Joined letters (conjuncts)"
            word.any { it.toString() in reversalLetters } -> "Look-alike letters"
            word.length >= 7 -> "Long words"
            else -> "Other words"
        }
    }
}

/** Adds the top practice-based support areas to the teacher card (the QR stays short). */
object TeacherCardExtras {
    fun tips(report: ParentReport, baseTips: List<String>): List<String> =
        (report.support.take(2).map { "Extra practice: ${it.title.replaceFirstChar { c -> c.lowercase() }}." } +
            report.writing?.patterns.orEmpty().take(1).map { "In writing: ${it.title.replaceFirstChar { c -> c.lowercase() }} (${it.example.removePrefix("Wrote ").removeSuffix(".")})." } +
            baseTips).distinct().take(3)
}
