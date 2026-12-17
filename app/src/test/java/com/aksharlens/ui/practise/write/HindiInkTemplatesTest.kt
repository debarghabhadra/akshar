package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.Lang
import com.aksharlens.language.LanguageModule
import com.aksharlens.ui.practise.trace.TraceLetterData
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hand-drawn Hindi shapes for Write what you hear, and the bigger word list. */
class HindiInkTemplatesTest {
    private val parsed = TraceLetterData.parse(File("src/main/assets/trace/letters.json").readText())
    private val ink = HindiInkTemplates.fromTraceData(parsed)
    private val decoder = LanguageModule.wordDecoder()
    private val consonants = parsed.hindi.filter { it.group == "consonant" }.map { it.letter }
    private val matraSigns = listOf("ा", "ि", "ी", "ु", "ू", "े", "ै", "ो", "ौ", "ं")

    private fun units(word: String) = decoder.decode(word).syllables.map { it.text }.filter { it.isNotBlank() }

    /** A child-like copy: scaled, sheared, slightly turned, wobbly. */
    private fun wobble(strokes: List<List<Pt>>, rnd: Random): List<List<Pt>> {
        val sx = 1f + (rnd.nextFloat() - 0.5f) * 0.3f
        val sy = 1f + (rnd.nextFloat() - 0.5f) * 0.3f
        val shear = (rnd.nextFloat() - 0.5f) * 0.2f
        val a = (rnd.nextFloat() - 0.5f) * 0.14f
        return strokes.map { st ->
            st.map { p ->
                val x = p.x * sx + p.y * shear
                val y = p.y * sy
                Pt((x * cos(a) - y * sin(a)) * 200f + (rnd.nextFloat() - 0.5f) * 5f, (x * sin(a) + y * cos(a)) * 200f + (rnd.nextFloat() - 0.5f) * 5f)
            }
        }
    }

    @Test
    fun everyLetterInTheDataHasItsOwnShape() {
        parsed.hindi.forEach { c -> assertEquals(c.letter, c.strokes.size, ink.strokesFor(c.letter).size) }
    }

    @Test
    fun theKaExamplesComeBackUnchanged() {
        parsed.matras.forEach { m ->
            assertEquals(m.letter, m.strokes.map { s -> s.points.map { Pt(it.x, it.y) } }, ink.strokesFor(m.letter))
        }
    }

    @Test
    fun everyConsonantWithEveryCommonMatraHasAShape() {
        consonants.forEach { c ->
            matraSigns.forEach { m -> assertTrue("$c$m", ink.strokesFor(c + m).isNotEmpty()) }
        }
    }

    @Test
    fun aMatraIsMovedToFitTheConsonantsWidth() {
        // The ा stem sits just right of the consonant, whether it is narrow (र) or wide (म, घ).
        listOf("र", "म", "घ", "ज").forEach { c ->
            val own = ink.strokesFor(c).size - 1 // its strokes without the head line
            val syllable = ink.strokesFor(c + "ा")
            val consonant = syllable.take(own)
            val right = consonant.maxOf { s -> s.maxOf { it.x } }
            val aaStem = syllable.drop(own).filter { s -> s.maxOf { it.y } - s.minOf { it.y } > 0.3f }.single()
            val gap = aaStem.minOf { it.x } - right
            assertTrue("$c: gap $gap", gap > 0f && gap < 0.2f)
        }
    }

    @Test
    fun everyHindiWordToWriteHasHandDrawnShapes() {
        val missing = WriteWords.forLang(Lang.HINDI).flatMap { w -> units(w).filter { ink.strokesFor(it).isEmpty() }.map { "$w:$it" } }
        // A few joined or dotted letters (र्स, ज़) still fall back to the printed letter.
        assertTrue("missing: $missing", missing.size <= 4)
    }

    @Test
    fun childLikeHindiWritingIsReadAsTheMeantBox() {
        val all = WriteWords.forLang(Lang.HINDI).flatMap { units(it) }.distinct().filter { ink.strokesFor(it).isNotEmpty() }
        val keys = all.flatMap { WriteCandidates.forUnit(it, hindi = true) }.toSet()
        val rec = HandwritingRecognizer(keys.mapNotNull { k ->
            ink.strokesFor(k).takeIf { it.isNotEmpty() }?.let { k to HandwritingRecognizer.Template.withSlants(it) }
        }.toMap())
        val rnd = Random(11)
        var n = 0; var right = 0
        repeat(4) {
            all.forEach { u ->
                val r = rec.recognise(wobble(ink.strokesFor(u), rnd), WriteCandidates.forUnit(u, true), expected = u)
                n++
                if (r.best == u && r.sure) right++
            }
        }
        println("Hindi: read $right of $n")
        assertTrue("read $right of $n", right >= n * 0.9)
    }

    @Test
    fun aLeftOutMatraIsStillNoticed() {
        // The child hears मा but writes म: it must not be counted as मा.
        val pairs = listOf("मा" to "म", "ना" to "न", "दी" to "द", "रो" to "र", "का" to "क", "ला" to "ल")
        val rnd = Random(5)
        var noticed = 0
        pairs.forEach { (meant, written) ->
            val keys = WriteCandidates.forUnit(meant, true)
            val rec = HandwritingRecognizer(keys.associateWith { HandwritingRecognizer.Template.withSlants(ink.strokesFor(it)) })
            val r = rec.recognise(wobble(ink.strokesFor(written), rnd), keys, expected = meant)
            if (r.best != meant) noticed++
        }
        assertTrue("noticed $noticed of ${pairs.size}", noticed >= pairs.size - 1)
    }

    @Test
    fun theWordListIsBiggerAndKeepsTheStarterWords() {
        listOf(Lang.HINDI, Lang.ENGLISH).forEach { l ->
            val words = WriteWords.forLang(l)
            assertTrue(words.containsAll(com.aksharlens.data.progress.Curriculum.starterWords.getValue(l)))
            assertTrue("${l.name}: ${words.size}", words.size >= 40)
            assertEquals(words.size, words.distinct().size)
        }
        assertTrue(WriteWords.forLang(Lang.ENGLISH).all { w -> w.all { it in 'a'..'z' } && w.length in 3..5 })
    }
}
