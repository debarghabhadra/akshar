package com.aksharlens.data.progress

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningItem
import com.aksharlens.core.contracts.ScreeningRound

/** Letters children commonly mix up, both ways round (shared by Letter Trace and the games). */
object Lookalikes {
    val pairs: List<Pair<String, String>> = listOf(
        "b" to "d", "p" to "q", "m" to "w", "n" to "u",
        "घ" to "ध", "भ" to "म", "ब" to "व", "प" to "ष", "थ" to "य",
    )
    val map: Map<String, String> = pairs.flatMap { (a, b) -> listOf(a to b, b to a) }.toMap()

    /** Stable pair key, e.g. "b|d" for both b and d. */
    fun pairKey(a: String, b: String): String = pairs.firstOrNull { (x, y) -> (x == a && y == b) || (x == b && y == a) }?.let { "${it.first}|${it.second}" } ?: "$a|$b"

    fun langOf(letter: String): Lang = if (letter.any { it in 'ऀ'..'ॿ' }) Lang.HINDI else Lang.ENGLISH
}

/** Hindi matra pairs that sound or look close (short vs long). */
object MatraPairs {
    val pairs: List<Pair<String, String>> = listOf("ि" to "ी", "ु" to "ू", "े" to "ै", "ो" to "ौ")
    fun key(p: Pair<String, String>) = "${p.first}|${p.second}"

    /** Matra pairs that appear in [word]. */
    fun inWord(word: String): List<String> = pairs.filter { (a, b) -> a in word || b in word }.map(::key)
}

/**
 * One thing to remember: which skill, how it went, and an optional parent-facing detail.
 * [evidence] feeds the learning model (response time, replays, choices, lens asks...);
 * [activity] names the lesson activity when the try came from Today with Ollie.
 */
data class Signal(
    val id: SkillId,
    val outcome: Outcome,
    val detail: String? = null,
    val evidence: Evidence = Evidence.NONE,
    val activity: String? = null,
)

/**
 * Turns what the child did in each activity into skill signals. Pure, so every mapping is
 * unit-tested. Nothing here is ever shown to the child.
 */
object Signals {
    /** Detail of a Live Lens ask (also used to rebuild lens counts from old files). */
    const val LENS_DETAIL = "asked Ollie in the lens"

    /** Letter Trace finished (or left after trying). */
    fun trace(letter: String, lang: Lang, completed: Boolean, hints: Int, showMeReplays: Int, offLetterFraction: Float, coverage: Float): List<Signal> {
        val outcome = when {
            !completed && coverage < 0.3f -> Outcome.STRUGGLED
            !completed -> Outcome.HELPED
            hints > 0 || showMeReplays > 0 || offLetterFraction > 0.35f -> Outcome.HELPED
            offLetterFraction > 0.15f -> Outcome.OK
            else -> Outcome.EASY
        }
        val detail = when {
            !completed -> "moved on before finishing"
            hints > 0 -> "needed the start-dot hint"
            showMeReplays > 0 -> "watched Ollie's pen again"
            offLetterFraction > 0.35f -> "tracing wandered off the letter"
            else -> null
        }
        return listOf(Signal(SkillId(SkillKind.LETTER_SHAPE, letter, lang), outcome, detail, Evidence(replays = showMeReplays, hints = hints)))
    }

    /** One Quick Check answer (same "Nice listening!" for the child whatever happens). */
    fun quickCheck(item: ScreeningItem, r: ItemResponse): List<Signal> {
        val expected = item.options.firstOrNull { it.id == item.expectedOptionId }?.label ?: return emptyList()
        val chosen = item.options.firstOrNull { it.id == r.chosenOptionId }?.label
        val outcome = when {
            !r.matchedExpected -> Outcome.STRUGGLED
            r.replays >= 2 -> Outcome.HELPED
            r.replays == 1 || r.responseMs > 6000 -> Outcome.OK
            else -> Outcome.EASY
        }
        val out = mutableListOf<Signal>()
        val detail = if (!r.matchedExpected && chosen != null) "picked $chosen for $expected" else null
        val ev = Evidence(responseMs = r.responseMs, replays = r.replays, choices = item.options.size)
        out += when (item.round) {
            ScreeningRound.LETTER_NAMING -> Signal(SkillId(SkillKind.LETTER_SOUND, expected, item.lang), outcome, detail, ev)
            ScreeningRound.RHYME -> Signal(SkillId(SkillKind.RHYME, "rhyme", item.lang), outcome, detail, ev)
            ScreeningRound.SOUND_MATCH -> Signal(SkillId(SkillKind.FIRST_SOUND, "first sound", item.lang), outcome, detail, ev)
        }
        if (chosen != null && !r.matchedExpected && Lookalikes.map[expected] == chosen) {
            out += Signal(SkillId(SkillKind.LOOKALIKE, Lookalikes.pairKey(expected, chosen), item.lang), Outcome.STRUGGLED, "picked $chosen for $expected", ev)
        }
        return out
    }

    /** The child rested a finger on a word in Live Lens: that word needed help. */
    fun lensWord(word: String, lang: Lang): List<Signal> {
        val lens = Evidence(lens = true)
        val out = mutableListOf(Signal(SkillId(SkillKind.WORD, WordKey.of(word), lang), Outcome.HELPED, LENS_DETAIL, lens))
        if (lang == Lang.HINDI) MatraPairs.inWord(word).forEach { out += Signal(SkillId(SkillKind.MATRA, it, Lang.HINDI), Outcome.HELPED, "in $word", lens) }
        return out
    }

    /** Teach Ollie read-aloud. */
    fun readAloud(word: String, lang: Lang, matched: Boolean): List<Signal> =
        listOf(Signal(SkillId(SkillKind.WORD, WordKey.of(word), lang), if (matched) Outcome.EASY else Outcome.HELPED, if (matched) "read it aloud" else "tried reading aloud"))

    /**
     * Writing, from a photo of the child's page or from Write what you hear. Each pattern counts
     * once per check (outcome HELPED, like a hint), so one page never moves a skill a lot.
     * [dictation] = the child wrote words they heard: a word that came out the same is a good try.
     */
    fun writing(checks: List<WordCheck>, dictation: Boolean): List<Signal> {
        val out = LinkedHashMap<SkillId, Signal>()
        fun add(s: Signal) { if (s.id !in out || s.outcome.value < out.getValue(s.id).outcome.value) out[s.id] = s }
        for (c in checks) {
            val lang = Lookalikes.langOf(c.intended)
            when (c.status) {
                WordCheck.Status.UNREADABLE -> Unit
                WordCheck.Status.SAME -> if (dictation) add(Signal(SkillId(SkillKind.WRITE_WORD, c.intended, lang), Outcome.EASY, "wrote ${c.intended}"))
                WordCheck.Status.DIFFERENT -> {
                    val detail = "wrote ${c.example}"
                    add(Signal(SkillId(SkillKind.WRITE_WORD, c.intended, lang), Outcome.HELPED, detail))
                    for (h in c.hits) {
                        val id = when (h.pattern) {
                            WritingPattern.LOOKALIKE -> SkillId(SkillKind.LOOKALIKE, h.key, lang)
                            WritingPattern.MATRA_SWAP, WritingPattern.MATRA_MISSING ->
                                if ('|' in h.key && MatraPairs.pairs.any { MatraPairs.key(it) == h.key }) SkillId(SkillKind.MATRA, h.key, lang) else null
                            WritingPattern.ORDER, WritingPattern.REVERSED, WritingPattern.SOUNDS_LIKE -> SkillId(SkillKind.SPELLING, h.key, lang)
                            else -> null
                        } ?: continue
                        add(Signal(id, Outcome.HELPED, detail))
                    }
                }
            }
        }
        return out.values.toList()
    }

    /**
     * Letters the handwriting reader saw written backwards (a mirrored c, s or z): one
     * "Writing c" signal per letter, with the word as the example. [words]: (word as written,
     * indices of its backwards letters).
     */
    fun backwards(words: List<Pair<String, List<Int>>>): List<Signal> {
        val out = LinkedHashMap<SkillId, Signal>()
        for ((w, idx) in words) for (i in idx) {
            val letter = w.getOrNull(i)?.toString() ?: continue
            val id = SkillId(SkillKind.LETTER_SHAPE, letter, Lookalikes.langOf(letter))
            if (id !in out) out[id] = Signal(id, Outcome.HELPED, "wrote $letter backwards in $w")
        }
        return out.values.toList()
    }

    /**
     * Silent Reading Check result; nothing is recorded without enough tracking data.
     * [paragraphs]: a rest between paragraphs is normal, so each extra paragraph allows one more long pause.
     */
    fun silentReading(
        lang: Lang, expectedLines: Int, linesFollowed: Int, reReads: Int, longPauses: Int, enoughData: Boolean, paragraphs: Int = 1,
        lineLevel: LineLevelReading? = null,
    ): List<Signal> {
        if (!enoughData) return emptyList()
        val extra = paragraphs.coerceAtLeast(1) - 1
        val outcome = when {
            reReads <= 1 && longPauses <= extra && linesFollowed >= expectedLines -> Outcome.EASY
            reReads <= expectedLines && longPauses <= 1 + extra -> Outcome.OK
            reReads <= expectedLines * 2 -> Outcome.HELPED
            else -> Outcome.STRUGGLED
        }
        // Line level: only reading time, words a minute and looking away are measured, so the detail
        // the parent report reads carries nothing about lines kept or look-backs.
        val detail = lineLevel?.detail() ?: "followed $linesFollowed of $expectedLines lines, looked back $reReads, long pauses $longPauses"
        return listOf(Signal(SkillId(SkillKind.READING_FLOW, "reading", lang), outcome, detail, Evidence(reReads = reReads)))
    }
}

/** What line-level Silent Reading measures: words on the pages, reading time and looking away. */
data class LineLevelReading(val wordsRead: Int, val durationMs: Long, val lookAways: Int) {
    val seconds: Int get() = ((durationMs + 500) / 1000).toInt()
    val wordsPerMinute: Int? get() = if (wordsRead > 0 && durationMs >= 5_000) Math.round(wordsRead * 60_000f / durationMs) else null

    /** "read 48 words in 40 s, 72 words a minute, looked away 1" (minute part left out when too short). */
    fun detail(): String = "read $wordsRead words in $seconds s, " + (wordsPerMinute?.let { "$it words a minute, " } ?: "") + "looked away $lookAways"
}
