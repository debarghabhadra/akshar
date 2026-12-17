package com.aksharlens.ui

import com.aksharlens.core.contracts.ReadAloudOutcome
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.teach.TeachWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeachWordsTest {
    @Test fun childsOwnHindiWordsComeFirst() {
        assertEquals(listOf("पेड़", "किताब", "पानी", "मछली", "घर"), TeachWords.pick(listOf("book", "पेड़", "किताब")))
        assertEquals(TeachWords.FALLBACK, TeachWords.pick(emptyList()))
        assertEquals(listOf("book", "water", "fish", "house"), TeachWords.pick(listOf("book", "पेड़"), com.aksharlens.core.contracts.Lang.ENGLISH))
    }

    @Test fun matchedOrCloseSaysLearned() {
        assertEquals(ChildCopy.teachLearned, TeachWords.reply(ReadAloudOutcome.MATCHED))
        // One sound off (a young voice) still counts: Prabhat asked to accept near matches.
        assertEquals(ChildCopy.teachLearned, TeachWords.reply(ReadAloudOutcome.CLOSE))
        listOf(ReadAloudOutcome.TRY_AGAIN, ReadAloudOutcome.NOTHING_HEARD).forEach {
            assertEquals(ChildCopy.listenAgain, TeachWords.reply(it))
        }
        assertEquals(ChildCopy.teachNoMic, TeachWords.reply(ReadAloudOutcome.UNAVAILABLE))
    }

    @Test fun onlyRealTriesAreSaved() {
        listOf(ReadAloudOutcome.MATCHED, ReadAloudOutcome.CLOSE, ReadAloudOutcome.TRY_AGAIN).forEach {
            assertTrue(it.name, TeachWords.recordsAttempt(it))
        }
        // No mic or speech model, or silence: nothing about the child's reading, nothing saved.
        listOf(ReadAloudOutcome.UNAVAILABLE, ReadAloudOutcome.NOTHING_HEARD).forEach {
            assertFalse(it.name, TeachWords.recordsAttempt(it))
        }
    }

    @Test fun buttonsSpeakTheFamilysLanguage() {
        val en = com.aksharlens.data.settings.AppLanguage.ENGLISH
        val hi = com.aksharlens.data.settings.AppLanguage.HINDI
        val both = com.aksharlens.data.settings.AppLanguage.BOTH
        assertEquals("सुनो", TeachWords.label(ChildCopy.teachHearHint, hi))
        assertEquals("Hear Hint", TeachWords.label(ChildCopy.teachHearHint, en))
        assertEquals("Hear Hint", TeachWords.label(ChildCopy.teachHearHint, both)) // unchanged for both
        assertEquals("अगला शब्द", TeachWords.label(ChildCopy.teachNextWord, hi))
        assertEquals("Skip Word", TeachWords.label(ChildCopy.teachSkipWord, en))
        // Ollie's Hindi hint names the same word the Hindi button shows.
        assertTrue(ChildCopy.teachNoMic.hi!!.contains(TeachWords.label(ChildCopy.teachHearHint, hi)))
    }
}
