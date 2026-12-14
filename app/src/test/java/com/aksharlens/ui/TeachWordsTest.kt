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
    }

    @Test fun onlyMatchedSaysLearned() {
        assertEquals(ChildCopy.teachLearned, TeachWords.reply(ReadAloudOutcome.MATCHED))
        listOf(ReadAloudOutcome.CLOSE, ReadAloudOutcome.TRY_AGAIN, ReadAloudOutcome.NOTHING_HEARD).forEach {
            assertEquals(ChildCopy.listenAgain, TeachWords.reply(it))
        }
        assertEquals(ChildCopy.teachNoMic, TeachWords.reply(ReadAloudOutcome.UNAVAILABLE))
    }
}
