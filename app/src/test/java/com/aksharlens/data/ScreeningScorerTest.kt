package com.aksharlens.data

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.SupportFlag
import com.aksharlens.data.screening.BundledScreeningContent
import com.aksharlens.data.screening.RuleScreeningScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TESTING §1.4: the PRD M4 rule. */
class ScreeningScorerTest {
    private val scorer = RuleScreeningScorer()
    private val items = BundledScreeningContent().itemsFor(Lang.HINDI)

    private fun respond(matched: (Int) -> Boolean) = items.mapIndexed { i, item ->
        val ok = matched(i)
        ItemResponse(item.id, item.round, if (ok) item.expectedOptionId else item.options.first { it.id != item.expectedOptionId }.id, ok, 1_000L + i, 0)
    }

    @Test fun allMatchedIsOnTrackWithThreeStrengths() {
        val r = scorer.score(respond { true }, Lang.HINDI, 42)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        assertTrue(r.supportAreas.isEmpty())
        assertEquals(listOf(Strength.LETTER_SOUNDS, Strength.RHYME, Strength.FIRST_SOUNDS), r.strengths)
        assertEquals(42, r.takenAtMs)
    }

    @Test fun twoWeakRoundsMayNeedSupport() {
        // Rounds 1 and 2 have 0/3, round 3 has 3/3.
        val r = scorer.score(respond { it >= 6 }, Lang.HINDI, 0)
        assertEquals(SupportFlag.MAY_NEED_SUPPORT, r.flag)
        assertEquals(listOf(SupportArea.LETTER_SOUNDS, SupportArea.RHYME), r.supportAreas)
        assertEquals(listOf(Strength.FIRST_SOUNDS), r.strengths)
    }

    @Test fun oneWeakRoundIsStillOnTrack() {
        val r = scorer.score(respond { it >= 3 }, Lang.HINDI, 0)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        assertEquals(listOf(SupportArea.LETTER_SOUNDS), r.supportAreas)
    }

    @Test fun twoOfThreeIsNeitherStrengthNorSupport() {
        // Item index 0, 3, 6 (first of each round) missed -> 2/3 everywhere.
        val r = scorer.score(respond { it % 3 != 0 }, Lang.HINDI, 0)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        assertTrue(r.supportAreas.isEmpty())
        assertTrue(r.strengths.isEmpty())
        r.rounds.forEach { assertEquals(2, it.matched); assertEquals(3, it.total) }
    }

    @Test fun lastAnswerPerItemCounts() {
        val first = respond { false }
        val again = respond { true }
        val r = scorer.score(first + again, Lang.HINDI, 0)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        r.rounds.forEach { assertEquals(3, it.total) }
    }

    @Test fun medianIsOfTheRound() {
        val r = scorer.score(respond { true }, Lang.HINDI, 0)
        assertEquals(1_001L, r.rounds.first { it.round == ScreeningRound.LETTER_NAMING }.medianResponseMs)
        assertEquals(0L, RuleScreeningScorer.median(emptyList()))
        assertEquals(15L, RuleScreeningScorer.median(listOf(20, 10)))
    }

    @Test fun emptyIsOnTrackWithNothingInvented() {
        val r = scorer.score(emptyList(), Lang.ENGLISH, 0)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        assertTrue(r.supportAreas.isEmpty() && r.strengths.isEmpty())
    }
}
