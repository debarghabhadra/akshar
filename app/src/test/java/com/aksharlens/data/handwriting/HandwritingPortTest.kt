package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The app's Kotlin port of the handwriting reader must read exactly like the Python reader that
 * was scored (ml/handwriting-ocr). The fixtures are that reader's own model outputs and results
 * on made-up test lines (EMNIST letters), written by ml/handwriting-ocr/export_app.py.
 */
class HandwritingPortTest {
    private fun res(name: String): List<String> =
        javaClass.classLoader!!.getResourceAsStream("handwriting/$name")!!.bufferedReader().readLines()

    private fun asset(name: String): Sequence<String> {
        val f = listOf("src/main/assets/handwriting/$name", "app/src/main/assets/handwriting/$name").map(::File).first { it.exists() }
        return f.readLines().asSequence()
    }

    private val guesser by lazy { SpellGuesser.load(asset("spell_costs.tsv"), asset("lexicon.tsv")) }

    @Test
    fun charsetMatchesTraining() {
        val trained = javaClass.classLoader!!.getResourceAsStream("handwriting/charset.txt")!!.bufferedReader().readText().split("\n").map { it.single() }
        assertEquals(trained, LineAssembler.CHARSET)
    }

    @Test
    fun metaphoneMatchesJellyfish() {
        for (line in res("metaphone.tsv")) {
            val p = line.split('\t')
            assertEquals("metaphone of ${p[0]}", p.getOrElse(1) { "" }, Metaphone.of(p[0]))
        }
    }

    @Test
    fun guesserMatchesPython() {
        for (line in res("spell.tsv")) {
            val p = line.split('\t')
            val w = p[0]
            assertEquals("guess for $w", p[1].split(',').filter { it.isNotEmpty() }, guesser.guess(w))
            val (cost, top) = guesser.bestScore(w)
            assertEquals("best for $w", p[3].takeIf { it != "None" }, top)
            assertEquals("cost for $w", p[2].toDouble(), cost, 1e-6)
            if (p[4] != "-") assertEquals("split of $w", p[4].split(',').map { it.toInt() }, guesser.split(w, LineAssembler.SPLIT_PENALTY))
        }
    }

    private class Fixture(
        val name: String, val width: Int, val height: Int, val letterH: Double?,
        val main: LineProbs, val mirror: LineProbs, val paddle: List<ReadChar>, val ink: BooleanArray,
        val words: List<Triple<String, Double, Pair<Boolean, List<Int>>>>,
    )

    private fun fixtures(): List<Fixture> {
        val lines = res("lines.txt")
        var k = 0
        fun next() = lines[k++].split('\t')
        fun probs(): LineProbs {
            val h = next()
            val w = h[1].toInt(); val t = h[2].toInt()
            return LineProbs(Array(t) { lines[k++].split(' ').map { it.toFloat() }.toFloatArray() }, w)
        }
        val out = ArrayList<Fixture>()
        while (k < lines.size) {
            val name = next()[1]
            val size = next()
            val main = probs(); val mirror = probs()
            val pad = (0 until next()[1].toInt()).mapNotNull { val p = next(); p[0].toInt().takeIf { it >= 0 }?.let { c -> ReadChar(c.toChar(), p[1].toDouble(), p[2].toDouble()) } }
            val ink = next()[1].map { it == '1' }.toBooleanArray()
            val words = (0 until next()[1].toInt()).map { val p = next(); Triple(p[0], p[1].toDouble(), (p[2] == "1") to (if (p[3] == "-") emptyList() else p[3].split(',').map { it.toInt() })) }
            check(next()[0] == "END")
            out += Fixture(name, size[1].toInt(), size[2].toInt(), size[3].toDouble().takeIf { it > 0 }, main, mirror, pad, ink, words)
        }
        return out
    }

    @Test
    fun linesReadLikePython() {
        val fx = fixtures()
        assertTrue(fx.size >= 10)
        for (f in fx) {
            val got = LineAssembler.assemble(f.main, f.mirror, f.paddle, f.width, f.height, f.letterH, f.ink) { guesser.split(it, LineAssembler.SPLIT_PENALTY) }
            assertEquals(f.name, f.words.map { it.first }, got.map { it.literal })
            for ((want, w) in f.words.zip(got)) {
                assertEquals("${f.name} ${w.literal} conf", want.second, w.conf, 2e-3)
                if (Math.abs(want.second - LineAssembler.SURE_P) > 2e-3) assertEquals("${f.name} ${w.literal} sure", want.third.first, w.sure)
                assertEquals("${f.name} ${w.literal} backwards letters", want.third.second, w.letters.indices.filter { w.letters[it].reversed })
            }
        }
    }

    @Test
    fun alignmentFindsSwaps() {
        val ops = LineAssembler.align("gril".toList(), "girl".toList()).map { it.kind }
        assertEquals(listOf(LineAssembler.Kind.SAME, LineAssembler.Kind.SWAP, LineAssembler.Kind.SAME), ops)
    }
}
