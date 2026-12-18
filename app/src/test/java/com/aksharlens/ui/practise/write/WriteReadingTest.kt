package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.WordCheck
import com.aksharlens.language.LanguageModule
import com.aksharlens.ui.practise.trace.TraceGuides
import com.aksharlens.ui.practise.trace.TraceLetterData
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Write what you hear: gibberish is never counted as the word, real writing still is. */
class WriteReadingTest {
    private val english = ('a'..'z').map { it.toString() }
    private fun guide(l: String) = TraceGuides.forLetter(l).map { s -> s.points.map { Pt(it.x, it.y) } }
    private val rec = HandwritingRecognizer(english.associateWith { HandwritingRecognizer.Template.withSlants(guide(it)) })

    /** A child-like copy: scaled, sheared, turned, wobbly, in a 200 px box. */
    private fun wobble(strokes: List<List<Pt>>, rnd: Random, amount: Float = 1f): List<List<Pt>> {
        val sx = 1f + (rnd.nextFloat() - 0.5f) * 0.3f * amount
        val sy = 1f + (rnd.nextFloat() - 0.5f) * 0.3f * amount
        val shear = (rnd.nextFloat() - 0.5f) * 0.4f * amount
        val a = (rnd.nextFloat() - 0.5f) * 0.25f * amount
        return strokes.map { st ->
            st.map { p ->
                val x = p.x * sx + p.y * shear
                val y = p.y * sy
                Pt((x * cos(a) - y * sin(a)) * 200f + (rnd.nextFloat() - 0.5f) * 8f * amount, (x * sin(a) + y * cos(a)) * 200f + (rnd.nextFloat() - 0.5f) * 8f * amount)
            }
        }
    }

    private val gibberish: Map<String, (Random) -> List<List<Pt>>> = mapOf(
        "scribble" to { r -> listOf(List(40) { Pt(r.nextFloat() * 200, r.nextFloat() * 200) }) },
        "round and round" to { r -> listOf(List(60) { i -> val t = i / 59f * 6.28f * (2 + r.nextInt(3)); val rr = 50 + r.nextFloat() * 40; Pt(100 + rr * cos(t), 100 + rr * sin(t)) }) },
    )

    /** How the card reads an English word: each box through the recogniser, then [WriteReading.check]. */
    private fun readWord(word: String, boxes: List<List<List<Pt>>>): WordCheck {
        val units = WriteCandidates.englishUnits(word)
        val read = boxes.mapIndexed { i, s -> if (s.isEmpty()) null else rec.recognise(s, null, units[i]).takeIf { it.sure }?.best }
        return WriteReading.check(word, units, boxes.map { it.isNotEmpty() }, read)
    }

    private val words = WriteWords.forLang(Lang.ENGLISH).filter { w -> WriteCandidates.englishUnits(w).all { guide(it).isNotEmpty() } }

    @Test fun anUnclearBoxIsNeverCountedAsTheMeantLetter() {
        // Before: a box Ollie couldn't read counted as the meant letter, so "c?t" was "cat".
        val c = WriteReading.check("cat", listOf("c", "a", "t"), listOf(true, true, true), listOf("c", null, "t"))
        assertEquals(WordCheck.Status.UNREADABLE, c.status)
        assertEquals(WordCheck.Status.SAME, WriteReading.check("cat", listOf("c", "a", "t"), listOf(true, true, true), listOf("c", "a", "t")).status)
        assertEquals(WordCheck.Status.DIFFERENT, WriteReading.check("cat", listOf("c", "a", "t"), listOf(true, true, true), listOf("c", "o", "t")).status)
        assertEquals("a letter left out", WordCheck.Status.DIFFERENT, WriteReading.check("cat", listOf("c", "a", "t"), listOf(true, false, true), listOf("c", null, "t")).status)
    }

    @Test fun gibberishInEveryBoxIsNeverRight() {
        val rnd = Random(5)
        gibberish.forEach { (kind, make) ->
            words.forEach { w ->
                val c = readWord(w, WriteCandidates.englishUnits(w).map { make(rnd) })
                assertTrue("$kind for $w was ${c.status}", c.status != WordCheck.Status.SAME)
            }
        }
    }

    @Test fun oneScribbledLetterIsNotRight() {
        // The old rule let up to half the boxes be unreadable: "c", scribble, "t" passed as cat.
        val rnd = Random(6)
        words.forEach { w ->
            val units = WriteCandidates.englishUnits(w)
            val boxes = units.map { wobble(guide(it), rnd, 0.5f) }.toMutableList()
            boxes[units.size / 2] = gibberish.getValue("scribble")(rnd)
            assertTrue(w, readWord(w, boxes).status != WordCheck.Status.SAME)
        }
    }

    @Test fun carefulWritingIsStillRight() {
        val rnd = Random(7)
        var right = 0
        words.forEach { w -> if (readWord(w, WriteCandidates.englishUnits(w).map { wobble(guide(it), rnd) }).status == WordCheck.Status.SAME) right++ }
        println("careful writing right: $right of ${words.size}")
        assertTrue("$right of ${words.size}", right >= words.size * 0.9)
    }

    // ---- Hindi --------------------------------------------------------------------------

    private val parsed = TraceLetterData.parse(File("src/main/assets/trace/letters.json").readText())
    private val ink = HindiInkTemplates.fromTraceData(parsed)
    private val decoder = LanguageModule.wordDecoder()
    private fun units(word: String) = decoder.decode(word).syllables.map { it.text }.filter { it.isNotBlank() }
    private val hindiWords = WriteWords.forLang(Lang.HINDI).filter { w -> units(w).all { ink.strokesFor(it).isNotEmpty() } }
    private val hindiRec = HandwritingRecognizer(
        hindiWords.flatMap { units(it) }.flatMap { WriteCandidates.forUnit(it, true) }.distinct()
            .associateWith { k -> ink.strokesFor(k).let { if (it.isEmpty()) emptyList() else HandwritingRecognizer.Template.withSlants(it) } }
            .filterValues { it.isNotEmpty() },
    )

    @Test fun hindiScribblesDoNotReachDoesItMatch() {
        assertTrue(hindiWords.size >= 30)
        val rnd = Random(8)
        gibberish.forEach { (kind, make) ->
            var stopped = 0
            hindiWords.forEach { w -> if (WriteReading.hindiUnclear(hindiRec, units(w), units(w).map { make(rnd) }).isNotEmpty()) stopped++ }
            assertEquals("$kind: stopped $stopped of ${hindiWords.size}", hindiWords.size, stopped)
        }
        // An empty box is not writing either.
        val w = units("कमल")
        assertEquals(listOf(1), WriteReading.hindiUnclear(hindiRec, w, w.mapIndexed { i, u -> if (i == 1) emptyList() else wobble(ink.strokesFor(u), rnd) }))
    }

    @Test fun hindiRealWritingStillReachesDoesItMatch() {
        val rnd = Random(9)
        val messy = hindiWords.filter { w -> WriteReading.hindiUnclear(hindiRec, units(w), units(w).map { wobble(ink.strokesFor(it), rnd, 1.5f) }).isNotEmpty() }
        assertTrue("stopped messy but real writing: $messy", messy.isEmpty())
    }
}
