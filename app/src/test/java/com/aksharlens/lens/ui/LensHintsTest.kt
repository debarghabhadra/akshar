package com.aksharlens.lens.ui

import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Child-safe copy rule (docs/TEAM_RULES.md): no banned words, one short line, nothing while reading. */
class LensHintsTest {
    private val banned = listOf("wrong", "incorrect", "fail", "test", "score", "dyslexia", "diagnosis", "error")

    @Test
    fun hintsAreShortAndChildSafe() {
        for (s in LensStatus.entries) {
            val hint = LensHints.forState(LensState(status = s)) ?: continue
            assertFalse("$s too long: $hint", hint.length > 40)
            for (b in banned) assertFalse("$s uses '$b'", hint.lowercase().contains(b))
        }
    }

    @Test
    fun problemStatesHaveAHintAndReadingHasNone() {
        for (s in listOf(LensStatus.LOOKING_FOR_PAGE, LensStatus.LOW_LIGHT, LensStatus.NO_HAND, LensStatus.PAGE_LOST)) {
            assertNotNull(s.name, LensHints.forState(LensState(status = s)))
        }
        assertNull(LensHints.forState(LensState(status = LensStatus.TRACKING)))
        assertNull(LensHints.forState(LensState(status = LensStatus.DEMO_REPLAY)))
    }
}
