package com.aksharlens.ui.practise.write

import com.aksharlens.data.progress.WritingCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoReadingTest {
    @Test
    fun lettersReadAsDigitsOrMarksInsideEnglishWordsArePutBack() {
        assertEquals("dog", PhotoReading.fixWord("d0g"))
        assertEquals("ball", PhotoReading.fixWord("ba||"))
        assertEquals("ball", PhotoReading.fixWord("ba11"))
        assertEquals("sun", PhotoReading.fixWord("5un"))
        assertEquals("Lily", PhotoReading.fixWord("Li1y"))
    }

    @Test
    fun numbersHindiAndCleanWordsAreLeftAlone() {
        listOf("10", "2024", "3pm", "a1", "cat", "कमल", "किताब", "x", "").forEach { assertEquals(it, PhotoReading.fixWord(it)) }
    }

    @Test
    fun theWritingCheckSeesTheFixedWord() {
        // Before, "d0g" was checked as "dg": a missing letter the child never left out.
        assertEquals("dog", WritingCheck.normalise(PhotoReading.fixWord("d0g")))
        assertEquals(com.aksharlens.data.progress.WordCheck.Status.SAME, WritingCheck.check("dog", PhotoReading.fixWord("d0g")).status)
    }

    @Test
    fun faintPencilIsStretchedToFullContrast() {
        // Pale grey paper (200) with mid-grey pencil (150), and a few outliers.
        val px = IntArray(1000) { i -> val g = if (i % 10 == 0) 150 else 200; (0xFF shl 24) or (g * 0x010101) }
        px[0] = 0xFF000000.toInt(); px[1] = 0xFFFFFFFF.toInt()
        val out = PhotoReading.enhance(px)
        val pencil = out[10] and 0xFF
        val paper = out[11] and 0xFF
        assertTrue("pencil $pencil", pencil < 20)
        assertTrue("paper $paper", paper > 235)
        assertTrue(out.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun aPlainPhotoStaysGreyWithoutBlowingUp() {
        val flat = IntArray(50) { (0xFF shl 24) or (128 * 0x010101) }
        assertTrue(PhotoReading.enhance(flat).all { (it and 0xFF) == 128 })
        assertEquals(0, PhotoReading.enhance(IntArray(0)).size)
    }

    @Test
    fun junkFromASidewaysReadingDoesNotCountAsLetters() {
        assertEquals(6, PhotoReading.letters(listOf("cat", "dog", "~/.", "1l|")))
    }
}
