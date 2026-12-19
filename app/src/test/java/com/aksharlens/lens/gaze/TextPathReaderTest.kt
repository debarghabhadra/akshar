package com.aksharlens.lens.gaze

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPathReaderTest {
    private val pages = listOf(
        listOf("It was early morning.", "The children walked", "to school together.", "The sun was bright."),
        listOf("The teacher came in.", "She opened a book.", "Everyone began to read.", "The class was quiet."),
        listOf("Then the bell rang.", "It was time to play.", "The children ran outside.", "School was fun today."),
    ).map { ReadingPage.estimate(it, rows = 4) }

    private data class Total(var truth: Int = 0, var caught: Int = 0, var falses: Int = 0, var line: Float = 0f, var oldCount: Int = 0, var n: Int = 0)

    private fun run(noise: Float, seeds: IntRange = 1..8): Total {
        val tot = Total()
        for (seed in seeds) for ((pi, page) in pages.withIndex()) {
            val script = DotScript.make(page, seed * 31L + pi)
            val sim = GazeSim(noise, seed = seed * 7L + pi)
            val samples = sim.samples(page, script)
            val r = TextPathReader().read(samples, sim.cal, page)
            val s = ReadingScore.score(r, script, page, 0, lagMs = sim.lagMs)
            tot.truth += s.truthBacks; tot.caught += s.caught; tot.falses += s.falseBacks; tot.line += s.lineAccuracy; tot.n++
            val old = GazeSweepAnalyzer(sim.cal, lineTexts = page.words.groupBy { it.line }.values.map { ws -> ws.joinToString(" ") { it.text } })
            samples.forEach { old.add(it) }
            tot.oldCount += old.result().reReads
        }
        return tot
    }

    @Test
    fun scoresAcrossNoiseLevels() {
        println("noise | new caught | new false/page | line | old counted (truth)")
        for (noise in listOf(0.02f, 0.04f, 0.06f, 0.08f, 0.10f)) {
            val t = run(noise)
            println("%.2f | %d/%d (%.0f%%) | %.2f | %.0f%% | %d (%d)".format(noise, t.caught, t.truth, 100f * t.caught / t.truth, t.falses.toFloat() / t.n, 100 * t.line / t.n, t.oldCount, t.truth))
        }
    }

    @Test
    fun steadyGazeCatchesLookBacksWithFewFalseOnes() {
        val t = run(0.04f)
        assertTrue("recall ${t.caught}/${t.truth}", t.caught >= 0.8f * t.truth)
        assertTrue("false ${t.falses} over ${t.n} pages", t.falses <= t.n)
        assertTrue("line ${t.line / t.n}", t.line / t.n >= 0.9f)
    }

    @Test
    fun smoothReadingHasNoLookBacks() {
        var falses = 0
        for (seed in 1..6) for ((pi, page) in pages.withIndex()) {
            val script = DotScript.make(page, seed.toLong(), backs = 0)
            val sim = GazeSim(0.04f, seed = seed * 13L + pi)
            val r = TextPathReader().read(sim.samples(page, script), sim.cal, page)
            falses += r.lookBacks.size
            assertEquals(4, r.linesReached)
        }
        assertTrue("false look-backs $falses in 18 pages", falses <= 3)
    }

    @Test
    fun traceRoundTrips() {
        val page = pages[0]
        val script = DotScript.make(page, 5)
        val sim = GazeSim(0.04f)
        val samples = sim.samples(page, script, startMs = 1_000)
        val looks = mapOf(GazeCalibration.Target.LEFT to listOf(samples.take(5), samples.drop(5).take(4)))
        val trace = GazeTrace(sim.cal, listOf(GazeTrace.PageRun(page, script, 1_000, samples)), note = "test", looks = looks)
        val back = GazeTrace.decode(trace.encode())
        assertEquals(1, back.pages.size)
        assertEquals(listOf(5, 4), back.looks.getValue(GazeCalibration.Target.LEFT).map { it.size })
        assertEquals(samples[2].v, back.looks.getValue(GazeCalibration.Target.LEFT)[0][2].v, 1e-4f)
        assertEquals(page.words.map { it.text }, back.pages[0].page.words.map { it.text })
        assertEquals(script.steps, back.pages[0].script!!.steps)
        assertEquals(samples.size, back.pages[0].samples.size)
        assertEquals(samples[10].h, back.pages[0].samples[10].h, 1e-4f)
        val r1 = TextPathReader().read(samples, sim.cal, page)
        val r2 = TextPathReader().read(back.pages[0].samples, back.cal!!, back.pages[0].page)
        assertEquals(r1.lookBacks.size, r2.lookBacks.size)
    }

    @Test
    fun lookingAwayIsCountedButBlinksAreNot() {
        val reader = TextPathReader()
        fun s(t: Long, ok: Boolean, open: Boolean = true) = GazeSample(t, if (ok) 0.5f else Float.NaN, faceFound = ok, eyesOpen = open)
        val samples = ArrayList<GazeSample>()
        var t = 0L
        repeat(20) { samples += s(t, true); t += 100 }
        repeat(3) { samples += s(t, true, open = false); t += 100 } // blink
        repeat(20) { samples += s(t, true); t += 100 }
        repeat(20) { samples += s(t, false); t += 100 } // two seconds away
        repeat(20) { samples += s(t, true); t += 100 }
        assertEquals(1, reader.lookAways(samples))
    }

    @Test
    fun lineLevelSummaryClaimsNoLookBacks() {
        val r = ReadingRhythm.combine(
            listOf(
                ReadingRhythm(4, 0, 0, 30_000, 0.9f, lookAways = 1, wordsRead = 20, lineLevel = true),
                ReadingRhythm(4, 0, 0, 30_000, 0.9f, lookAways = 0, wordsRead = 20, lineLevel = true),
            ),
        )
        assertTrue(r.lineLevel)
        assertEquals(40, r.wordsPerMinute)
        val text = r.summary(8, paragraphs = 2)
        assertTrue(text, text.startsWith("Read 40 words in about 60 seconds (about 40 words a minute)."))
        assertTrue(text, text.endsWith("The eyes left the page once."))
        assertFalse(text.contains("back"))
        assertTrue(r.smooth(8, paragraphs = 2))
        assertEquals(null, r.whereNote())
    }
}
