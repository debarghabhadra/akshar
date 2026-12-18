package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.Lang
import com.aksharlens.language.speech.SpeakableText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WriteSpeechTest {
    @Test fun ollieSaysJustTheWordTwice() {
        assertEquals("cat, cat", WriteSpeech.prompt("cat"))
        assertEquals("घर, घर", WriteSpeech.prompt("घर"))
        // No lead-in phrase such as "The word is".
        assertFalse(WriteSpeech.prompt("cat").contains("word", ignoreCase = true))
        assertFalse(WriteSpeech.prompt("घर").contains("शब्द"))
    }

    @Test fun theVoiceSaysThePromptUnchanged() {
        // The speaker cleans text before speaking; both words must come through.
        Lang.entries.forEach { l ->
            WriteWords.forLang(l).forEach { w -> assertEquals(WriteSpeech.prompt(w), SpeakableText.forTts(WriteSpeech.prompt(w), l)) }
        }
    }
}
