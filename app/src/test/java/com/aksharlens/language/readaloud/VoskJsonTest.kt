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

    @Test fun onlyTheTopGuessCounts() {
        val json = "{\"alternatives\" : [{\"confidence\" : 1.2, \"text\" : \"look\"}, {\"confidence\" : 0.9, \"text\" : \"book\"}]}"
        assertEquals(listOf("look"), VoskJson.best(json))
        assertEquals(ReadAloudOutcome.TRY_AGAIN, VoskJson.combine("book", VoskJson.best(json), "", Lang.ENGLISH))
        assertEquals(emptyList<String>(), VoskJson.best("{\"text\" : \"\"}"))
    }

    @Test fun wordsTheRecogniserWasUnsureOfDoNotCount() {
        val sure = "{\n  \"result\" : [{\n      \"conf\" : 0.98,\n      \"end\" : 1.2,\n      \"start\" : 0.6,\n      \"word\" : \"पानी\"\n    }],\n  \"text\" : \"पानी\"\n}"
        assertEquals(listOf("पानी" to 0.98), VoskJson.words(sure))
        assertEquals(listOf("पानी"), VoskJson.sure(sure))
        assertFalse(VoskJson.hasUnsure(sure))
        // A mumble forced into the expected word with low confidence is not a reading of it.
        val guess = "{\"result\" : [{\"conf\" : 0.41, \"end\" : 1.0, \"start\" : 0.5, \"word\" : \"पानी\"}], \"text\" : \"पानी\"}"
        assertEquals(emptyList<String>(), VoskJson.sure(guess))
        assertTrue(VoskJson.hasUnsure(guess))
        assertEquals(ReadAloudOutcome.TRY_AGAIN, VoskJson.combine("पानी", VoskJson.sure(guess), "", Lang.HINDI, unsure = true))
        // An unsure extra sound next to a clear word is dropped, and the clear word still counts.
        val mixed = "{\"result\" : [{\"conf\" : 0.3, \"word\" : \"the\"}, {\"conf\" : 0.95, \"word\" : \"book\"}], \"text\" : \"the book\"}"
        assertEquals(listOf("book"), VoskJson.sure(mixed))
        assertEquals(ReadAloudOutcome.MATCHED, VoskJson.combine("book", VoskJson.sure(mixed), "", Lang.ENGLISH, unsure = true))
        // Results without word confidences are used as they are.
        assertEquals(listOf("पानी"), VoskJson.sure("{\"text\" : \"पानी\"}"))
    }

    @Test fun combineIsKindButHonest() {
        // The word-only recogniser alone is not enough: it guesses the word for almost any sound.
        assertEquals(ReadAloudOutcome.TRY_AGAIN, VoskJson.combine("पानी", emptyList(), "पानी", Lang.HINDI))
        assertEquals(ReadAloudOutcome.TRY_AGAIN, VoskJson.combine("पानी", listOf("रानी"), "पानी", Lang.HINDI))
        // ...but it lifts a near reading of a long word to MATCHED.
        assertEquals(ReadAloudOutcome.MATCHED, VoskJson.combine("किताब", listOf("कीताब"), "किताब", Lang.HINDI))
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
        // Unpacked at build time by prepareVoskAssets (app/build.gradle.kts), which runs before tests.
        val assets = "build/generated/voskAssets"
        val list = File("$assets/vosk/files.txt").readLines()
        for (lang in listOf("hi", "en")) {
            for (f in listOf("am/final.mdl", "graph/HCLr.fst", "graph/Gr.fst", "conf/model.conf", "ivector/final.ie")) {
                assertTrue("$lang/$f", "vosk/$lang/$f" in list)
                assertTrue(File("$assets/vosk/$lang/$f").length() > 0)
            }
        }
    }

    @Test fun wordOnlyRecogniserNeedsAVoice() {
        // Hum or a tap on the table: the word-only recogniser may still "hear" the word.
        assertEquals(ReadAloudOutcome.NOTHING_HEARD, VoskJson.combine("पानी", emptyList(), "पानी", Lang.HINDI, voiced = false))
        assertEquals(ReadAloudOutcome.TRY_AGAIN, VoskJson.combine("पानी", emptyList(), "पानी", Lang.HINDI, voiced = true))
        // The free recogniser's own words still count without the voice gate.
        assertEquals(ReadAloudOutcome.MATCHED, VoskJson.combine("book", listOf("book"), "", Lang.ENGLISH, voiced = false))
    }

    @Test fun voiceActivityIgnoresSteadyRoomNoise() {
        val room = VoiceActivity().apply { repeat(40) { addLevel(300.0) } }
        assertEquals(false, room.voiced())
        val silence = VoiceActivity().apply { repeat(40) { addLevel(20.0) } }
        assertEquals(false, silence.voiced())
        val child = VoiceActivity().apply { repeat(30) { addLevel(150.0) }; repeat(6) { addLevel(1_500.0) } }
        assertTrue(child.voiced())
        val click = VoiceActivity().apply { repeat(30) { addLevel(150.0) }; addLevel(5_000.0) }
        assertEquals(false, click.voiced())
    }
}
