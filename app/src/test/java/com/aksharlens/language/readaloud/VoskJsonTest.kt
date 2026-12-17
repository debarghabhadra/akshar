package com.aksharlens.language.readaloud

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudOutcome
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoskJsonTest {
    @Test fun readsTextsAndAlternatives() {
        assertEquals(listOf("पानी"), VoskJson.texts("{\n  \"text\" : \"पानी\"\n}"))
        assertEquals(listOf("the book", "a book"), VoskJson.texts("{\"alternatives\" : [{\"confidence\" : 1.2, \"text\" : \"the book\"}, {\"confidence\" : 0.9, \"text\" : \"a book\"}, {\"text\" : \"[unk]\"}]}"))
        assertEquals(listOf("पानी"), VoskJson.texts("{\"text\" : \"\\u092a\\u093e\\u0928\\u0940\"}"))
        assertEquals("पा", VoskJson.partial("{\"partial\" : \"पा\"}"))
        assertEquals(emptyList<String>(), VoskJson.texts("{\"text\" : \"\"}"))
    }

    @Test fun grammarHasTheWordAndUnknown() {
        assertEquals("[\"पानी\",\"[unk]\"]", VoskJson.grammar("पानी"))
        assertEquals("[\"ice cream\",\"ice\",\"cream\",\"[unk]\"]", VoskJson.grammar("ice cream"))
    }

    @Test fun combineIsKindButHonest() {
        assertEquals(ReadAloudOutcome.MATCHED, VoskJson.combine("पानी", emptyList(), "पानी", Lang.HINDI))
        assertEquals(ReadAloudOutcome.MATCHED, VoskJson.combine("book", listOf("a book"), "", Lang.ENGLISH))
        assertEquals(ReadAloudOutcome.CLOSE, VoskJson.combine("water", listOf("watr"), "", Lang.ENGLISH))
        assertEquals(ReadAloudOutcome.TRY_AGAIN, VoskJson.combine("water", listOf("elephant"), "", Lang.ENGLISH))
        assertEquals(ReadAloudOutcome.NOTHING_HEARD, VoskJson.combine("water", emptyList(), "", Lang.ENGLISH))
    }

    @Test fun micOnlyWhenTheModelsArePacked() {
        assertTrue(VoskAssets.packed(arrayOf("hi", "en", "files.txt")))
        // An APK built from a clone without the models: Teach Ollie must hide the mic.
        assertFalse(VoskAssets.packed(emptyArray()))
        assertFalse(VoskAssets.packed(arrayOf("hi", "en")))
        assertFalse(VoskAssets.packed(null))
    }

    @Test fun cancelStopsOnlyListensStartedBeforeIt() {
        val tickets = ListenTickets()
        val first = tickets.take()
        assertTrue(tickets.isCurrent(first))
        tickets.cancel()
        assertFalse(tickets.isCurrent(first))
        // A new listen after the cancel is current, and does not revive the cancelled one.
        val second = tickets.take()
        assertTrue(tickets.isCurrent(second))
        assertFalse(tickets.isCurrent(first))
        tickets.cancel()
        assertFalse(tickets.isCurrent(second))
    }

    @Test fun bothModelsAreBundled() {
        val list = File("src/main/assets/vosk/files.txt").readLines()
        for (lang in listOf("hi", "en")) {
            for (f in listOf("am/final.mdl", "graph/HCLr.fst", "graph/Gr.fst", "conf/model.conf", "ivector/final.ie")) {
                assertTrue("$lang/$f", "vosk/$lang/$f" in list)
                assertTrue(File("src/main/assets/vosk/$lang/$f").length() > 0)
            }
        }
    }
}
