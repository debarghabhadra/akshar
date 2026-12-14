package com.aksharlens.language.matra

import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.MatraSpec
import com.aksharlens.core.fakes.DemoPage
import com.aksharlens.core.fakes.FakeWordDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatraWordDecoderTest {
    private val decoder = MatraWordDecoder()

    @Test
    fun kitaabMatchesTheFake() {
        val real = decoder.decode("किताब")
        val fake = FakeWordDecoder.KITAAB
        fun key(w: com.aksharlens.core.contracts.DecodedWord) =
            w.glyphs.map { listOf(it.text, it.role, it.writtenIndex, it.spokenIndex, it.colourSlot) }
        assertEquals(key(fake), key(real))
        assertEquals(fake, real) // the whole DecodedWord, aksharas and phonetics included
    }

    @Test
    fun leftMatraIsSpokenAfterButWrittenFirst() {
        val g = decoder.decode("त्रिभुज").glyphs
        assertEquals(listOf("त्र", "ि", "भ", "ु", "ज"), g.map { it.text })
        val tra = g[0]
        val i = g[1]
        assertEquals(ColourRole.CONJUNCT, tra.role)
        assertTrue(i.writtenIndex < tra.writtenIndex)
        assertTrue(i.spokenIndex > tra.spokenIndex)
        assertEquals("◌ि", i.displayText)
    }

    @Test
    fun rolesAndColours() {
        val w = decoder.decode("हिंदी")
        assertEquals(
            listOf(ColourRole.CONSONANT, ColourRole.MATRA, ColourRole.MODIFIER, ColourRole.CONSONANT, ColourRole.MATRA),
            w.glyphs.map { it.role },
        )
        // matras always coral; consonant colours cycle per akshara
        w.glyphs.filter { it.role == ColourRole.MATRA }.forEach { assertEquals(MatraSpec.CORAL, MatraSpec.colourFor(it)) }
        assertEquals(MatraSpec.TEAL, MatraSpec.colourFor(w.glyphs[0]))
        assertEquals(MatraSpec.AMBER, MatraSpec.colourFor(w.glyphs[3]))
        assertEquals("hin • dii", w.phoneticGuide)
        // ि on हिं: matra written first, modifier stays after consonant
        val (h, i, n) = w.glyphs.take(3)
        assertEquals(listOf(1, 0, 2), listOf(h.writtenIndex, i.writtenIndex, n.writtenIndex))
    }

    @Test
    fun independentVowelAndHalant() {
        val anaar = decoder.decode("अनार")
        assertEquals(ColourRole.INDEPENDENT_VOWEL, anaar.glyphs[0].role)
        val jagat = decoder.decode("जगत्")
        assertEquals(ColourRole.HALANT, jagat.glyphs.last().role)
        assertEquals("त्", jagat.glyphs.last().text)
        assertEquals("ja • ga • t", jagat.phoneticGuide)
    }

    @Test
    fun indexesAreAPermutation() {
        listOf("किताब", "विद्यालय", "क्षत्रिय", "हिंदी", "चाँद", "दुःख", "मिठाई", "प्रकृति", "धन्यवाद").forEach { word ->
            val g = decoder.decode(word).glyphs
            assertEquals(word, g.indices.toList(), g.map { it.spokenIndex })
            assertEquals(word, g.indices.toList(), g.map { it.writtenIndex }.sorted())
            assertEquals(word, decoder.decode(word).syllables.joinToString("") { it.text })
        }
    }

    @Test
    fun english() {
        val w = decoder.decode("Reading,")
        assertEquals(Lang.ENGLISH, w.lang)
        assertEquals("Reading", w.original)
        assertEquals(listOf("Read", "ing"), w.syllables.map { it.text })
        assertEquals("read • ing", w.phoneticGuide)
        assertTrue(w.glyphs.all { it.role == ColourRole.LATIN_SYLLABLE })
        assertEquals(listOf(0, 1), w.glyphs.map { it.colourSlot })
        assertTrue(w.aksharas.isEmpty())
        assertEquals("book", decoder.decode("book.").phoneticGuide)
    }

    @Test
    fun cleansPunctuationAndJoiners() {
        assertEquals("किताब", decoder.decode("किताब।").original)
        assertEquals("है", decoder.decode("है॥").original)
        assertEquals("किताबें", decoder.decode("“किताबें”").original)
        assertEquals(decoder.decode("क्षमा").glyphs, decoder.decode("क्‍षमा").glyphs)
    }

    @Test
    fun emptyWordsDoNotCrash() {
        assertTrue(decoder.decode("").syllables.isEmpty())
        assertTrue(decoder.decode("।").syllables.isEmpty())
        assertTrue(decoder.decode("  ").glyphs.isEmpty())
    }

    @Test
    fun everyDemoPageWordDecodes() {
        DemoPage.page.words.forEach { w ->
            val d = decoder.decode(w.text)
            assertTrue(w.text, d.syllables.isNotEmpty())
            assertTrue(w.text, d.phoneticGuide.isNotBlank())
        }
    }
}
