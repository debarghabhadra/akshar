package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.Lang
import com.aksharlens.language.speech.SpeakableText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteSpeechTest {
    @Test fun theWordIsSaidInsideAShortPhraseAndComesLast() {
        assertEquals("The word is cat", WriteSpeech.prompt("cat", Lang.ENGLISH))
        assertEquals("शब्द है घर", WriteSpeech.prompt("घर", Lang.HINDI))
        listOf("cat" to Lang.ENGLISH, "fish" to Lang.ENGLISH, "घड़ी" to Lang.HINDI, "कुर्सी" to Lang.HINDI).forEach { (w, l) ->
            assertTrue(WriteSpeech.prompt(w, l).endsWith(w))
        }
    }

    @Test fun theVoiceSaysThePhraseUnchanged() {
        // The speaker cleans text before speaking; the phrase must come through whole.
        WriteWords.forLang(Lang.ENGLISH).forEach { w -> assertEquals(WriteSpeech.prompt(w, Lang.ENGLISH), SpeakableText.forTts(WriteSpeech.prompt(w, Lang.ENGLISH), Lang.ENGLISH)) }
        WriteWords.forLang(Lang.HINDI).forEach { w -> assertEquals(WriteSpeech.prompt(w, Lang.HINDI), SpeakableText.forTts(WriteSpeech.prompt(w, Lang.HINDI), Lang.HINDI)) }
    }
}
