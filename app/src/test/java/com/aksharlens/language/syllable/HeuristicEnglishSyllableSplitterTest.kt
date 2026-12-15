package com.aksharlens.language.syllable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TESTING §1.2: ≥ 90 % (27/30) of the golden list must pass; known misses are listed here. */
class HeuristicEnglishSyllableSplitterTest {
    private val splitter = HeuristicEnglishSyllableSplitter()
    private fun s(word: String) = splitter.split(word).joinToString("·")

    private val golden = listOf(
        "book", "the", "boy", "cake", "school", "jumped",
        "read·ing", "teach·er", "hap·py", "gar·den", "rab·bit", "ta·ble", "lit·tle", "play·ing",
        "win·dow", "pic·nic", "bas·ket", "ti·ger", "ap·ple", "morn·ing", "sun·day", "chil·dren",
        "o·pen", "wa·ter", "mon·key", "pen·cil", "re·turn", "but·ter·fly", "el·e·phant", "ba·na·na",
    )

    /** Golden words the heuristic is allowed to miss (none today). */
    private val knownMisses = emptySet<String>()

    @Test
    fun goldenListAtLeast90Percent() {
        val results = golden.map { expected -> Triple(expected, s(expected.replace("·", "")), expected) }
        val misses = results.filter { it.first != it.second }
        val unexpected = misses.filter { it.first !in knownMisses }
        assertTrue(
            "Unexpected misses: " + unexpected.joinToString { "${it.first} -> ${it.second}" },
            unexpected.isEmpty(),
        )
        assertTrue("Pass rate below 90 %", golden.size - misses.size >= 27)
    }

    @Test
    fun keepsOriginalCase() {
        assertEquals(listOf("Sun", "day"), splitter.split("Sunday"))
        assertEquals(listOf("READ", "ING"), splitter.split("READING"))
        assertEquals(listOf("Ti", "ger"), splitter.split("Tiger"))
    }

    @Test
    fun oneSyllableWords() {
        listOf("a", "I", "cat", "dog", "sun", "is", "my", "tree", "fish", "milk", "king", "bring", "play", "rain", "queen", "rest", "red", "read")
            .forEach { assertEquals(it, listOf(it), splitter.split(it)) }
    }

    @Test
    fun silentEndings() {
        assertEquals("bike", s("bike"))
        assertEquals("cakes", s("cakes"))
        assertEquals("jumped", s("jumped"))
        assertEquals("played", s("played"))
        assertEquals(2, splitter.split("wanted").size)
        assertEquals(2, splitter.split("boxes").size)
        assertEquals("time", s("time"))
    }

    @Test
    fun consonantLe() {
        assertEquals("can·dle", s("candle"))
        assertEquals("pur·ple", s("purple"))
        assertEquals("tur·tle", s("turtle"))
        assertEquals("whale", s("whale"))
    }

    @Test
    fun prefixesAndSuffixes() {
        assertEquals("re·mem·ber", s("remember"))
        assertEquals("un·hap·py", s("unhappy"))
        assertEquals("sing·ing", s("singing"))
        assertEquals("jump·ing", s("jumping"))
        assertEquals("un·cle", s("uncle"))
        assertEquals("un·der", s("under"))
        assertEquals("pret·ty", s("pretty"))
    }

    @Test
    fun clustersAndDigraphs() {
        assertEquals("mon·ster", s("monster"))
        assertEquals("hun·dred", s("hundred"))
        assertEquals("chick·en", s("chicken"))
        assertEquals(2, splitter.split("mother").size) // mo·ther or moth·er are both fine for reading
        assertEquals(2, splitter.split("flower").size)
        assertEquals("play·er", s("player"))
        assertEquals(2, splitter.split("angry").size)
        assertEquals("yel·low", s("yellow"))
    }

    @Test
    fun primarySchoolWords() {
        val words = mapOf(
            "rainbow" to "rain·bow",
            "doctor" to "doc·tor",
            "number" to "num·ber",
            "sister" to "sis·ter",
            "kitten" to "kit·ten",
            "summer" to "sum·mer",
            "tomato" to "to·ma·to",
            "potato" to "po·ta·to",
            "family" to "fam·i·ly",
            "animal" to "an·i·mal",
            "beautiful" to "beau·ti·ful",
            "people" to "peo·ple",
            "lion" to "li·on",
            "music" to "mu·sic",
            "baby" to "ba·by",
            "pilot" to "pi·lot",
            "station" to "sta·tion",
            "umbrella" to "um·brel·la",
        )
        val failures = words.filter { (w, exp) -> s(w) != exp }.map { (w, exp) -> "$w: expected $exp got ${s(w)}" }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun syllablesAlwaysRebuildTheWord() {
        val words = golden.map { it.replace("·", "") } +
            listOf("elephant", "teacher", "every", "orange", "because", "Hello!", "don't", "x", "rhythm", "strengths")
        words.forEach { assertEquals(it, it.trim(), splitter.split(it).joinToString("")) }
    }

    @Test
    fun edgeCases() {
        assertTrue(splitter.split("").isEmpty())
        assertTrue(splitter.split("   ").isEmpty())
        assertTrue(splitter.split("123").isEmpty())
        assertEquals(listOf("hmm"), splitter.split("hmm"))
        assertEquals(listOf("Mr"), splitter.split("Mr"))
        assertEquals(listOf("don't"), splitter.split("don't"))
    }
}
