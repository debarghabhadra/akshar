package com.aksharlens.ui

import com.aksharlens.core.contracts.Clock
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.data.screening.BundledScreeningContent
import com.aksharlens.ui.screening.QuickCheckSession
import com.aksharlens.ui.screening.QuickCheckSession.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickCheckSessionTest {
    private var now = 0L
    private val clock = Clock { now }
    private val items = BundledScreeningContent().itemsFor(Lang.HINDI)

    @Test fun walksRoundIntroThenItemsForAllThreeRounds() {
        val s = QuickCheckSession(items, clock)
        val seen = mutableListOf<String>()
        while (s.step != Step.Finished) {
            when (val st = s.step) {
                is Step.RoundIntro -> { seen += "intro${st.roundNumber}"; s.startRound() }
                is Step.Item -> { seen += st.item.id; s.answer(st.item.options.first().id) }
                Step.Finished -> Unit
            }
        }
        assertEquals(12, seen.size)
        assertEquals(listOf("intro1", "intro2", "intro3"), seen.filter { it.startsWith("intro") })
        assertEquals(9, s.responses.size)
        assertEquals(1f, s.progress)
    }

    @Test fun recordsTimeAndReplaysSilently() {
        val s = QuickCheckSession(items, clock)
        s.startRound()
        now = 1_000
        // started at 0 because startRound ran at now = 0
        s.replay(); s.replay()
        now = 2_500
        val item = (s.step as Step.Item).item
        s.answer(item.expectedOptionId)
        val r = s.responses.single()
        assertEquals(2_500, r.responseMs)
        assertEquals(2, r.replays)
        assertTrue(r.matchedExpected)
        assertEquals(ScreeningRound.LETTER_NAMING, r.round)
        // Replays reset for the next item.
        val next = (s.step as Step.Item).item
        s.answer(next.options.first { it.id != next.expectedOptionId }.id)
        assertEquals(0, s.responses.last().replays)
        assertFalse(s.responses.last().matchedExpected)
    }

    @Test fun ignoresUnknownOptionsAndAnswersOutsideItems() {
        val s = QuickCheckSession(items, clock)
        s.answer("nope")            // still on the intro
        assertTrue(s.step is Step.RoundIntro)
        s.startRound()
        s.answer("not-an-option")
        assertTrue(s.responses.isEmpty())
    }

    @Test fun emptyContentFinishesStraightAway() {
        assertEquals(Step.Finished, QuickCheckSession(emptyList(), clock).step)
    }
}
