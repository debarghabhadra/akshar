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
                is Step.Item -> {
                    seen += st.item.id
                    // First tap may not match; then the child taps the matching one.
                    if (!s.answer(st.item.options.first().id)) assertTrue(s.answer(st.item.expectedOptionId))
                }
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

    @Test fun nonMatchingTapStaysOnItemAndOnlyFirstTapIsRecorded() {
        val s = QuickCheckSession(items, clock)
        s.startRound()
        val item = (s.step as Step.Item).item
        val others = item.options.filter { it.id != item.expectedOptionId }
        // Ollie's words right after a tap: only the matching option is "Nice listening!".
        assertFalse(s.matches(others[0].id))
        assertTrue(s.matches(item.expectedOptionId))
        now = 1_200
        assertFalse(s.answer(others[0].id))
        assertEquals(Step.Item(item, 0), s.step)         // still on the same item
        assertEquals(setOf(others[0].id), s.tried)
        assertFalse(s.answer(others[0].id))               // the same card again does nothing
        now = 3_000
        assertFalse(s.answer(others[1].id))
        assertEquals(1, s.responses.size)                 // retries are not recorded
        assertEquals(others[0].id, s.responses.single().chosenOptionId)
        assertFalse(s.responses.single().matchedExpected)
        assertEquals(1_200, s.responses.single().responseMs)
        assertTrue(s.answer(item.expectedOptionId))       // the matching one moves on
        assertEquals(1, s.responses.size)
        val next = (s.step as Step.Item).item
        assertEquals(1, (s.step as Step.Item).index)
        assertTrue(s.tried.isEmpty())                     // fresh start on the next item
        assertTrue(s.answer(next.expectedOptionId))
        assertTrue(s.responses.last().matchedExpected)
    }

    @Test fun parentResultMatchesFirstTapsEvenWithRetries() {
        val s = QuickCheckSession(items, clock)
        var firstTapsMatched = 0
        while (s.step != Step.Finished) {
            when (val st = s.step) {
                is Step.RoundIntro -> s.startRound()
                is Step.Item -> {
                    // Miss every other item first, then find the matching one.
                    val miss = st.index % 2 == 0
                    val first = if (miss) st.item.options.first { it.id != st.item.expectedOptionId }.id else st.item.expectedOptionId
                    if (!miss) firstTapsMatched++
                    if (!s.answer(first)) s.answer(st.item.expectedOptionId)
                }
                Step.Finished -> Unit
            }
        }
        assertEquals(items.size, s.responses.size)
        assertEquals(firstTapsMatched, s.responses.count { it.matchedExpected })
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
