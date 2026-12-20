package com.aksharlens.ui.practise.trace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** The letter library: tabs, groups, the → order, and matras built for every letter. */
class TraceLibraryTest {
    private val parsed by lazy { TraceLetterData.parse(File("src/main/assets/trace/letters.json").readText()) }

    private fun load() {
        TraceCards.loadLetters { File("src/main/assets/trace/letters.json").readText() }
    }

    @Test fun groupsSplitTheLetters() {
        load()
        assertEquals(listOf(TraceGroup.MIXED_UP, TraceGroup.LOWER, TraceGroup.UPPER), TraceLibrary.groups(TraceTab.ENGLISH))
        assertEquals(listOf(TraceGroup.SWAR, TraceGroup.VYANJAN, TraceGroup.JUKTA, TraceGroup.MATRA), TraceLibrary.groups(TraceTab.HINDI))
        assertEquals(13, TraceLibrary.cards(TraceGroup.SWAR).size)
        assertEquals("अ", TraceLibrary.cards(TraceGroup.SWAR).first().letter)
        val vy = TraceLibrary.cards(TraceGroup.VYANJAN).map { it.letter }
        assertEquals("क", vy.first())
        assertTrue(vy.containsAll(listOf("क्ष", "त्र", "ज्ञ", "ड़")))
        assertEquals(24, TraceLibrary.cards(TraceGroup.JUKTA).size)
        // Every Hindi letter is in exactly one group.
        val all = (TraceLibrary.cards(TraceGroup.SWAR) + TraceLibrary.cards(TraceGroup.VYANJAN) + TraceLibrary.cards(TraceGroup.JUKTA)).map { it.letter }
        assertEquals(TraceCards.hindi.map { it.letter }.sorted(), all.sorted())
    }

    @Test fun builderGivesBackTheRealKaForms() {
        // Built from क itself, every matra form must come out exactly as the real one.
        val ka = parsed.hindi.first { it.letter == "क" }
        parsed.matras.forEach { m ->
            val b = MatraBuilder.build(ka, m, ka)!!
            assertEquals(m.letter, b.letter)
            assertEquals(m.letter, m.strokes.size, b.strokes.size)
            m.strokes.zip(b.strokes).forEach { (x, y) ->
                x.points.zip(y.points).forEach { (p, q) -> assertTrue(m.letter, abs(p.x - q.x) < 0.01f && abs(p.y - q.y) < 0.01f) }
            }
        }
    }

    @Test fun everyConsonantGetsItsMatras() {
        load()
        val bases = TraceLibrary.matraBases().map { it.letter }
        assertEquals(33, bases.size)
        bases.forEach { b ->
            val forms = TraceLibrary.matrasFor(b)
            val expected = if (b == "र") parsed.matras.size - 2 else parsed.matras.size
            assertEquals(b, expected, forms.size)
            forms.forEach { f ->
                assertTrue(f.letter, f.letter.startsWith(b))
                assertTrue(f.letter, f.strokes.all { s -> s.points.all { it.x in 0f..1f && it.y in 0f..1f } })
                assertEquals(f.strokes.size, f.tolerances!!.size)
            }
        }
        // For a look: the built forms as a picture (not checked).
        val svg = StringBuilder("<svg xmlns='http://www.w3.org/2000/svg' width='1500' height='3400'>")
        bases.forEachIndexed { r, b ->
            TraceLibrary.matrasFor(b).forEachIndexed { c, f ->
                svg.append("<g transform='translate(${c * 100},${r * 100})'><rect width='96' height='96' fill='none' stroke='#ccc'/>")
                f.strokes.forEach { s -> svg.append("<polyline fill='none' stroke='#333' stroke-width='5' points='${s.points.joinToString(" ") { "${it.x * 96},${it.y * 96}" }}'/>") }
                svg.append("</g>")
            }
        }
        File(System.getProperty("java.io.tmpdir"), "matras.svg").writeText(svg.append("</svg>").toString())
    }

    @Test fun nextGoesToTheNextGroupAfterTheLast() {
        load()
        assertEquals(TraceGroup.LOWER to null, TraceLibrary.nextGroup(TraceGroup.MIXED_UP, null))
        assertEquals(TraceGroup.MIXED_UP to null, TraceLibrary.nextGroup(TraceGroup.UPPER, null))
        assertEquals(TraceGroup.MATRA to "क", TraceLibrary.nextGroup(TraceGroup.JUKTA, null))
        assertEquals(TraceGroup.MATRA to "ख", TraceLibrary.nextGroup(TraceGroup.MATRA, "क"))
        assertEquals(TraceGroup.SWAR to null, TraceLibrary.nextGroup(TraceGroup.MATRA, "ह"))
    }

    @org.junit.Test fun opensOnHindiLettersOnlyForHindiFamilies() {
        org.junit.Assert.assertEquals(TraceGroup.SWAR, TraceLibrary.startGroup(com.aksharlens.data.settings.AppLanguage.HINDI, hindiReady = true))
        org.junit.Assert.assertEquals(TraceGroup.MIXED_UP, TraceLibrary.startGroup(com.aksharlens.data.settings.AppLanguage.HINDI, hindiReady = false))
        org.junit.Assert.assertEquals(TraceGroup.MIXED_UP, TraceLibrary.startGroup(com.aksharlens.data.settings.AppLanguage.ENGLISH, hindiReady = true))
        org.junit.Assert.assertEquals(TraceGroup.MIXED_UP, TraceLibrary.startGroup(com.aksharlens.data.settings.AppLanguage.BOTH, hindiReady = true))
        org.junit.Assert.assertEquals(TraceGroup.MIXED_UP, TraceLibrary.startGroup(null, hindiReady = true))
    }
}
