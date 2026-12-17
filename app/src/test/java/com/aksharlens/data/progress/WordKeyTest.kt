package com.aksharlens.data.progress

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.ProfileAssembler
import org.junit.Assert.assertEquals
import org.junit.Test

class WordKeyTest {
    @Test fun caseAndPunctuationMakeOneWord() {
        assertEquals("book", WordKey.of("Book"))
        assertEquals("book", WordKey.of(" book, "))
        assertEquals(listOf("book", "pen"), WordKey.distinct(listOf("Book", "book", "BOOK.", "Pen")))
    }

    @Test fun hindiIsKeptWhole() {
        assertEquals("किताब", WordKey.of("किताब।"))
        assertEquals("कि", WordKey.of("कि"))
        assertEquals(listOf("किताब"), WordKey.distinct(listOf("किताब", "किताब")))
    }

    @Test fun lensAndReadAloudSignalsUseOneKey() {
        assertEquals(Signals.lensWord("Book", Lang.ENGLISH).first().id, Signals.readAloud("book", Lang.ENGLISH, true).first().id)
    }
}

class TrickyWordCaseTest {
    @Test fun profileListsBookOnceInLowerCase() {
        val p = ProfileAssembler.assemble(ChildProfile(firstName = "A", age = 7), null, listOf("Book", "book", "पानी"), null)!!
        assertEquals(listOf("book", "पानी"), p.trickyWords)
    }
}
