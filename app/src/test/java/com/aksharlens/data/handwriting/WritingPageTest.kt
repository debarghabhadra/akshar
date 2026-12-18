package com.aksharlens.data.handwriting

import com.aksharlens.data.progress.Outcome
import com.aksharlens.data.progress.SkillKind
import com.aksharlens.data.progress.Signals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WritingPageTest {
    @Test
    fun swappedLettersAreMarked() {
        val m = WritingMarks.of("girl", "gril", emptyList())
        assertEquals("gril", m.letters.joinToString("") { it.letter.toString() })
        assertEquals(listOf(LetterMark.SAME, LetterMark.CHANGED, LetterMark.CHANGED, LetterMark.SAME), m.letters.map { it.mark })
        assertTrue(m.notes.any { "order" in it })
    }

    @Test
    fun missingAndExtraLetters() {
        val missing = WritingMarks.of("frend", "fend", emptyList())
        assertEquals("fend", missing.letters.joinToString("") { it.letter.toString() })
        assertTrue(missing.letters[1].missingBefore)
        assertFalse(missing.missingAtEnd)
        val atEnd = WritingMarks.of("cats", "cat", emptyList())
        assertTrue(atEnd.missingAtEnd)
        val extra = WritingMarks.of("cup", "cupp", emptyList())
        assertEquals(1, extra.letters.count { it.mark == LetterMark.CHANGED })
    }

    @Test
    fun backwardsLetterWinsOverSame() {
        val m = WritingMarks.of("cat", "cat", listOf(0))
        assertEquals(LetterMark.BACKWARDS, m.letters[0].mark)
        assertEquals(listOf("c written backwards"), m.notes)
    }

    @Test
    fun noMeantWordStillShowsWhatWasWritten() {
        val m = WritingMarks.of("", "zog", listOf(0))
        assertEquals(listOf(LetterMark.BACKWARDS, LetterMark.SAME, LetterMark.SAME), m.letters.map { it.mark })
    }

    @Test
    fun backwardsLettersBecomeLetterShapeSignals() {
        val s = Signals.backwards(listOf("cat" to listOf(0), "cup" to listOf(0), "sun" to listOf(0)))
        assertEquals(listOf("c", "s"), s.map { it.id.key })
        assertTrue(s.all { it.id.kind == SkillKind.LETTER_SHAPE && it.outcome == Outcome.HELPED })
        assertEquals("wrote c backwards in cat", s[0].detail)
    }

    @Test
    fun pageRoundTrips() {
        val f = File.createTempFile("page", ".tsv")
        try {
            val store = WritingPageStore(f)
            val page = WritingPage(123L, listOf(PageWord("girl", "gril"), PageWord("cat", "cat", listOf(0), sure = false, guessed = true)))
            store.write(page)
            assertEquals(page, store.read())
            store.delete()
            assertEquals(null, store.read())
        } finally {
            f.delete()
        }
    }
}
