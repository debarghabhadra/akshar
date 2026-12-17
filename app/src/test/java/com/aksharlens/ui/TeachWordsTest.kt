package com.aksharlens.ui

import com.aksharlens.core.contracts.ReadAloudOutcome
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.teach.TeachWords
import org.junit.Assert.assertEquals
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
}
