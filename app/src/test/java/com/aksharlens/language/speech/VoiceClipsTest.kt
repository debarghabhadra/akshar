package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceClipsTest {
    private val clips = VoiceClips.parse(
        """
        # lang	text	asset
        en	Cat	voice/en/cat.mp3
        en	Point just under a word with one finger.	voice/en/point.mp3
        hi	किताब	voice/hi/kitab.mp3
        xx	ignored	voice/xx/no.mp3
        en	missing asset
        """.trimIndent(),
    )

    @Test fun parseKeepsOnlyGoodLines() {
        assertEquals(3, clips.size)
        assertTrue(clips.has(Lang.ENGLISH))
        assertTrue(clips.has(Lang.HINDI))
    }

    @Test fun matchIgnoresCasePunctuationAndSpaces() {
        assertEquals("voice/en/cat.mp3", clips.find("cat", Lang.ENGLISH))
        assertEquals("voice/en/cat.mp3", clips.find("  CAT! ", Lang.ENGLISH))
        assertEquals("voice/en/point.mp3", clips.find("Point just under a word  with one finger", Lang.ENGLISH))
        assertEquals("voice/hi/kitab.mp3", clips.find("किताब।", Lang.HINDI))
    }

    @Test fun languageMustMatch() {
        assertNull(clips.find("cat", Lang.HINDI))
        assertNull(clips.find("किताब", Lang.ENGLISH))
    }

    @Test fun otherLinesHaveNoClip() {
        assertNull(clips.find("dog", Lang.ENGLISH))
        assertNull(clips.find("", Lang.ENGLISH))
        assertNull(clips.find("...", Lang.ENGLISH))
        assertFalse(VoiceClips.EMPTY.has(Lang.ENGLISH))
    }

    @Test fun keyKeepsMatrasAndDropsJoiners() {
        assertEquals("कि ताब", VoiceClips.key("कि,  ताब"))
        assertEquals("क्ष", VoiceClips.key("क्\u200Dष"))
        assertEquals("dont", VoiceClips.key("Don't"))
    }
}
