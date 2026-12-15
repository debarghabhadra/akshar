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
}
