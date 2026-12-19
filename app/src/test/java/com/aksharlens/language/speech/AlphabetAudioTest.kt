package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlphabetAudioTest {
    private val json = """
        {"schema_version": 2, "license_status": "EVALUATION_ONLY_FREE_PLAN",
         "languages": {
           "english": {"char_to_asset": {"A": "assets/audio/alphabet/english/a.mp3", "a": "assets/audio/alphabet/english/a.mp3"},
                       "entries": [{"id": "a", "asset": "assets/audio/alphabet/english/a.mp3", "qa_status": "approved", "duration_ms": 555.4}]},
           "hindi": {"char_to_asset": {"\u0915\u093e": "assets/audio/alphabet/hindi/combos/ka/ka__aa_matra.mp3",
                                       "र्मि": "assets/audio/alphabet/hindi/combos/rma/rma__i_matra.mp3"},
                     "entries": [{"id": "rma__i_matra", "asset": "assets/audio/alphabet/hindi/combos/rma/rma__i_matra.mp3", "qa_status": "needs_regen", "ok": true, "x": null}]}
         }}
    """.trimIndent()

    @Test fun readsKeysDropsPrefixAndSkipsClipsToRedo() {
        val m = AlphabetAudio.parse(json)
        assertEquals("EVALUATION_ONLY_FREE_PLAN", m.licenseStatus)
        assertEquals(listOf("र्मि"), m.skipped)
        val clips = VoiceClips(m.entries)
        assertEquals("audio/alphabet/english/a.mp3", clips.find("A", Lang.ENGLISH))
        assertEquals("audio/alphabet/hindi/combos/ka/ka__aa_matra.mp3", clips.find("का", Lang.HINDI))
        assertNull(clips.find("र्मि", Lang.HINDI))
    }

    @Test fun bundleWinsOverRecordedLinesForTheSameGlyph() {
        val lines = listOf(VoiceClips.Entry(Lang.HINDI, "का", "voice/hi/old.mp3"), VoiceClips.Entry(Lang.HINDI, "किताब", "voice/hi/kitab.mp3"))
        val clips = VoiceClips(lines + AlphabetAudio.parse(json).entries)
        assertEquals("audio/alphabet/hindi/combos/ka/ka__aa_matra.mp3", clips.find("का", Lang.HINDI))
        assertEquals("voice/hi/kitab.mp3", clips.find("किताब", Lang.HINDI))
    }
}
