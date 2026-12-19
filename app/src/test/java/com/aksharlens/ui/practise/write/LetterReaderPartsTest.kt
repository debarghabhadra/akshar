package com.aksharlens.ui.practise.write

import com.aksharlens.ui.dev.LetterSamples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The letter reader's pieces that run on the JVM: drawing, points, rules, sample format. */
class LetterReaderPartsTest {

    private data class Case(val strokes: List<List<Pt>>, val raster: List<Float>, val points: List<Float>)

    /** Cases written by ml/letter-reader (render.py, points.py), so the phone feeds the models what they learned on. */
    private fun cases(): List<Case> {
        val lines = javaClass.classLoader!!.getResource("letters/parity.txt")!!.readText().lines().filter { it.isNotBlank() }
        return lines.chunked(3).map { (s, r, p) ->
            Case(
                s.removePrefix("strokes ").split("|").map { st -> st.trim().split(" ").map { xy -> xy.split(",").let { Pt(it[0].toFloat(), it[1].toFloat()) } } },
                r.removePrefix("raster ").split(" ").map { it.toFloat() },
                p.removePrefix("points ").split(" ").map { it.toFloat() },
            )
        }
    }

    @Test fun rasterMatchesTraining() {
        for (c in cases()) {
            val img = LetterRaster.render(c.strokes)
            assertEquals(28 * 28, img.size)
            val diffs = img.indices.map { abs(img[it] - c.raster[it]) }
            // Float vs double at the pen's edge can flip a sub-pixel or two, nothing more.
            assertTrue("max diff ${diffs.max()}", diffs.max() <= 0.23f)
            assertTrue("mean diff ${diffs.average()}", diffs.average() < 0.004)
        }
    }

    @Test fun pointsMatchTraining() {
        for (c in cases()) {
            val f = LetterPoints.features(c.strokes)
            assertEquals(c.points.size, f.size)
            f.indices.forEach { assertEquals("feature $it", c.points[it], f[it], 2e-3f) }
        }
    }

    private fun probs(vararg pairs: Pair<String, Float>): FloatArray {
        val p = FloatArray(27) { 0.001f }
        pairs.forEach { (k, v) -> p[LetterDecision.CLASSES.indexOf(k)] = v }
        return p
    }

    @Test fun meantLetterOnTopCounts() {
        val r = LetterDecision.decide(probs("f" to 0.6f, "t" to 0.3f), "f")
        assertEquals("f", r.best); assertTrue(r.sure)
    }

    @Test fun meantLetterCountsWhenCloseRunnerUp() {
        // A g that looks a bit like q: g still counts.
        val r = LetterDecision.decide(probs("q" to 0.55f, "g" to 0.35f), "g")
        assertEquals("g", r.best); assertTrue(r.sure)
    }

    @Test fun classicSwapIsReported() {
        val r = LetterDecision.decide(probs("d" to 0.7f, "b" to 0.25f), "b")
        assertEquals("d", r.best); assertTrue(r.sure)
    }

    @Test fun clearlyOtherLetterIsReported() {
        val r = LetterDecision.decide(probs("c" to 0.9f, "k" to 0.02f), "k")
        assertEquals("c", r.best); assertTrue(r.sure)
    }

    @Test fun scribbleIsNotRead() {
        val r = LetterDecision.decide(probs("#" to 0.8f, "a" to 0.1f), "a")
        assertFalse(r.sure)
    }

    @Test fun sampleLineKeepsLetterAndPad() {
        val line = LetterSamples.line("g", listOf(listOf(Pt(0f, 0f), Pt(500f, 1000f))), 1000f, 1000f)
        val parts = line.split("\t")
        assertEquals(listOf("L1", "g", "1000x1000"), parts.take(3))
        assertEquals("0,0 49,99", parts[3])
        assertEquals(26, LetterSamples.ORDER.toSet().size)
    }
}
