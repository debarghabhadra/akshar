package com.aksharlens.lens.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** TASKS A9: small shifts keep boxes aligned; big shifts and new pages are reported as lost. */
class PageTrackerTest {
    private val w = 120
    // Sub-pixel matching: an integer shift is measured to within a fraction of a pixel.
    private val TOL = 0.3f / 120
    private val h = 160

    /** Smooth-ish random "print" texture, [dx]/[dy] pixels shifted (content moves right/down). */
    private fun frame(dx: Int = 0, dy: Int = 0, seed: Int = 7, occlude: (Int, Int) -> Boolean = { _, _ -> false }): LumaFrame {
        val pad = 60
        val bw = w + 2 * pad
        val bh = h + 2 * pad
        val rnd = Random(seed)
        val raw = IntArray(bw * bh) { if (rnd.nextInt(4) == 0) 40 else 220 } // dark "ink" on light paper
        val data = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (occlude(x, y)) 170 else raw[(y - dy + pad) * bw + (x - dx + pad)]
        }
        return LumaFrame(w, h, data)
    }

    private fun tracked(r: PageTracker.Result): PageTransform {
        assertTrue("expected Tracked, got $r", r is PageTracker.Result.Tracked)
        return (r as PageTracker.Result.Tracked).transform
    }

    @Test
    fun noKeyframeYet() {
        assertEquals(PageTracker.Result.NoKeyframe, PageTracker().track(frame()))
    }

    @Test
    fun stillPageHasNoShift() {
        val t = PageTracker().apply { setKeyframe(frame()) }
        val tr = tracked(t.track(frame()))
        assertEquals(0f, tr.dx, TOL)
        assertEquals(0f, tr.dy, TOL)
    }

    @Test
    fun smallShiftIsMeasured() {
        val t = PageTracker().apply { setKeyframe(frame()) }
        val tr = tracked(t.track(frame(dx = 3, dy = -2)))
        assertEquals(3f / w, tr.dx, TOL)
        assertEquals(-2f / h, tr.dy, TOL)
    }

    @Test
    fun gradualDriftIsFollowedBeyondOneSearchWindow() {
        val t = PageTracker().apply { setKeyframe(frame()) }
        var last = PageTransform.IDENTITY
        for (s in 1..15) last = tracked(t.track(frame(dx = s, dy = s / 2)))
        assertEquals(15f / w, last.dx, TOL)
        assertEquals(7f / h, last.dy, TOL)
    }

    @Test
    fun handCoveringPartOfThePageStillTracks() {
        val t = PageTracker().apply { setKeyframe(frame()) }
        // A "hand" covers the bottom-right third of the frame.
        val tr = tracked(t.track(frame(dx = 4, dy = 2) { x, y -> x > 70 && y > 90 }))
        assertEquals(4f / w, tr.dx, TOL)
        assertEquals(2f / h, tr.dy, TOL)
    }

    @Test
    fun bigJumpIsLost() {
        val t = PageTracker().apply { setKeyframe(frame()) }
        assertEquals(PageTracker.Result.Lost, t.track(frame(dx = 40)))
    }

    @Test
    fun differentPageIsLost() {
        val t = PageTracker().apply { setKeyframe(frame(seed = 1)) }
        assertEquals(PageTracker.Result.Lost, t.track(frame(seed = 2)))
    }

    @Test
    fun blankPaperCannotBeTracked() {
        val blank = LumaFrame(w, h, IntArray(w * h) { 200 })
        val t = PageTracker().apply { setKeyframe(blank) }
        assertEquals(PageTracker.Result.Lost, t.track(blank))
    }

    @Test
    fun transformMovesEveryBox() {
        val page = com.aksharlens.core.fakes.DemoPage.page
        val moved = PageTransform(0.05f, -0.02f).apply(page)
        val a = page.words[3].box
        val b = moved.words[3].box
        assertEquals(a.left + 0.05f, b.left, 1e-6f)
        assertEquals(a.top - 0.02f, b.top, 1e-6f)
        assertEquals(page.words.map { it.id }, moved.words.map { it.id })
    }
}
