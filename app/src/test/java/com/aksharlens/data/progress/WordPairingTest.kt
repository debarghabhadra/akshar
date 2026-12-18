package com.aksharlens.data.progress

import org.junit.Assert.assertEquals
import org.junit.Test

class WordPairingTest {
    @Test fun alignsOneToOne() {
        assertEquals(listOf("the" to "the", "dog" to "bog", "ran" to "ran"), WordPairing.align(listOf("The", "dog", "ran."), listOf("the", "bog", "ran")))
    }

    @Test fun skippedWordDoesNotShiftTheRest() {
        assertEquals(listOf("the" to "the", "big" to "", "dog" to "dog", "ran" to "rna"),
            WordPairing.align(listOf("the", "big", "dog", "ran"), listOf("the", "dog", "rna")))
    }

    @Test fun extraWrittenWordIsDropped() {
        assertEquals(listOf("my" to "my", "cat" to "cat"), WordPairing.align(listOf("my", "cat"), listOf("my", "my", "cat")))
    }

    @Test fun hindiAlign() {
        assertEquals(listOf("मेरा" to "मेरा", "घर" to "धर"), WordPairing.align(listOf("मेरा", "घर"), listOf("मेरा", "धर")))
    }

    @Test fun guessFromVocabulary() {
        val g = WordPairing.guess(listOf("gril", "fone", "xyzzy", "bed"), listOf("girl", "phone", "bed", "dog"))
        assertEquals(listOf("girl" to "gril", "phone" to "fone", null to "xyzzy", "bed" to "bed"), g)
    }

    @Test fun realWordsStayAndGuessesStartAlike() {
        // Prabhat's page "He walke to Schol", read as "he walket to skol".
        val g = WordPairing.guess(listOf("he", "walket", "to", "skol"), listOf("when", "meant", "school"))
        assertEquals(listOf("he" to "he", "walked" to "walket", "to" to "to", "school" to "skol"), g)
        assertEquals("when" to "wen", WordPairing.guess(listOf("wen"), listOf("when")).single())
        assertEquals(null, WordPairing.guess(listOf("he"), emptyList()).single().first?.takeIf { it != "he" })
    }

    @Test fun alignLeavesNonsensePairsBlank() {
        assertEquals(listOf("" to "he", "" to "skol"), WordPairing.align(listOf("when", "meant"), listOf("he", "skol")))
    }

    @Test fun alignKeepsMisreadWordsInTheirPlace() {
        // Prabhat's dictated page "I like going to the zoo. My mother likes candy", read badly.
        val meant = "I like going to the zoo. My mother likes candy".split(" ")
        val read = listOf("i", "lieke", "goeng", "tr", "thi", "zuc", "my", "mattar", "viker", "ifiaribiy")
        assertEquals(
            listOf("i" to "i", "like" to "lieke", "going" to "goeng", "to" to "tr", "the" to "thi", "zoo" to "zuc",
                "my" to "my", "mother" to "mattar", "likes" to "viker", "candy" to "ifiaribiy"),
            WordPairing.align(meant, read),
        )
    }

    @Test fun anchoredRunsNeedLikeNeighboursAndShortRuns() {
        val t = true; val f = false
        // between two like pairs: kept
        assertEquals(listOf(f, t, f), WordPairing.anchoredRuns(listOf(t, t, t), listOf(t, f, t)))
        // at the end after a like pair: kept
        assertEquals(listOf(f, f, t, t), WordPairing.anchoredRuns(listOf(t, t, t, t), listOf(t, t, f, f)))
        // a run of three is too long
        assertEquals(listOf(f, f, f, f, f, f), WordPairing.anchoredRuns(listOf(t, t, t, t, t, t), listOf(t, t, f, f, f, t)))
        // fewer than half alike: nothing kept
        assertEquals(listOf(f, f, f), WordPairing.anchoredRuns(listOf(t, t, t), listOf(f, t, f)))
        // a skipped word (not paired) next to it is no anchor
        assertEquals(listOf(f, f, f, f), WordPairing.anchoredRuns(listOf(t, t, f, t), listOf(t, t, f, f)))
    }
}
