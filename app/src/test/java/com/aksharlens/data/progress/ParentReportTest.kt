package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentReportTest {
    private val day = SkillRules.DAY_MS
    private var t = 10 * day

    private fun memory() = SkillMemory(object : SkillStore {
        override fun read(): String? = null
        override fun write(text: String) {}
        override fun delete() {}
    }, now = { t }, saveInline = true)

    private val bd = SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH)

    @Test
    fun explainsWhereTheChildNeedsSupportWithAnExampleAndATip() {
        val m = memory()
        repeat(4) { m.record(bd, Outcome.STRUGGLED, "picked d for b"); t += 1000 }
        m.record(bd, Outcome.EASY); t += 1000
        m.record(SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH), Outcome.STRUGGLED)
        m.record(SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH), Outcome.STRUGGLED)
        m.addPractice(5 * 60_000)
        val r = ParentReportBuilder.build(m.skills.value, m.days.value, listOf("किताब"), t)
        val note = r.support.first()
        assertEquals("Telling b and d apart", note.title)
        assertEquals("Picked d for b in 4 of the last 5 tries.", note.example)
        assertTrue(note.tip.isNotBlank())
        assertFalse("b is folded into the b/d note", r.support.any { it.title == "Writing b" })
        assertEquals(1, r.daysThisWeek)
        assertEquals(5, r.minutesThisWeek)
        assertTrue(r.hasData)
        val area = r.areas.first { it.kind == SkillKind.LOOKALIKE }
        assertEquals(Band.SUPPORT, area.band)
        assertEquals(7, area.week.size)
        assertTrue(area.week.last() != null && area.week.first() == null)
    }

    @Test
    fun showsWhatIsGettingEasier() {
        val m = memory()
        repeat(4) { m.record(bd, Outcome.STRUGGLED); t += 1000 }
        repeat(6) { m.record(bd, Outcome.EASY); t += 1000 }
        val r = ParentReportBuilder.build(m.skills.value, emptyMap(), emptyList(), t)
        assertEquals(listOf("Telling b and d apart is getting easier"), r.easier)
    }

    @Test
    fun groupsTrickyWordsByWhyTheyAreHard() {
        assertEquals("Long and short matras", ParentReportBuilder.reasonFor("चिड़िया"))
        assertEquals("Joined letters (conjuncts)", ParentReportBuilder.reasonFor("क्या"))
        assertEquals("Look-alike letters", ParentReportBuilder.reasonFor("bed"))
        assertEquals("Long words", ParentReportBuilder.reasonFor("together"))
        val r = ParentReportBuilder.build(emptyMap(), emptyMap(), listOf("चिड़िया", "bed", "क्या"), t)
        assertEquals(listOf("Long and short matras", "Joined letters (conjuncts)", "Look-alike letters"), r.wordGroups.map { it.reason })
        assertFalse(r.hasData)
    }

    @Test
    fun parentCopyStaysGentle() {
        val banned = Regex("\\b(wrong|incorrect|fail|failed|score|dyslexia|diagnosis|test)\\b", RegexOption.IGNORE_CASE)
        SkillKind.entries.forEach { k ->
            val id = SkillId(k, if (k == SkillKind.LOOKALIKE) "घ|ध" else if (k == SkillKind.MATRA) "ि|ी" else "क", Lang.HINDI)
            assertFalse(banned.containsMatchIn(ParentReportBuilder.tipFor(id) + ParentReportBuilder.what(id)))
        }
        Band.entries.forEach { assertFalse(banned.containsMatchIn(it.parentText)) }
    }
}
