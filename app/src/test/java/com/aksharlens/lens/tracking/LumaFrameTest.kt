package com.aksharlens.lens.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** A keyframe taken from the still photo is tone-matched to the analysis stream before tracking. */
class LumaFrameTest {
    private val w = 120
    private val h = 160

    private fun page(dx: Int = 0, tone: (Int) -> Int = { it }): LumaFrame {
        val pad = 20
        val bw = w + 2 * pad
        val rnd = Random(11)
        val raw = IntArray(bw * (h + 2 * pad)) { if (rnd.nextInt(4) == 0) 40 else 220 }
        return LumaFrame(w, h, IntArray(w * h) { i -> tone(raw[(i / w + pad) * bw + (i % w - dx + pad)]).coerceIn(0, 255) })
    }

    @Test
    fun toneMatchRecoversBrightnessAndContrast() {
        val stream = page()
        val photo = page { (it - 128) * 13 / 10 + 150 } // brighter, more contrast
        val matched = photo.toneMatchedTo(stream)
        assertEquals(stream.mean(), matched.mean(), 1.5f)
        assertTrue("diff ${matched.meanAbsDiff(stream)}", matched.meanAbsDiff(stream) < 2f)
    }

    @Test
    fun flatFrameKeepsItsContrast() {
        val flat = LumaFrame(4, 4, IntArray(16) { 90 })
        val m = flat.toneMatchedTo(page())
        assertTrue(m.data.all { it == m.data[0] })
    }

    @Test
    fun trackerFollowsAToneMatchedPhotoKeyframe() {
        val photo = page { (it - 128) * 13 / 10 + 150 }
        val t = PageTracker().apply { setKeyframe(photo.toneMatchedTo(page())) }
        val r = t.track(page(dx = 3))
        assertTrue("expected Tracked, got $r", r is PageTracker.Result.Tracked)
        assertEquals(3f / w, (r as PageTracker.Result.Tracked).transform.dx, 0.3f / w)
    }
}
