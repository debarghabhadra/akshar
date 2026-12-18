package com.aksharlens.ui.practise.write

import com.aksharlens.ui.practise.trace.TraceGuides
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** i and j as children write them: a stem and a dot that is a tap, a dash or a little circle. */
class DottedLetterTest {
    private val english = ('a'..'z').map { it.toString() }
    private fun guide(l: String) = TraceGuides.forLetter(l).map { s -> s.points.map { Pt(it.x, it.y) } }
    private val rec = HandwritingRecognizer(english.associateWith { l ->
        HandwritingRecognizer.Template.withSlants(guide(l)) + PrintShapes.forLetter(l).let { if (it.isEmpty()) emptyList() else HandwritingRecognizer.Template.withSlants(it) }
    })

    private fun dot(r: Random, x: Float, y: Float, kind: Int): List<Pt> = when (kind) {
        0 -> listOf(Pt(x, y)) // a tap
        1 -> listOf(Pt(x, y), Pt(x + 0.01f, y + 0.01f)) // a tiny press
        2 -> listOf(Pt(x - 0.04f, y + 0.01f), Pt(x + 0.04f, y - 0.01f)) // a dash
        else -> List(10) { k -> val a = k * 0.7f; Pt(x + 0.035f * kotlin.math.cos(a), y + 0.035f * kotlin.math.sin(a)) } // a little circle
    }

    private fun childI(r: Random): List<List<Pt>> {
        val x = 0.5f + (r.nextFloat() - 0.5f) * 0.1f
        val top = 0.35f + r.nextFloat() * 0.15f
        val lean = (r.nextFloat() - 0.5f) * 0.12f
        val stem = List(12) { k -> val t = k / 11f; Pt(x + lean * t + (r.nextFloat() - 0.5f) * 0.01f, top + (0.95f - top) * t) }
        val d = dot(r, x - lean * 0.3f + (r.nextFloat() - 0.5f) * 0.06f, top - 0.1f - r.nextFloat() * 0.15f, r.nextInt(4))
        return if (r.nextBoolean()) listOf(stem, d) else listOf(d, stem)
    }

    private fun childJ(r: Random): List<List<Pt>> {
        val x = 0.6f + (r.nextFloat() - 0.5f) * 0.1f
        val top = 0.35f + r.nextFloat() * 0.1f
        val stem = List(10) { k -> Pt(x, top + (0.85f - top) * k / 9f) } +
            List(6) { k -> val a = k / 5f * 3.1f; Pt(x - 0.15f + 0.15f * kotlin.math.cos(a), 0.85f + 0.12f * kotlin.math.sin(a)) }
        return listOf(stem, dot(r, x, top - 0.12f - r.nextFloat() * 0.1f, r.nextInt(4)))
    }

    @Test fun dottedLettersAreReadAsMeant() {
        val r = Random(42)
        var i = 0; var j = 0; val n = 120
        val misreads = mutableMapOf<String, Int>()
        repeat(n) {
            val ri = rec.recognise(childI(r), expected = "i")
            if (ri.best == "i" && ri.sure) i++ else misreads[ri.best + (if (ri.sure) "" else "?")] = (misreads[ri.best + (if (ri.sure) "" else "?")] ?: 0) + 1
            val rj = rec.recognise(childJ(r), expected = "j")
            if (rj.best == "j" && rj.sure) j++
        }
        println("dotted letters: i $i of $n, j $j of $n, i read as $misreads")
        assertTrue("i read $i of $n", i >= n * 0.9)
        assertTrue("j read $j of $n", j >= n * 0.85)
        // An l is still an l, and an i is not taken for an l when l is meant.
        val l = listOf(List(12) { k -> Pt(0.5f, 0.05f + 0.9f * k / 11f) })
        assertTrue(rec.recognise(l, expected = "l").best == "l")
    }
}
