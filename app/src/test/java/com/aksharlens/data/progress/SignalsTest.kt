package com.aksharlens.data.progress

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningItem
import com.aksharlens.core.contracts.ScreeningOption
import com.aksharlens.core.contracts.ScreeningRound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalsTest {
    @Test
    fun traceOutcomes() {
        fun o(completed: Boolean, hints: Int = 0, replays: Int = 0, off: Float = 0f, cov: Float = 0.8f) =
            Signals.trace("b", Lang.ENGLISH, completed, hints, replays, off, cov).single().outcome
        assertEquals(Outcome.EASY, o(true))
        assertEquals(Outcome.OK, o(true, off = 0.2f))
        assertEquals(Outcome.HELPED, o(true, hints = 1))
        assertEquals(Outcome.HELPED, o(true, replays = 1))
        assertEquals(Outcome.HELPED, o(false, cov = 0.5f))
        assertEquals(Outcome.STRUGGLED, o(false, cov = 0.1f))
        assertEquals(SkillKind.LETTER_SHAPE, Signals.trace("घ", Lang.HINDI, true, 0, 0, 0f, 1f).single().id.kind)
    }

    private val item = ScreeningItem(
        "l1", ScreeningRound.LETTER_NAMING, Lang.ENGLISH, "Find the letter", "b",
        listOf(ScreeningOption("o1", "b"), ScreeningOption("o2", "d"), ScreeningOption("o3", "m")), "o1",
    )

    @Test
    fun quickCheckPickingTheLookalikeIsRemembered() {
        val s = Signals.quickCheck(item, ItemResponse("l1", ScreeningRound.LETTER_NAMING, "o2", false, 2000, 0))
        assertEquals(2, s.size)
        assertEquals(SkillId(SkillKind.LETTER_SOUND, "b", Lang.ENGLISH), s[0].id)
        assertEquals(Outcome.STRUGGLED, s[0].outcome)
        assertEquals(SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH), s[1].id)
        assertEquals("picked d for b", s[1].detail)
        // Not a look-alike: no pair signal.
        assertEquals(1, Signals.quickCheck(item, ItemResponse("l1", ScreeningRound.LETTER_NAMING, "o3", false, 2000, 0)).size)
        assertEquals(Outcome.EASY, Signals.quickCheck(item, ItemResponse("l1", ScreeningRound.LETTER_NAMING, "o1", true, 2000, 0)).single().outcome)
        assertEquals(Outcome.HELPED, Signals.quickCheck(item, ItemResponse("l1", ScreeningRound.LETTER_NAMING, "o1", true, 2000, 3)).single().outcome)
    }

    @Test
    fun pairKeysAreStableBothWays() {
        assertEquals("b|d", Lookalikes.pairKey("d", "b"))
        assertEquals("घ|ध", Lookalikes.pairKey("ध", "घ"))
        assertEquals(Lang.HINDI, Lookalikes.langOf("घ"))
        assertEquals(18, Lookalikes.map.size)
    }

    @Test
    fun lensWordsAddTheirMatras() {
        val s = Signals.lensWord("चिड़िया", Lang.HINDI)
        assertEquals(SkillKind.WORD, s[0].id.kind)
        assertTrue(s.any { it.id == SkillId(SkillKind.MATRA, "ि|ी", Lang.HINDI) })
        assertEquals(1, Signals.lensWord("friend", Lang.ENGLISH).size)
    }

    @Test
    fun silentReadingNeedsEnoughData() {
        assertTrue(Signals.silentReading(Lang.HINDI, 3, 3, 0, 0, enoughData = false).isEmpty())
        assertEquals(Outcome.EASY, Signals.silentReading(Lang.HINDI, 3, 3, 0, 0, true).single().outcome)
        assertEquals(Outcome.STRUGGLED, Signals.silentReading(Lang.HINDI, 3, 1, 9, 3, true).single().outcome)
        // A rest between paragraphs: one more long pause allowed per extra paragraph.
        assertEquals(Outcome.OK, Signals.silentReading(Lang.HINDI, 5, 5, 0, 1, true).single().outcome)
        assertEquals(Outcome.EASY, Signals.silentReading(Lang.HINDI, 5, 5, 0, 1, true, paragraphs = 2).single().outcome)
        assertEquals(Outcome.HELPED, Signals.silentReading(Lang.HINDI, 5, 5, 2, 2, true).single().outcome)
        assertEquals(Outcome.OK, Signals.silentReading(Lang.HINDI, 5, 5, 2, 2, true, paragraphs = 2).single().outcome)
    }
}
