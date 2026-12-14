package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechLogicTest {

    @Test
    fun speakableTextForBlocks() {
        assertEquals("इ", SpeakableText.forTts("ि", Lang.HINDI))
        assertEquals("इ", SpeakableText.forTts("◌ि", Lang.HINDI))
        assertEquals("आ", SpeakableText.forTts("ा", Lang.HINDI))
        assertEquals("अं", SpeakableText.forTts("ं", Lang.HINDI))
        assertEquals("त", SpeakableText.forTts("त्", Lang.HINDI))
        assertEquals("क्ष", SpeakableText.forTts("क्ष", Lang.HINDI))
        assertEquals("किताब", SpeakableText.forTts("किताब।", Lang.HINDI))
        assertEquals("हिंदी", SpeakableText.forTts("\"हिंदी\"", Lang.HINDI))
        assertEquals("book", SpeakableText.forTts("book.", Lang.ENGLISH))
        assertEquals("", SpeakableText.forTts("।", Lang.HINDI))
        assertEquals("क्ष", SpeakableText.forTts("क्‍ष", Lang.HINDI))
    }

    private val voices = listOf(
        VoiceInfo("hi-in-x-net", "hi-IN", networkRequired = true, quality = 500),
        VoiceInfo("hi-in-x-local", "hi-IN", quality = 400),
        VoiceInfo("hi-in-x-low", "hi-IN", quality = 200),
        VoiceInfo("en-us-x-local", "en-US", quality = 400),
        VoiceInfo("en-gb-x-missing", "en-GB", notInstalled = true),
    )

    @Test
    fun picksBestOfflineVoice() {
        assertEquals("hi-in-x-local", VoicePicker.pick(voices, Lang.HINDI)?.name)
        // en-IN missing, en-GB not installed: falls back to en-US
        assertEquals("en-us-x-local", VoicePicker.pick(voices, Lang.ENGLISH)?.name)
    }

    @Test
    fun prefersIndianEnglish() {
        val v = voices + VoiceInfo("en-in-x-local", "en_IN", quality = 300)
        assertEquals("en-in-x-local", VoicePicker.pick(v, Lang.ENGLISH)?.name)
    }

    @Test
    fun neverPicksNetworkVoice() {
        val onlyNet = listOf(VoiceInfo("hi-net", "hi-IN", networkRequired = true))
        assertNull(VoicePicker.pick(onlyNet, Lang.HINDI))
        assertNull(VoicePicker.pick(emptyList(), Lang.HINDI))
        // English voices never stand in for Hindi
        assertNull(VoicePicker.pick(listOf(VoiceInfo("en", "en-IN")), Lang.HINDI))
    }

    @Test
    fun localeMatching() {
        assertTrue(VoicePicker.matches("hi-IN", "hi-IN"))
        assertTrue(VoicePicker.matches("hi_in", "hi-IN"))
        assertTrue(VoicePicker.matches("hi-IN", "hi"))
        assertFalse(VoicePicker.matches("hi-IN", "en"))
        assertFalse(VoicePicker.matches("en-US", "en-IN"))
    }

    @Test
    fun partsPlanHasGaps() {
        val plan = SpeechPlanner.plan(listOf("कि", "ता", "ब"), Lang.HINDI, 250)
        assertEquals(
            listOf(
                SpeechStep.Say("कि"), SpeechStep.Pause(250), SpeechStep.Say("ता"), SpeechStep.Pause(250), SpeechStep.Say("ब"),
            ),
            plan,
        )
        assertEquals(listOf(SpeechStep.Say("क"), SpeechStep.Say("इ")), SpeechPlanner.plan(listOf("क", "ि", "।"), Lang.HINDI, 0))
        assertTrue(SpeechPlanner.plan(emptyList(), Lang.ENGLISH, 250).isEmpty())
    }

    @Test
    fun repeatGuardDropsQuickRepeatsOnly() {
        var t = 0L
        val g = RepeatGuard(600) { t }
        assertTrue(g.allow("किताब", Lang.HINDI))
        t = 300
        assertFalse(g.allow("किताब", Lang.HINDI))
        assertTrue(g.allow("book", Lang.ENGLISH))
        t = 400
        assertTrue(g.allow("किताब", Lang.HINDI))
        t = 2_000
        assertTrue(g.allow("किताब", Lang.HINDI))
        g.reset()
        assertTrue(g.allow("किताब", Lang.HINDI))
    }
}
