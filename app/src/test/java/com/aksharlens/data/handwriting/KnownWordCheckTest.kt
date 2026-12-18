package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnownWordCheckTest {
    private val classes = LineAssembler.CHARSET.size + 1
    private fun idx(c: Char) = LineAssembler.CHARSET.indexOf(c) + 1

    /**
     * Made-up line model output: each letter gets a step of its own between blanks. A letter is
     * given as a map of what the model saw there, e.g. mapOf('o' to 0.45, 'a' to 0.4).
     */
    private fun ink(vararg letters: Map<Char, Double>): WordEvidence {
        val rows = ArrayList<FloatArray>()
        fun blank() = FloatArray(classes) { 0.002f }.also { it[0] = 0.95f }
        rows += blank()
        for (l in letters) {
            val r = FloatArray(classes) { 0.002f }
            var rest = 1.0
            for ((c, p) in l) { r[idx(c)] = p.toFloat(); rest -= p }
            r[0] = maxOf(0.01, rest).toFloat()
            rows += r; rows += blank()
        }
        return WordEvidence(rows.toTypedArray(), 0, rows.size)
    }
    private fun clear(word: String) = ink(*word.map { mapOf(it to 0.98) }.toTypedArray())

    @Test
    fun clearlyWrittenAsMeantIsSure() {
        val c = KnownWordCheck.check(clear("dog"), "dog", "dog")
        assertEquals("dog", c.spelling)
        assertTrue(c.sure)
    }

    @Test
    fun clearMistakeIsKept() {
        // the child wrote "dag" and the ink clearly shows an a: the mistake must not be hidden
        assertEquals("dag", KnownWordCheck.check(clear("dag"), "dog", "dag").spelling)
        // b for d, a letter left out
        assertEquals("bog", KnownWordCheck.check(clear("bog"), "dog", "bog").spelling)
        assertEquals("dg", KnownWordCheck.check(clear("dg"), "dog", "dg").spelling)
    }

    @Test
    fun aBlurryLetterDoesNotBecomeAMadeUpWord() {
        // the model can't tell o from a or c here; the free reading said "dcg"
        val ev = ink(mapOf('d' to 0.9), mapOf('c' to 0.4, 'o' to 0.35, 'a' to 0.2), mapOf('g' to 0.9))
        val c = KnownWordCheck.check(ev, "dog", "dcg")
        assertEquals("dog", c.spelling)
        assertFalse(c.sure)
    }

    @Test
    fun garbageFreeReadingIsReplacedByTheMeantWordsSpelling() {
        val ev = ink(mapOf('s' to 0.5, 'z' to 0.3), mapOf('u' to 0.5, 'i' to 0.3), mapOf('n' to 0.6))
        assertEquals("sun", KnownWordCheck.check(ev, "sun", "ziin").spelling)
    }

    @Test
    fun ctcScoresTheRightSpellingHighest() {
        val ev = clear("cat")
        val good = CtcScore.logLik(ev.probs, ev.t0, ev.t1, "cat")
        assertTrue(good > CtcScore.logLik(ev.probs, ev.t0, ev.t1, "cot"))
        assertTrue(good > CtcScore.logLik(ev.probs, ev.t0, ev.t1, "ca"))
        assertEquals(Double.NEGATIVE_INFINITY, CtcScore.logLik(ev.probs, ev.t0, ev.t1, "cat cat cat cat"), 0.0)
    }

    @Test
    fun ctcHandlesDoubledLetters() {
        val ev = clear("see")
        assertTrue(CtcScore.logLik(ev.probs, ev.t0, ev.t1, "see") > CtcScore.logLik(ev.probs, ev.t0, ev.t1, "se"))
    }

    @Test
    fun variantsAreOneChangeAway() {
        val v = KnownWordCheck.variants("on")
        assertEquals(0, v["on"])
        listOf("o", "n", "oon", "onn", "no", "in", "om", "bon", "ont").forEach { assertEquals(it, 1, v[it]) }
        assertNull(v["xyz"])
    }

    @Test
    fun pairingFollowsTheCheckedSpellingAndSkipsMissingWords() {
        val meant = listOf("the", "cat", "sat", "down")
        // the free readings are poor, but the checks against the ink say what was written
        val read = listOf("tlie", "c4t", "dwn")
        val ink = mapOf(0 to "the", 1 to "cat", 2 to "dwn")
        val p = KnownWordCheck.pair(meant, read) { i, j ->
            val w = ink.getValue(j)
            // a check returns the meant spelling when it fits, else what the ink shows
            KnownWordCheck.Checked(if (w == meant[i]) w else w, true)
        }
        assertEquals(0, p[0]!!.first)
        assertEquals(1, p[1]!!.first)
        assertNull(p[2]) // "sat" was skipped
        assertEquals(2, p[3]!!.first)
        assertEquals("dwn", p[3]!!.second.spelling)
    }
}
