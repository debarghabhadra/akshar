package com.aksharlens.language.readaloud

import android.speech.SpeechRecognizer
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudOutcome.CLOSE
import com.aksharlens.core.contracts.ReadAloudOutcome.MATCHED
import com.aksharlens.core.contracts.ReadAloudOutcome.NOTHING_HEARD
import com.aksharlens.core.contracts.ReadAloudOutcome.TRY_AGAIN
import com.aksharlens.core.contracts.ReadAloudOutcome.UNAVAILABLE
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadAloudMatcherTest {
    private fun hi(expected: String, vararg heard: String) = ReadAloudMatcher.outcome(expected, heard.toList(), Lang.HINDI)
    private fun en(expected: String, vararg heard: String) = ReadAloudMatcher.outcome(expected, heard.toList(), Lang.ENGLISH)

    @Test
    fun matchesTheExpectedWord() {
        assertEquals(MATCHED, hi("किताब", "किताब"))
        assertEquals(MATCHED, hi("किताब", "मेरी किताब"))
        assertEquals(MATCHED, hi("किताब।", "किताब"))
        assertEquals(MATCHED, hi("किताब", "कमल", "किताब")) // any of the top hypotheses
        assertEquals(MATCHED, en("Book", "book"))
        assertEquals(MATCHED, en("book.", "the book"))
        assertEquals(MATCHED, en("sunday", "sun day")) // split by the recogniser
        assertEquals(MATCHED, en("don't", "dont"))
    }

    @Test
    fun nuktaAndChandrabinduVariantsMatch() {
        assertEquals(MATCHED, hi("पढ़", "पढ"))
        assertEquals(MATCHED, hi("ज़मीन", "जमीन"))
        assertEquals(MATCHED, hi("लड़की", "लड़की")) // precomposed vs decomposed
        assertEquals(MATCHED, hi("चाँद", "चांद"))
        assertEquals(MATCHED, hi("क्षमा", "क्‍षमा"))
    }

    @Test
    fun closeWords() {
        assertEquals(CLOSE, hi("किताब", "कीताब")) // one matra off
        assertEquals(CLOSE, en("rabbit", "rabbits"))
        assertEquals(CLOSE, en("elephant", "elephants"))
    }

    @Test
    fun tinyWordsMustBeSaidOnTheirOwn() {
        assertEquals(MATCHED, en("a", "a"))
        assertEquals(MATCHED, en("is", "is is"))
        assertEquals(MATCHED, hi("घर", "घर"))
        // A sentence that happens to contain the tiny word is not reading it.
        assertEquals(TRY_AGAIN, en("a", "i saw a cat"))
        assertEquals(TRY_AGAIN, en("is", "this is"))
        assertEquals(TRY_AGAIN, hi("घर", "मेरा घर"))
        // Longer words are still found inside a short phrase.
        assertEquals(MATCHED, en("book", "the book"))
    }

    @Test
    fun smallSlipsInLongerWordsStillCount() {
        assertEquals(CLOSE, hi("किताब", "कीताब"))
        assertEquals(CLOSE, en("rabbit", "rabbits"))
        assertEquals(CLOSE, hi("तितली", "तीतली"))
    }

    @Test
    fun wronglyReadWordsAreNotAccepted() {
        // Short words must be read exactly: a different word one letter away is not the word.
        assertEquals(TRY_AGAIN, en("cat", "cap"))
        assertEquals(TRY_AGAIN, en("book", "look"))
        assertEquals(TRY_AGAIN, en("fish", "dish"))
        assertEquals(TRY_AGAIN, hi("घर", "पर"))
        assertEquals(TRY_AGAIN, hi("पानी", "रानी"))
        assertEquals(TRY_AGAIN, hi("मछली", "मछर"))
        // Longer words: the first sound must match, and only one letter may differ.
        assertEquals(TRY_AGAIN, en("rabbit", "habit"))
        assertEquals(TRY_AGAIN, en("elephant", "elefant"))
        assertEquals(TRY_AGAIN, hi("किताब", "हिसाब"))
    }

    @Test
    fun otherWordsAndSilence() {
        assertEquals(TRY_AGAIN, hi("किताब", "कमल"))
        assertEquals(TRY_AGAIN, en("book", "table"))
        assertEquals(NOTHING_HEARD, hi("किताब"))
        assertEquals(NOTHING_HEARD, en("book", "", "  "))
        assertEquals(NOTHING_HEARD, en("book", "..."))
    }

    @Test
    fun editDistance() {
        assertEquals(0, ReadAloudMatcher.editDistance("book", "book"))
        assertEquals(1, ReadAloudMatcher.editDistance("book", "books"))
        assertEquals(3, ReadAloudMatcher.editDistance("kitten", "sitting"))
        assertEquals(4, ReadAloudMatcher.editDistance("", "book"))
    }

    @Test
    fun recogniserErrorsNeverSayWrong() {
        assertEquals(NOTHING_HEARD, OfflineReadAloudChecker.outcomeForError(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(NOTHING_HEARD, OfflineReadAloudChecker.outcomeForError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertEquals(UNAVAILABLE, OfflineReadAloudChecker.outcomeForError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals(UNAVAILABLE, OfflineReadAloudChecker.outcomeForError(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(TRY_AGAIN, OfflineReadAloudChecker.outcomeForError(SpeechRecognizer.ERROR_AUDIO))
    }
}
