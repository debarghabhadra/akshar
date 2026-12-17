package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillMemoryTest {
    private class MemStore(var text: String? = null) : SkillStore {
        override fun read() = text
        override fun write(text: String) { this.text = text }
        override fun delete() { text = null }
    }

    private val b = SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH)
    private val bd = SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH)

    @Test
    fun strengthRisesWithEasyTriesAndFallsGently() {
        var s = SkillState.new(b, 0)
        repeat(5) { s = SkillRules.update(s, Attempt(it * 1000L, Outcome.EASY)) }
        assertTrue("rises: ${s.strength}", s.strength > 0.9f)
        val before = s.strength
        s = SkillRules.update(s, Attempt(9000, Outcome.STRUGGLED))
        assertTrue("one slip lowers it: ${s.strength}", s.strength < before)
        assertTrue("one slip drops at most 0.15", before - s.strength <= 0.15f + 0.001f)
        assertEquals(6, s.tries)
        // From the middle, the cap is what holds a single slip back.
        val mid = SkillState(b, 0.6f, 3, 0, 0, emptyList())
        assertEquals(0.45f, SkillRules.update(mid, Attempt(1000, Outcome.STRUGGLED)).strength, 0.001f)
    }

    @Test
    fun repeatedStruggleReachesSupportBand() {
        var s = SkillState.new(bd, 0)
        repeat(6) { s = SkillRules.update(s, Attempt(it * 1000L, Outcome.STRUGGLED)) }
        assertEquals(Band.SUPPORT, SkillRules.band(s.strength))
        assertTrue(SkillRules.isDue(s, 6000))
    }

    @Test
    fun strengthFadesWithTimeAndStrongItemsWaitLonger() {
        var s = SkillState.new(b, 0)
        repeat(8) { s = SkillRules.update(s, Attempt(0, Outcome.EASY)) }
        val day = SkillRules.DAY_MS
        assertEquals(s.strength, SkillRules.effective(s, 0), 0.0001f)
        assertTrue(SkillRules.effective(s, 5 * day) < s.strength)
        assertTrue("fade is capped", SkillRules.effective(s, 100 * day) >= s.strength * SkillRules.FORGET_FLOOR.toFloat() - 0.0001f)
        assertFalse(SkillRules.isDue(s, day))
        assertTrue(SkillRules.isDue(s, 7 * day))
    }

    @Test
    fun historyKeepsTheLastTenAndTrendShowsProgress() {
        var s = SkillState.new(bd, 0)
        repeat(6) { s = SkillRules.update(s, Attempt(it.toLong(), Outcome.STRUGGLED)) }
        repeat(6) { s = SkillRules.update(s, Attempt(10L + it, Outcome.EASY)) }
        assertEquals(10, s.history.size)
        assertTrue(SkillRules.trend(s) > 0.3f)
    }

    @Test
    fun savesAndLoadsEverythingIncludingAwkwardText() {
        val store = MemStore()
        var t = 1_000L
        val m = SkillMemory(store, now = { t }, saveInline = true)
        val odd = SkillId(SkillKind.WORD, "a:b;c\t%d|ि", Lang.HINDI)
        m.record(bd, Outcome.STRUGGLED, "chose d; then b")
        t += 10
        m.record(odd, Outcome.HELPED)
        m.addPractice(90_000)
        val again = SkillMemory(store, now = { t }, saveInline = true)
        assertEquals(m.skills.value, again.skills.value)
        assertEquals("chose d; then b", again.get(bd)!!.history.single().detail)
        assertEquals(90_000L, again.days.value.values.single())
    }

    @Test
    fun brokenFilesAreIgnoredAndClearDeletes() {
        val store = MemStore("v1\ns\tNOPE\tx\ny\nd\tbad\n")
        val m = SkillMemory(store, saveInline = true)
        assertTrue(m.skills.value.isEmpty())
        assertTrue(SkillMemory(MemStore("garbage"), saveInline = true).skills.value.isEmpty())
        m.record(b, Outcome.EASY)
        m.clear()
        assertTrue(m.skills.value.isEmpty())
        assertNull(store.text)
    }
}
