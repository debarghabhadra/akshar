package com.aksharlens.lens.dwell

import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.fakes.DemoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TESTING.md §1.3, cases 1-8. Samples every 33 ms (~30 fps) with an injected clock. */
class StableDwellDetectorTest {
    private val line = DemoPage.page.lines[1]
    private val w1 = line.words[1] // किताब
    private val w2 = line.words[2] // पढ़
    private val frame = 33L

    private fun tipUnder(w: WordBox, dx: Float = 0f, t: Long) =
        FingerTip(NPoint(w.box.centerX + dx, w.box.bottom + 0.03f), 0.9f, t)

    private data class Sample(val t: Long, val word: WordBox?, val tip: FingerTip?)

    private fun run(d: StableDwellDetector, samples: List<Sample>) =
        samples.mapNotNull { s -> d.onSample(s.word, s.tip, s.t)?.let { s.t to it } }

    private fun still(w: WordBox, from: Long, until: Long) =
        (from..until step frame).map { Sample(it, w, tipUnder(w, t = it)) }

    private fun completions(events: List<Pair<Long, DwellEvent>>) = events.filter { it.second is DwellEvent.Completed }

    @Test
    fun `1 still finger for 1_6 s completes once at 1_5 s`() {
        val events = run(StableDwellDetector(), still(w1, 0, 1_600))
        assertTrue(events.first().second is DwellEvent.Started)
        val done = completions(events)
        assertEquals(1, done.size)
        val at = done.single().first
        assertTrue("completed at $at", at in 1_500L..1_500L + frame)
        assertEquals(w1.id, (done.single().second as DwellEvent.Completed).word.id)
    }

    @Test
    fun `2 one second is not enough`() {
        assertEquals(0, completions(run(StableDwellDetector(), still(w1, 0, 1_000))).size)
    }

    @Test
    fun `3 jitter of 3 percent still completes`() {
        // The locator may flicker to the neighbour word while the tip shakes.
        val samples = (0L..1_600L step frame).mapIndexed { i, t ->
            val dx = if (i % 2 == 0) 0.03f else -0.03f
            val word = if (i % 5 == 4) w2 else w1
            Sample(t, word, tipUnder(w1, dx, t))
        }
        assertEquals(1, completions(run(StableDwellDetector(), samples)).size)
    }

    @Test
    fun `4 moving to the next word restarts the timer`() {
        val samples = still(w1, 0, 1_000) + still(w2, 1_033, 2_700)
        val events = run(StableDwellDetector(), samples)
        val restart = events.first { it.first > 1_000 }
        assertTrue(restart.second is DwellEvent.Started || restart.second is DwellEvent.Cancelled)
        val done = completions(events)
        assertEquals(1, done.size)
        assertEquals(w2.id, (done.single().second as DwellEvent.Completed).word.id)
        assertTrue("restarted timer, got ${done.single().first}", done.single().first >= 1_033 + 1_500)
    }

    @Test
    fun `5 short dropout of 150 ms does not reset`() {
        val samples = (0L..1_600L step frame).map { t ->
            if (t in 600L..750L) Sample(t, null, null) else Sample(t, w1, tipUnder(w1, t = t))
        }
        val done = completions(run(StableDwellDetector(), samples))
        assertEquals(1, done.size)
        assertTrue(done.single().first <= 1_500 + frame)
    }

    @Test
    fun `6 dropout of 400 ms resets`() {
        val samples = (0L..1_600L step frame).map { t ->
            if (t in 600L..1_000L) Sample(t, null, null) else Sample(t, w1, tipUnder(w1, t = t))
        }
        val events = run(StableDwellDetector(), samples)
        assertTrue(events.any { it.second is DwellEvent.Cancelled })
        assertEquals(0, completions(events).size)
    }

    @Test
    fun `6b dropout of 400 ms with no samples at all also resets`() {
        val samples = still(w1, 0, 600) + still(w1, 1_000, 1_600)
        assertEquals(0, completions(run(StableDwellDetector(), samples)).size)
    }

    @Test
    fun `7 holding for 5 s completes only once`() {
        assertEquals(1, completions(run(StableDwellDetector(), still(w1, 0, 5_000))).size)
    }

    @Test
    fun `8 after reset a new dwell completes again`() {
        val d = StableDwellDetector()
        assertEquals(1, completions(run(d, still(w1, 0, 1_600))).size)
        d.reset()
        assertEquals(1, completions(run(d, still(w1, 2_000, 3_600))).size)
    }

    @Test
    fun `big move away cancels after the dropout budget`() {
        val d = StableDwellDetector()
        run(d, still(w1, 0, 500))
        assertEquals(null, d.onSample(null, null, 600))
        assertEquals(DwellEvent.Cancelled, d.onSample(null, null, 800))
    }

    @Test
    fun `moving down to the next line restarts even if x stays the same`() {
        val below = DemoPage.page.lines[2].words[1]
        val d = StableDwellDetector()
        run(d, still(w1, 0, 1_000))
        val tip = FingerTip(NPoint(w1.box.centerX, below.box.bottom + 0.03f), 0.9f, 1_033)
        assertTrue(d.onSample(below, tip, 1_033) is DwellEvent.Started)
    }
}
