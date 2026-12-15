package com.aksharlens.data.progress

import com.aksharlens.data.progress.WordCheck.Status
import com.aksharlens.data.progress.WritingPattern.*
import org.junit.Assert.assertEquals
import org.junit.Test

class WritingCheckTest {
    private fun hits(i: String, w: String) = WritingCheck.check(i, w).hits

    @Test fun sameWordIgnoringCaseAndPunctuation() {
        assertEquals(Status.SAME, WritingCheck.check("Dog.", "dog").status)
        assertEquals(Status.SAME, WritingCheck.check("घर।", "घर").status)
    }

    @Test fun lookalikeSwapsBothScripts() {
        assertEquals(listOf(PatternHit(LOOKALIKE, "b|d")), hits("dog", "bog"))
        assertEquals(listOf(PatternHit(LOOKALIKE, "p|q")), hits("quiz", "puiz"))
        assertEquals(listOf(PatternHit(LOOKALIKE, "घ|ध")), hits("घर", "धर"))
    }

    @Test fun backToFrontWord() {
        assertEquals(listOf(PatternHit(REVERSED, "reversed")), hits("was", "saw"))
    }

    @Test fun letterOrder() {
        assertEquals(listOf(PatternHit(ORDER, "order")), hits("girl", "gril"))
        assertEquals(listOf(PatternHit(ORDER, "order")), hits("कमल", "कलम"))
        assertEquals(listOf(PatternHit(ORDER, "order")), hits("table", "talbe"))
    }

    @Test fun matraSwapAndMissingMatra() {
        assertEquals(listOf(PatternHit(MATRA_SWAP, "ि|ी")), hits("दिन", "दीन"))
        assertEquals(listOf(PatternHit(MATRA_SWAP, "ु|ू")), hits("पुल", "पूल"))
        assertEquals(listOf(PatternHit(MATRA_MISSING, "ि|ी")), hits("किताब", "कताब"))
        assertEquals(listOf(PatternHit(MATRA_MISSING, "ा")), hits("किताब", "कितब"))
    }

    @Test fun soundsLikeSpellings() {
        assertEquals(listOf(PatternHit(SOUNDS_LIKE, "ph|f")), hits("phone", "fone"))
        assertEquals(listOf(PatternHit(SOUNDS_LIKE, "sch|sk")), hits("school", "skool"))
        assertEquals(listOf(PatternHit(SOUNDS_LIKE, "silent e")), hits("make", "mak"))
        assertEquals(listOf(PatternHit(SOUNDS_LIKE, "ck|k")), hits("duck", "duk"))
    }

    @Test fun missingAndExtraLetters() {
        assertEquals(listOf(PatternHit(LETTER_MISSING, "e")), hits("tree", "tre"))
        assertEquals(listOf(PatternHit(LETTER_EXTRA, "m")), hits("jump", "jummp"))
        assertEquals(listOf(PatternHit(LETTER_MISSING, "n")), hits("hand", "had"))
    }

    @Test fun tooDifferentIsUnreadableNotAGuess() {
        assertEquals(Status.UNREADABLE, WritingCheck.check("elephant", "xqzt").status)
        assertEquals(Status.UNREADABLE, WritingCheck.check("cat", "").status)
    }

    @Test fun alignFindsTheSwap() {
        assertEquals(1, WritingCheck.align("girl", "gril").count { it is WritingCheck.Op.Swap })
    }
}
