package com.aksharlens.ui.practise.write

import com.aksharlens.ui.practise.trace.TraceGuides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class HandwritingRecognizerTest {
    private val english = ('a'..'z').map { it.toString() }

    private fun guide(letter: String): List<List<Pt>> = TraceGuides.forLetter(letter).map { s -> s.points.map { Pt(it.x, it.y) } }

    private val rec = HandwritingRecognizer(english.associateWith { listOf(HandwritingRecognizer.Template.fromStrokes(guide(it))) })

    /** A child-like copy: scaled, sheared, slightly rotated, wobbly, placed anywhere in a 300 px box. */
    private fun wobble(strokes: List<List<Pt>>, rnd: Random, amount: Float = 1f): List<List<Pt>> {
        val sx = 1f + (rnd.nextFloat() - 0.5f) * 0.3f * amount
        val sy = 1f + (rnd.nextFloat() - 0.5f) * 0.3f * amount
        val shear = (rnd.nextFloat() - 0.5f) * 0.2f * amount
        val a = (rnd.nextFloat() - 0.5f) * 0.14f * amount
        val ox = rnd.nextFloat() * 60f
        val oy = rnd.nextFloat() * 60f
        return strokes.map { st ->
            st.map { p ->
                val x = p.x * sx + p.y * shear
                val y = p.y * sy
                val rx = x * cos(a) - y * sin(a)
                val ry = x * sin(a) + y * cos(a)
                Pt(ox + rx * 200f + (rnd.nextFloat() - 0.5f) * 6f * amount, oy + ry * 200f + (rnd.nextFloat() - 0.5f) * 6f * amount)
            }
        }
    }

    private fun mirror(strokes: List<List<Pt>>) = strokes.map { st -> st.map { Pt(1f - it.x, it.y) } }

    @Test fun readsWobblyLettersMostOfTheTime() {
        val rnd = Random(7)
        var right = 0
        var wrongButSure = 0
        var n = 0
        repeat(6) {
            for (l in english) {
                val r = rec.recognise(wobble(guide(l), rnd))
                n++
                if (r.best == l) right++ else if (r.sure) wrongButSure++
            }
        }
        println("read $right of $n, sure-but-different $wrongButSure")
        assertTrue("read $right of $n", right >= n * 0.85)
        assertTrue("sure but different: $wrongButSure of $n", wrongButSure <= n * 0.05)
    }

    @Test fun aMirroredBIsReadAsD() {
        val r = rec.recognise(wobble(mirror(guide("b")), Random(1), 0.5f), expected = "b")
        assertEquals("d", r.best)
        assertTrue(r.sure)
    }

    @Test fun expectedLetterWinsANearTie() {
        val r = rec.recognise(wobble(guide("n"), Random(2)), candidates = listOf("n", "h", "u"), expected = "n")
        assertEquals("n", r.best)
        assertTrue("the meant letter, close enough, counts", r.sure)
    }

    @Test fun meantLetterCountsForEveryWobblyLetter() {
        // A child writing the letter they meant gets it counted (a tick), even when it isn't clear enough to learn from.
        val rnd = Random(11)
        val missed = ('a'..'z').map { it.toString() }.filter { l -> !rec.recognise(wobble(guide(l), rnd), expected = l).let { it.sure && it.best == l } }
        assertTrue("missed $missed", missed.size <= 1)
    }

    @Test fun scribbleIsNotSure() {
        val rnd = Random(3)
        val scribble = listOf(List(40) { Pt(rnd.nextFloat() * 100, rnd.nextFloat() * 100) })
        val sr = rec.recognise(scribble)
        assertFalse("$sr", sr.sure)
        assertFalse(rec.recognise(listOf(listOf(Pt(1f, 1f)))).sure)
    }

    @Test fun learnsThisChildsOwnLetter() {
        // This child writes "a" as a closed circle with a short tail at the bottom: like o, not like the guide.
        val childA = listOf(List(30) { i -> val t = i / 29f * 6.28f; Pt(0.5f + 0.4f * cos(t), 0.5f + 0.4f * sin(t)) }, listOf(Pt(0.9f, 0.5f), Pt(0.95f, 0.95f)))
        val withO = rec.with(mapOf("o" to listOf(HandwritingRecognizer.Template.fromStrokes(listOf(List(30) { i -> val t = i / 29f * 6.28f; Pt(0.5f + 0.4f * cos(t), 0.5f + 0.4f * sin(t)) })))))
        val ink = PersonalInk()
        repeat(3) { ink.add("a", wobble(childA, Random(10L + it), 0.5f)) }
        val learned = withO.with(ink.templates())
        val r = learned.recognise(wobble(childA, Random(99), 0.5f))
        assertEquals("a", r.best)
    }

    @Test fun personalInkKeepsFiveAndRoundTrips() {
        val ink = PersonalInk()
        repeat(7) { ink.add("b", wobble(guide("b"), Random(it.toLong()))) }
        assertEquals(PersonalInk.PER_LETTER, ink.count("b"))
        val back = PersonalInk.decode(ink.encode() + "junk line\n")
        assertEquals(5, back.count("b"))
        assertEquals(5, back.templates().getValue("b").size)
    }

    @Test fun skeletonThinsAThickBar() {
        val cols = 20
        val rows = 20
        val cells = BooleanArray(cols * rows) { i -> val c = i % cols; c in 8..12 && i / cols in 2..17 }
        val sk = Ink.skeleton(cols, rows, cells)
        assertTrue(sk.isNotEmpty())
        assertTrue(sk.all { it.x in 0.4f..0.65f })
        assertTrue(sk.size < 30) // one cell wide, not 5
    }

    /** Letters leaning a lot (shear up to 0.3, turned up to 0.15 rad), as young children write. */
    private fun lean(strokes: List<List<Pt>>, rnd: Random): List<List<Pt>> {
        val shear = (rnd.nextFloat() - 0.5f) * 0.6f
        val a = (rnd.nextFloat() - 0.5f) * 0.3f
        return wobble(strokes.map { st -> st.map { p -> val x = p.x + p.y * shear; Pt(x * cos(a) - p.y * sin(a), x * sin(a) + p.y * cos(a)) } }, rnd, 0.5f)
    }

    @Test fun slantedLettersAreReadAndSwapsAreStillCaught() {
        val slanted = HandwritingRecognizer(english.associateWith { HandwritingRecognizer.Template.withSlants(guide(it)) })
        val rnd = Random(3)
        var n = 0; var upright = 0; var withSlants = 0; var wrongSure = 0
        repeat(8) {
            for (l in english) {
                val w = lean(guide(l), rnd)
                n++
                if (rec.recognise(w).best == l) upright++
                val r = slanted.recognise(w)
                if (r.best == l) withSlants++ else if (r.sure) wrongSure++
            }
        }
        println("leaning letters: upright templates $upright of $n, with slants $withSlants of $n")
        assertTrue("with slants $withSlants vs upright $upright", withSlants >= upright)
        assertTrue("read $withSlants of $n", withSlants >= n * 0.93)
        assertTrue("sure but different: $wrongSure", wrongSure <= n * 0.02)
        // A b written for d (and the other classic swaps) is still not counted as the meant letter.
        val swaps = listOf("b" to "d", "d" to "b", "p" to "q", "q" to "p", "n" to "u", "u" to "n")
        swaps.forEach { (wrote, meant) ->
            repeat(5) { assertTrue("$wrote for $meant", slanted.recognise(lean(guide(wrote), rnd), expected = meant).best != meant) }
        }
    }

    @Test fun messyMeantLettersCountButOtherLettersStillShow() {
        // Very untidy writing of the meant letter: it reads as that letter far more often now that
        // only look-alike swaps or clearly different letters count against it.
        val rnd = Random(21)
        var n = 0; var meant = 0
        repeat(6) {
            for (l in english) {
                n++
                if (rec.recognise(wobble(guide(l), rnd, 2.2f), expected = l).best == l) meant++
            }
        }
        println("messy letters read as meant: $meant of $n")
        assertTrue("meant $meant of $n", meant >= n * 0.9)
        // A clearly different letter is still shown as that letter.
        listOf("o" to "l", "x" to "o", "l" to "m", "s" to "t").forEach { (wrote, want) ->
            assertEquals("$wrote for $want", wrote, rec.recognise(wobble(guide(wrote), Random(5), 0.5f), expected = want).best)
        }
    }
}
