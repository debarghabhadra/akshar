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

    private val letters = VoiceClips.parse(
        "hi\tकि\tvoice/hi/ki.mp3\nhi\tता\tvoice/hi/taa.mp3\nhi\tब\tvoice/hi/b.mp3\nhi\tइ\tvoice/hi/i.mp3\nhi\tत\tvoice/hi/t.mp3",
    )

    @Test fun loneMatraAndHalfLetterUseTheSoundClip() {
        assertEquals("voice/hi/i.mp3", letters.findSayable("ि", Lang.HINDI))
        assertEquals("voice/hi/t.mp3", letters.findSayable("त्", Lang.HINDI))
    }

    @Test fun partsPlayOnlyWhenEveryPartIsRecorded() {
        assertEquals(
            listOf("कि" to "voice/hi/ki.mp3", "ता" to "voice/hi/taa.mp3", "ब" to "voice/hi/b.mp3"),
            letters.forParts(listOf("कि", "ता", " ", "ब"), Lang.HINDI),
        )
        assertNull(letters.forParts(listOf("कि", "ता", "बों"), Lang.HINDI))
        assertNull(letters.forParts(emptyList(), Lang.HINDI))
    }
}
