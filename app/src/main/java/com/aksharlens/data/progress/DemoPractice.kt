package com.aksharlens.data.progress

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningItem

/**
 * Four days of practice for screenshots and the demo video (Developer mode only, Debargha
 * 2026-12-20). It goes through the same skill memory as real play, so every chart is built the
 * normal way. It is not a real child's data and must not be presented as such.
 */
object DemoPractice {
    private const val DAY = SkillRules.DAY_MS
    private const val MIN = 60_000L

    private class MemStore : SkillStore {
        var text: String? = null
        override fun read() = text
        override fun write(text: String) { this.text = text }
        override fun delete() { text = null }
    }

    /** Practice from 3 days ago to today, ending [nowMs]: look-alikes and book words get easier. */
    fun build(nowMs: Long): SkillFile {
        val today = nowMs / DAY
        var t = 0L
        val store = MemStore()
        val m = SkillMemory(store, now = { t }, saveInline = true)
        // Earlier days at a set hour; today's practice ends a little before now.
        fun at(daysAgo: Int, hour: Int) {
            t = if (daysAgo == 0) maxOf(today * DAY, nowMs - 40 * MIN) else (today - daysAgo) * DAY + hour * 3_600_000L
        }
        // Never later than now, even when today's practice starts just after midnight (CT-09).
        fun step() { t = minOf(t + 40_000L, nowMs) }
        fun rec(id: SkillId, o: Outcome, detail: String? = null, activity: String? = null, ev: Evidence = Evidence.NONE) { step(); m.record(id, o, detail, ev, activity) }
        fun sig(list: List<Signal>) = list.forEach { step(); m.record(it) }
        val en = Lang.ENGLISH
        val hi = Lang.HINDI
        fun letter(k: String, l: Lang = en) = SkillId(SkillKind.LETTER_SHAPE, k, l)
        fun sound(k: String, l: Lang = en) = SkillId(SkillKind.LETTER_SOUND, k, l)
        val bd = SkillId(SkillKind.LOOKALIKE, "b|d", en)
        val pq = SkillId(SkillKind.LOOKALIKE, "p|q", en)
        val iI = SkillId(SkillKind.MATRA, "ि|ी", hi)

        // 3 days ago: first sound games, tracing and the lens.
        at(3, 9)
        rec(sound("b"), Outcome.STRUGGLED, "picked d for b"); rec(sound("d"), Outcome.OK); rec(sound("p"), Outcome.HELPED, "picked q for p")
        rec(bd, Outcome.STRUGGLED, "picked d for b", "pick"); rec(bd, Outcome.HELPED, null, "pick")
        rec(letter("a"), Outcome.EASY); rec(letter("b"), Outcome.HELPED); rec(letter("c"), Outcome.EASY); rec(letter("d"), Outcome.HELPED)
        rec(SkillId(SkillKind.RHYME, "rhyme", en), Outcome.OK)
        sig(Signals.lensWord("because", en)); sig(Signals.lensWord("friend", en)); sig(Signals.lensWord("किताब", hi))
        rec(sound("क", hi), Outcome.EASY); rec(sound("ख", hi), Outcome.OK)
        m.addPractice(9 * MIN)

        // 2 days ago: more look-alikes, matras and a written word.
        at(2, 17)
        rec(bd, Outcome.HELPED, null, "pick"); rec(bd, Outcome.OK, null, "pick"); rec(pq, Outcome.HELPED, "picked q for p", "pick")
        rec(letter("b"), Outcome.OK); rec(letter("d"), Outcome.HELPED); rec(letter("e"), Outcome.EASY); rec(letter("m"), Outcome.EASY); rec(letter("n"), Outcome.OK)
        sig(Signals.lensWord("because", en)); sig(Signals.lensWord("through", en)); sig(Signals.lensWord("बिल्ली", hi))
        rec(iI, Outcome.HELPED, null, "matra"); rec(iI, Outcome.HELPED, null, "matra")
        rec(SkillId(SkillKind.WRITE_WORD, "cat", en), Outcome.EASY, null, "write")
        rec(SkillId(SkillKind.FIRST_SOUND, "first sound", en), Outcome.HELPED)
        sig(Signals.silentReading(en, 8, 8, 0, 0, true, lineLevel = LineLevelReading(52, 58_000, 2)))
        m.addPractice(12 * MIN)

        // Yesterday: a short day.
        at(1, 18)
        rec(bd, Outcome.OK, null, "pick"); rec(letter("g"), Outcome.OK); rec(letter("h"), Outcome.EASY)
        sig(Signals.readAloud("because", en, matched = true)); sig(Signals.lensWord("friend", en))
        rec(sound("ग", hi), Outcome.OK); rec(letter("क", hi), Outcome.OK)
        m.addPractice(6 * MIN)

        // Today: b and d and some book words come more easily.
        at(0, 10)
        rec(bd, Outcome.EASY, null, "pick"); rec(bd, Outcome.EASY, null, "pick"); rec(pq, Outcome.OK, null, "pick")
        rec(sound("b"), Outcome.EASY); rec(sound("p"), Outcome.OK)
        rec(letter("b"), Outcome.EASY); rec(letter("d"), Outcome.OK); rec(letter("o"), Outcome.EASY); rec(letter("s"), Outcome.EASY); rec(letter("t"), Outcome.EASY)
        sig(Signals.readAloud("because", en, matched = true)); sig(Signals.readAloud("किताब", hi, matched = true)); sig(Signals.readAloud("friend", en, matched = true))
        sig(Signals.lensWord("through", en))
        rec(iI, Outcome.OK, null, "matra")
        rec(SkillId(SkillKind.RHYME, "rhyme", en), Outcome.EASY); rec(SkillId(SkillKind.FIRST_SOUND, "first sound", en), Outcome.OK)
        rec(SkillId(SkillKind.WRITE_WORD, "bed", en), Outcome.OK, null, "write")
        sig(Signals.silentReading(en, 8, 8, 0, 0, true, lineLevel = LineLevelReading(61, 54_000, 1)))
        m.addPractice(14 * MIN)

        return SkillCodec.decode(store.text ?: "")
    }

    /**
     * Quick Check answers to go with the demo, so the parent report's Quick Check card is filled:
     * the first round all matched, the second 2 of 3, the last 1 of 3 (one support area, on track).
     */
    fun quickCheckAnswers(items: List<ScreeningItem>): List<ItemResponse> {
        val rounds = items.map { it.round }.distinct()
        return items.map { item ->
            val r = rounds.indexOf(item.round)
            val inRound = items.filter { it.round == item.round }.indexOf(item)
            val match = when (r) { 0 -> true; 1 -> inRound != 1; else -> inRound == 0 }
            val chosen = if (match) item.expectedOptionId else item.options.first { it.id != item.expectedOptionId }.id
            ItemResponse(item.id, item.round, chosen, match, responseMs = 2_400L + 600L * (r + inRound), replays = if (match) 0 else 1)
        }
    }
}
