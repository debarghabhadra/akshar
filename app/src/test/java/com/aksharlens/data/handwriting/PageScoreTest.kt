package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PageScoreTest {
    private val truth = listOf("I" to "I", "liek" to "like", "goeng" to "going", "to" to "to", "tha" to "the", "zoo" to "zoo")

    @Test fun misspellingReadAsWrittenCountsAsRight() {
        val s = PageScore.of(truth, listOf("i", "liek", "goeng", "to", "tha", "zoo").map { it to true })
        assertEquals(6, s.wordsOk); assertEquals(3, s.misspelt); assertEquals(3, s.kept); assertEquals(0, s.hidden)
        assertEquals(0, s.charErrors); assertEquals(6, s.sureOk)
    }

    @Test fun aFixedMisspellingIsHiddenNotRight() {
        val s = PageScore.of(truth, listOf("i", "like", "goeng", "to", "tha", "zoo").map { it to false })
        assertEquals(5, s.wordsOk); assertEquals(2, s.kept); assertEquals(1, s.hidden); assertEquals(0, s.sure)
    }

    @Test fun missedAndExtraWordsLineUp() {
        // "goeng" missed, a stray "i" at the end
        val s = PageScore.of(truth, listOf("i", "liek", "to", "tha", "zoo", "i").map { it to true })
        assertEquals(5, s.wordsOk); assertEquals(3, s.correctOk)
        assertTrue(s.summary().startsWith("words 83.3% (5/6)"))
    }

    @Test fun totalsAdd() {
        val a = PageScore(words = 2, wordsOk = 1); val b = PageScore(words = 3, wordsOk = 3)
        assertEquals(PageScore(words = 5, wordsOk = 4), a + b)
    }

    @Test fun bundledSheetsParse() {
        val f = listOf("src/main/assets/handwriting/test_sheets.txt", "app/src/main/assets/handwriting/test_sheets.txt").map(::File).first { it.exists() }
        val sheets = TestSheets.parse(f.readText())
        assertEquals((1..12).toList(), sheets.map { it.number })
        assertEquals(241, sheets.sumOf { it.words.size })
        assertEquals("liek" to "like", sheets[0].words[1])
        assertEquals("wantto" to "want to", sheets[8].words[1])
    }
}
