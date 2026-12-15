package com.aksharlens.language.akshara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TESTING §1.1 golden list (100 % must pass) plus edge cases. */
class DevanagariAksharaSplitterTest {
    private val splitter = DevanagariAksharaSplitter()
    private fun texts(word: String) = splitter.split(word).map { it.text }

    private val golden = listOf(
        "किताब" to "कि · ता · ब",
        "पढ़" to "प · ढ़",
        "कमल" to "क · म · ल",
        "क्षमा" to "क्ष · मा",
        "त्रिभुज" to "त्रि · भु · ज",
        "ज्ञान" to "ज्ञा · न",
        "श्रम" to "श्र · म",
        "विद्यालय" to "वि · द्या · ल · य",
        "हिंदी" to "हिं · दी",
        "चाँद" to "चाँ · द",
        "दुःख" to "दुः · ख",
        "अनार" to "अ · ना · र",
        "ईख" to "ई · ख",
        "स्कूल" to "स्कू · ल",
        "बच्चे" to "ब · च्चे",
        "मिठाई" to "मि · ठा · ई",
        "प्रकृति" to "प्र · कृ · ति",
        "पत्र" to "प · त्र",
        "जगत्" to "ज · ग · त्",
        "कौआ" to "कौ · आ",
        "ऋषि" to "ऋ · षि",
        "घर" to "घ · र",
        "लड़की" to "ल · ड़ · की",
        "गेंद" to "गें · द",
        "छोटी" to "छो · टी",
        "सड़क" to "स · ड़ · क",
        "धन्यवाद" to "ध · न्य · वा · द",
        "उल्लू" to "उ · ल्लू",
        "ज़मीन" to "ज़ · मी · न",
        "क्षत्रिय" to "क्ष · त्रि · य",
    )

    @Test
    fun goldenList() {
        val failures = golden.mapNotNull { (word, expected) ->
            val got = texts(word).joinToString(" · ")
            if (got == expected) null else "$word: expected $expected, got $got"
        }
        assertTrue("Failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun goldenListRomanisation() {
        val expected = mapOf(
            "किताब" to "ki • taa • b",
            "कमल" to "ka • ma • l",
            "क्षमा" to "ksha • maa",
            "त्रिभुज" to "tri • bhu • j",
            "ज्ञान" to "gyaa • n",
            "श्रम" to "shra • m",
            "विद्यालय" to "vi • dyaa • la • y",
            "हिंदी" to "hin • dii",
            "चाँद" to "chaan • d",
            "दुःख" to "duh • kh",
            "अनार" to "a • naa • r",
            "स्कूल" to "skuu • l",
            "बच्चे" to "ba • chche",
            "प्रकृति" to "pra • kri • ti",
            "पत्र" to "pa • tra",
            "जगत्" to "ja • ga • t",
            "घर" to "gha • r",
            "लड़की" to "la • r • kii",
            "सड़क" to "sa • ra • k",
            "धन्यवाद" to "dha • nya • vaa • d",
            "ज़मीन" to "za • mii • n",
            "क्षत्रिय" to "ksha • tri • y",
        )
        val failures = expected.mapNotNull { (word, guide) ->
            val got = splitter.split(word).joinToString(" • ") { it.romanized }
            if (got == guide) null else "$word: expected $guide, got $got"
        }
        assertTrue("Failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun kitaabParts() {
        val p = splitter.split("किताब")
        assertEquals("क", p[0].consonant)
        assertEquals("ि", p[0].matra)
        assertTrue(p[0].hasLeftMatra)
        assertFalse(p[1].hasLeftMatra)
        assertEquals("ा", p[1].matra)
        assertNull(p[2].matra)
        assertEquals(listOf("ki", "taa", "b"), p.map { it.romanized })
    }

    @Test
    fun conjunctsAreFlagged() {
        val p = splitter.split("क्षत्रिय")
        assertEquals(listOf(true, true, false), p.map { it.isConjunct })
        assertEquals("त्र", p[1].consonant)
        assertTrue("ि on a conjunct is still a left matra", p[1].hasLeftMatra)
        assertEquals("ज्ञ", splitter.split("ज्ञान")[0].consonant)
        assertEquals("gyaa", splitter.split("ज्ञान")[0].romanized)
    }

    @Test
    fun threeConsonantCluster() {
        // स्त्री: स + ् + त + ् + र + ी
        val p = splitter.split("स्त्री")
        assertEquals(listOf("स्त्री"), p.map { it.text })
        assertTrue(p[0].isConjunct)
        assertEquals("strii", p[0].romanized)
    }

    @Test
    fun modifiersAndIndependentVowels() {
        val hindi = splitter.split("हिंदी")[0]
        assertEquals(listOf("ं"), hindi.modifiers)
        assertTrue(hindi.hasLeftMatra)
        val chaand = splitter.split("चाँद")[0]
        assertEquals("ा", chaand.matra)
        assertEquals(listOf("ँ"), chaand.modifiers)
        val anaar = splitter.split("अनार")[0]
        assertEquals("", anaar.consonant)
        assertEquals("अ", anaar.independentVowel)
        assertNull(anaar.matra)
        // independent vowel with a modifier: अंगूर
        val angoor = splitter.split("अंगूर")
        assertEquals(listOf("अं", "गू", "र"), angoor.map { it.text })
        assertEquals(listOf("ं"), angoor[0].modifiers)
        assertEquals("an • guu • r", angoor.joinToString(" • ") { it.romanized })
    }

    @Test
    fun finalHalantStaysOnConsonant() {
        val p = splitter.split("जगत्")
        assertEquals("त्", p[2].consonant)
        assertFalse(p[2].isConjunct)
        assertNull(p[2].matra)
    }

    @Test
    fun precomposedAndDecomposedNuktaGiveSameResult() {
        val precomposed = "\u0932\u095C\u0915\u0940" // ल ड़(U+095C) क ी
        val decomposed = "\u0932\u0921\u093C\u0915\u0940" // ल ड ़ क ी
        assertEquals(splitter.split(decomposed), splitter.split(precomposed))
        assertEquals(listOf("ल", "ड़", "की"), texts(precomposed))
        assertEquals("ड़", splitter.split(precomposed)[1].consonant)
        // ज़ (U+095B) and फ़ (U+095E)
        assertEquals(texts("ज़मीन"), texts("\u095B\u092E\u0940\u0928"))
        assertEquals("fa • l", splitter.split("\u095E\u0932").joinToString(" • ") { it.romanized })
    }

    @Test
    fun nuktaRomanisation() {
        assertEquals("pa • rh", splitter.split("पढ़").joinToString(" • ") { it.romanized })
        assertEquals("za • mii • n", splitter.split("ज़मीन").joinToString(" • ") { it.romanized })
        assertEquals("qi • taa • b", splitter.split("क़िताब").joinToString(" • ") { it.romanized })
    }

    @Test
    fun punctuationIsStripped() {
        assertEquals(listOf("कि", "ता", "ब"), texts("किताब।"))
        assertEquals(listOf("कि", "ता", "ब"), texts("किताब,"))
        assertEquals(listOf("कि", "ता", "ब"), texts("\"किताब!\""))
        assertEquals(listOf("है"), texts("है॥"))
        assertEquals(listOf("प", "ढ़"), texts(" पढ़? "))
    }

    @Test
    fun zwjAndZwnjAreIgnored() {
        assertEquals(texts("क्ष"), texts("\u0915\u094D\u200D\u0937"))
        assertEquals(texts("क्ष"), texts("\u0915\u094D\u200C\u0937"))
        assertEquals(listOf("क्ष", "मा"), texts("\u0915\u094D\u200D\u0937\u092E\u093E"))
    }

    @Test
    fun emptyAndNonDevanagari() {
        assertTrue(splitter.split("").isEmpty())
        assertTrue(splitter.split("   ").isEmpty())
        assertTrue(splitter.split("book").isEmpty())
        assertTrue(splitter.split("।").isEmpty())
        assertTrue(splitter.split("१२३").isEmpty())
    }

    @Test
    fun textbookSentenceWords() {
        // Words from DemoPage and early primary Hindi readers.
        assertEquals(listOf("व", "ह"), texts("वह"))
        assertEquals(listOf("र", "हा"), texts("रहा"))
        assertEquals(listOf("है"), texts("है।"))
        assertEquals(listOf("सु", "ब", "ह"), texts("सुबह"))
        assertEquals(listOf("स", "म", "य"), texts("समय"))
        assertEquals(listOf("जा"), texts("जा"))
        assertEquals(listOf("र", "हे"), texts("रहे"))
        assertEquals(listOf("थे"), texts("थे"))
        assertEquals(listOf("प", "री", "क्षा"), texts("परीक्षा"))
        assertEquals(listOf("मि", "त्र"), texts("मित्र"))
        assertEquals(listOf("मा", "ता", "जी"), texts("माताजी"))
        assertEquals(listOf("आ", "म"), texts("आम"))
        assertEquals(listOf("ऊँ", "ट"), texts("ऊँट"))
        assertEquals(listOf("औ", "र"), texts("और"))
        assertEquals(listOf("ए", "क"), texts("एक"))
        assertEquals(listOf("डॉ", "क्ट", "र"), texts("डॉक्टर"))
        assertEquals(listOf("कृ", "पा"), texts("कृपा"))
        assertEquals(listOf("व", "र्षा"), texts("वर्षा"))
        assertEquals(listOf("सं", "सा", "र"), texts("संसार"))
    }

    @Test
    fun schwaDeletionInTheMiddle() {
        fun guide(w: String) = splitter.split(w).joinToString(" • ") { it.romanized }
        assertEquals("a • p • naa", guide("अपना"))
        assertEquals("su • ba • h", guide("सुबह"))
        assertEquals("sa • ma • y", guide("समय"))
        assertEquals("ra • haa", guide("रहा"))
        assertEquals("na", guide("न"))
        assertEquals("mi • tra", guide("मित्र"))
        assertEquals("aa • m", guide("आम"))
        assertEquals("uun • t", guide("ऊँट"))
    }

    @Test
    fun strayMatraAndModifierAreKept() {
        // OCR sometimes drops the consonant: the matra is kept as its own block.
        val p = splitter.split("ािक")
        assertEquals("ा", p[0].matra)
        assertEquals("", p[0].consonant)
        assertEquals(listOf("ा", "ि", "क"), p.map { it.text })
        // A leading modifier with nothing to sit on is dropped, not crashed on.
        assertEquals(listOf("क"), texts("ंक"))
    }

    @Test
    fun textIsReassembledExactly() {
        for ((word, _) in golden) {
            val joined = splitter.split(word).joinToString("") { it.text }
            assertEquals(Devanagari.normalise(word), joined)
        }
    }
}
