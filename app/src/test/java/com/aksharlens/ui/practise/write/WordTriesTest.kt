package com.aksharlens.ui.practise.write

import com.aksharlens.data.progress.Outcome
import com.aksharlens.data.progress.SkillId
import com.aksharlens.data.progress.SkillKind
import com.aksharlens.data.progress.Signal
import com.aksharlens.data.progress.WordCheck
import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class WordTriesTest {
    private val firstMiss = WriteResult(
        Outcome.HELPED, WordCheck("cat", "kat", WordCheck.Status.DIFFERENT),
        listOf(Signal(SkillId(SkillKind.WRITE_WORD, "cat", Lang.ENGLISH), Outcome.STRUGGLED)),
    )
    private val rightNow = WriteResult(
        Outcome.OK, WordCheck("cat", "cat", WordCheck.Status.SAME),
        listOf(Signal(SkillId(SkillKind.WRITE_WORD, "cat", Lang.ENGLISH), Outcome.EASY)),
    )

    @Test fun rightOnFirstTryIsReportedUnchanged() {
        val t = WordTries()
        assertEquals(1, t.tries)
        assertSame(rightNow, t.right(rightNow))
    }

    @Test fun rightAfterTryingAgainKeepsTheFirstTryAndIsHelped() {
        val t = WordTries()
        t.tryAgain(firstMiss)
        t.tryAgain(firstMiss.copy(check = WordCheck("cat", "cot", WordCheck.Status.DIFFERENT)))
        assertEquals(3, t.tries)
        val r = t.right(rightNow)
        assertEquals(Outcome.HELPED, r.outcome)
        assertEquals(firstMiss.check, r.check)
        assertEquals(firstMiss.signals, r.signals)
    }

    @Test fun nextWordAfterTryingAgainKeepsTheFirstTry() {
        val t = WordTries()
        t.tryAgain(firstMiss)
        val r = t.next(rightNow.copy(outcome = Outcome.HELPED))
        assertEquals(Outcome.HELPED, r.outcome)
        assertEquals(firstMiss.signals, r.signals)
    }

    @Test fun nextWordOnFirstTryReportsThatTry() {
        val r = WordTries().next(firstMiss)
        assertEquals(Outcome.HELPED, r.outcome)
        assertEquals(firstMiss.signals, r.signals)
    }

    @Test fun skippingBeforeWritingRecordsNothing() {
        // Same as the card's old "Skip for now", which lessons still rely on.
        val r = WordTries().next()
        assertEquals(Outcome.HELPED, r.outcome)
        assertNull(r.check)
        assertEquals(emptyList<Signal>(), r.signals)
    }
}
