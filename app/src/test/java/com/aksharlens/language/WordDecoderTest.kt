package com.aksharlens.language

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Word decoder basics: akshara and syllable splits (docs/TESTING.md §1.1–1.2).
 */
class WordDecoderTest {
    @Test
    fun decodesKitaab() {
        val d = LanguageModule.wordDecoder().decode("किताब")
        assertEquals(Lang.HINDI, d.lang)
        assertEquals("ki • taa • b", d.phoneticGuide)
        assertTrue(d.syllables.isNotEmpty())
    }

    @Test
    fun stripsDandaBeforeDecoding() {
        assertEquals("किताब", LanguageModule.wordDecoder().decode("किताब।").original)
    }
}
