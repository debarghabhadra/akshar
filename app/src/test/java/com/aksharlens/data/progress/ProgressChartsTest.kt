package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parent report's charts: daily log saved and loaded, weeks, words and Silent Reading pages. */
class ProgressChartsTest {
    private class MemStore(var text: String? = null) : SkillStore {
        override fun read() = text
        override fun write(text: String) { this.text = text }
        override fun delete() { text = null }
    }

    private val day = SkillRules.DAY_MS
    private val monday = 20437L // a Monday (epoch day 0 was a Thursday)

    @Test fun mondayOfWeek() {
        assertEquals(monday, ProgressChartsBuilder.mondayOf(monday))
        assertEquals(monday, ProgressChartsBuilder.mondayOf(monday + 6))
        assertEquals(monday + 7, ProgressChartsBuilder.mondayOf(monday + 7))
    }

    @Test fun dailyLogIsKeptAcrossRestarts() {
        val store = MemStore()
        var t = monday * day + 3_600_000
        val m = SkillMemory(store, now = { t }, saveInline = true)
        m.record(SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH), Outcome.EASY)
        m.record(SkillId(SkillKind.WORD, "because", Lang.ENGLISH), Outcome.HELPED, evidence = Evidence(lens = true))
        m.record(SkillId(SkillKind.LETTER_SOUND, "d", Lang.ENGLISH), Outcome.OK, activity = "pick")
        val again = SkillMemory(store, now = { t }, saveInline = true)
        val d = again.log.value.getValue(monday)
        assertEquals(3, d.tries)
        assertEquals(2, d.smooth)
        assertEquals(mapOf("TRACE" to 1, "LENS" to 1, "TODAY" to 1), d.features)
        assertTrue(SkillKind.LETTER_SHAPE in d.areas)
    }

    @Test fun weeksCompareAndFeatures() {
        val store = MemStore()
        var t = monday * day
        val m = SkillMemory(store, now = { t }, saveInline = true)
        val b = SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH)
        m.record(b, Outcome.HELPED); m.record(b, Outcome.HELPED)  // a week ago: 0% smooth
        t += 7 * day
        m.record(b, Outcome.EASY); m.record(b, Outcome.HELPED)    // this week: 50%
        m.addPractice(6 * 60_000L)
        val c = ProgressChartsBuilder.build(m.skills.value, m.days.value, m.log.value, t)
        assertEquals(SmoothCompare(50, 0), c.smooth)
        assertEquals(1, c.days.thisWeek)
        assertEquals(listOf(FeatureCount(Feature.TRACE, 2)), c.features)
        assertEquals(28, c.calendar.size)
        assertEquals(listOf(0, 50), c.weeklySmooth.takeLast(2))
        assertTrue(c.letters.getValue(Lang.ENGLISH).first { it.letter == "b" }.band != null)
        assertNull(c.letters.getValue(Lang.ENGLISH).first { it.letter == "z" }.band)
    }

    @Test fun bookWordsShowWhenReadAlone() {
        val store = MemStore()
        var t = monday * day
        val m = SkillMemory(store, now = { t }, saveInline = true)
        val w = SkillId(SkillKind.WORD, "because", Lang.ENGLISH)
        listOf(Outcome.HELPED, Outcome.HELPED, Outcome.EASY, Outcome.EASY).forEach { t += 60_000; m.record(w, it) }
        val c = ProgressChartsBuilder.build(m.skills.value, m.days.value, m.log.value, t)
        assertEquals(listOf(true, true, false, false), c.words.single().asked)
        assertEquals(WordStatus.ALONE, c.words.single().status)
    }

    @Test fun silentReadingPagesFromTheDetail() {
        val s = Signals.silentReading(
            Lang.ENGLISH, expectedLines = 10, linesFollowed = 10, reReads = 0, longPauses = 1, enoughData = true,
            lineLevel = LineLevelReading(wordsRead = 48, durationMs = 40_000, lookAways = 1),
        ).single()
        assertEquals("read 48 words in 40 s, 72 words a minute, looked away 1", s.detail)
        assertEquals(SilentPage(48, 40, 72, 1), ProgressChartsBuilder.parseSilent(s.detail))
        // Too short to say words a minute.
        val short = LineLevelReading(wordsRead = 5, durationMs = 3_000, lookAways = 0).detail()
        assertEquals(SilentPage(5, 3, null, 0), ProgressChartsBuilder.parseSilent(short))
        // Old readings that claimed lines kept and look-backs are not shown any more.
        val old = Signals.silentReading(Lang.ENGLISH, expectedLines = 10, linesFollowed = 9, reReads = 2, longPauses = 0, enoughData = true).single()
        assertNull(ProgressChartsBuilder.parseSilent(old.detail))
    }

    @Test fun summaryIsWarmAndHasNoLabels() {
        val store = MemStore()
        val t = monday * day
        val m = SkillMemory(store, now = { t }, saveInline = true)
        m.record(SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH), Outcome.EASY)
        m.addPractice(60_000)
        val c = ProgressChartsBuilder.build(m.skills.value, m.days.value, m.log.value, t)
        val r = ParentReportBuilder.build(m.skills.value, m.days.value, emptyList(), t)
        val line = ProgressChartsBuilder.summary(c, r, "Asha")
        assertTrue(line, line.startsWith("Asha practised on 1 day"))
        assertTrue(Regex("dyslexia|diagnos|wrong|fail|score", RegexOption.IGNORE_CASE).find(line) == null)
    }
}
