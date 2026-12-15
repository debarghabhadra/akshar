package com.aksharlens.language.matra

import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.MatraSpec
import com.aksharlens.core.fakes.FakeWordDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatraMotionTest {
    private val decoder = MatraWordDecoder()

    @Test
    fun leftMatraStartsInItsWrittenPlace() {
        val ki = FakeWordDecoder.KITAAB.syllables[0].glyphs // क, ि
        assertEquals(listOf(1, -1), MatraMotion.slotShifts(ki))
        val taa = FakeWordDecoder.KITAAB.syllables[1].glyphs
        assertEquals(listOf(0, 0), MatraMotion.slotShifts(taa))
        val hin = decoder.decode("हिंदी").syllables[0].glyphs // ह ि ं
        assertEquals(listOf(1, -1, 0), MatraMotion.slotShifts(hin))
    }

    @Test
    fun detectsLeftMatra() {
        assertTrue(MatraMotion.hasLeftMatra(FakeWordDecoder.KITAAB))
        assertTrue(MatraMotion.hasLeftMatra(decoder.decode("त्रिभुज")))
        assertFalse(MatraMotion.hasLeftMatra(decoder.decode("कमल")))
        assertFalse(MatraMotion.hasLeftMatra(decoder.decode("दीदी"))) // ी is written after
        assertFalse(MatraMotion.hasLeftMatra(decoder.decode("reading")))
    }

    @Test
    fun timingStaysGentle() {
        assertEquals(0L, MatraMotion.entryDelayMs(0))
        assertEquals(120L, MatraMotion.entryDelayMs(2))
        // किताब has 5 blocks: last one starts at 240 ms, ends at 420, then a 250 ms hold.
        assertEquals(670L, MatraMotion.slideDelayMs(5))
        assertTrue("slide ≤ 400 ms", MatraSpec.LEFT_MATRA_SLIDE_MS <= 400)
        assertTrue("block entry ≤ 400 ms", MatraMotion.BLOCK_ENTER_MS <= 400)
        assertTrue(MatraMotion.CAPTION_FADE_MS <= 400)
    }

    @Test
    fun blockTextAndContrast() {
        val g = decoder.decode("हिंदी").glyphs
        assertEquals("◌ि", MatraMotion.blockText(g[1]))
        assertEquals("◌ं", MatraMotion.blockText(g[2]))
        assertEquals("ह", MatraMotion.blockText(g[0]))
        assertFalse(MatraMotion.usesDarkText(g[0])) // teal → white text
        assertTrue(MatraMotion.usesDarkText(g[1])) // coral matra → dark text
        assertTrue(MatraMotion.usesDarkText(g[3])) // amber slot → dark text
        assertEquals(ColourRole.CONJUNCT, decoder.decode("क्षमा").glyphs[0].role)
    }

    @Test
    fun captionIsChildSafe() {
        val banned = listOf("wrong", "incorrect", "fail", "test", "score", "dyslexia", "diagnosis")
        banned.forEach { assertFalse(MatraMotion.LEFT_MATRA_CAPTION.contains(it, ignoreCase = true)) }
    }
}
