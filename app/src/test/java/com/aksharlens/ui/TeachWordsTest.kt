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
        assertEquals(listOf("पेड़", "किताब", "पानी", "मछली", "घर"), TeachWords.pick(listOf("book", "पेड़", "किताब")).take(5))
        assertEquals(TeachWords.FALLBACK, TeachWords.pick(emptyList()))
        assertEquals(listOf("book", "water", "fish", "house"), TeachWords.pick(listOf("book", "पेड़"), com.aksharlens.core.contracts.Lang.ENGLISH).take(4))
    }

    @Test fun moreWordsEachWithAnExample() {
        assertTrue(TeachWords.FALLBACK.size >= 20)
        assertTrue(TeachWords.FALLBACK_ENGLISH.size >= 20)
        // Every bundled word has a sentence that really uses it, in the same script.
        (TeachWords.FALLBACK + TeachWords.FALLBACK_ENGLISH).forEach { w ->
            val sentence = TeachWords.example(w)
            assertTrue(w, sentence.lowercase().contains(w))
        }
        TeachWords.FALLBACK.forEach { assertTrue(it, TeachWords.example(it).any { c -> c in 'ऀ'..'ॿ' }) }
        TeachWords.FALLBACK_ENGLISH.forEach { assertTrue(it, TeachWords.example(it).none { c -> c in 'ऀ'..'ॿ' }) }
        // Every word has an example now: common book words have their own sentence...
        assertEquals("We play in the park.", TeachWords.example("we"))
        assertTrue(TeachWords.example("पेड़").contains("पेड़"))
        // ...and any other word (the child's own tricky word) gets a simple sentence around it.
        assertTrue(TeachWords.example("dinosaur").contains("dinosaur"))
        assertTrue(TeachWords.example("गुब्बारा").contains("गुब्बारा"))
        assertTrue(TeachWords.example("गुब्बारा").any { c -> c in 'ऀ'..'ॿ' })
        // Words stay child-safe.
        TeachWords.EXAMPLES.values.forEach { s ->
            listOf("wrong", "incorrect", "fail", "test", "score").forEach { bad -> assertFalse(s, s.lowercase().contains(bad)) }
        }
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

    @Test fun nextWordButtonOnlyAfterTheWordIsRead() {
        assertTrue(TeachWords.learned(ReadAloudOutcome.MATCHED))
        assertTrue(TeachWords.learned(ReadAloudOutcome.CLOSE))
        listOf(null, ReadAloudOutcome.TRY_AGAIN, ReadAloudOutcome.NOTHING_HEARD, ReadAloudOutcome.UNAVAILABLE).forEach {
            assertFalse(it.toString(), TeachWords.learned(it))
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

    @Test fun highlightFindsTheWholeWordOnly() {
        assertEquals(4..6, TeachWords.highlight("The cat is on the mat.", "cat"))
        assertEquals(0..2, TeachWords.highlight("Cat and dog.", "cat"))
        assertEquals(null, TeachWords.highlight("I catch the ball.", "cat"))
        assertEquals(5..9, TeachWords.highlight("मेरी किताब नई है।", "किताब"))
        assertEquals(null, TeachWords.highlight("पानी में मछलियाँ हैं।", "मछली"))
    }

    @Test fun hintSoundsOutThenSaysTheWord() {
        assertEquals(listOf("कि", "ता", "ब", "किताब"), TeachWords.hintParts(listOf("कि", "ता", "ब"), "किताब"))
        assertEquals(listOf("cat"), TeachWords.hintParts(listOf("cat"), "cat"))
    }
}
