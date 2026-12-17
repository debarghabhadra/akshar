package com.aksharlens.lens.pipeline

import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.fakes.DemoPage
import com.aksharlens.lens.dwell.StableDwellDetector
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import com.aksharlens.lens.tracking.LumaFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** OCR-once rules, Lock Page, status and dwell through the whole pipeline (no camera). */
class LensPipelineTest {
    private val page = DemoPage.page
    private fun pipeline() = LensPipeline(AboveFingerWordLocator(), StableDwellDetector())

    /** A textured "page" frame; [shift] moves the content right by that many pixels. */
    private fun pageFrame(shift: Int = 0, brightness: Int = 0, seed: Int = 1): LumaFrame {
        val w = 120
        val h = 160
        val rnd = Random(seed)
        val base = IntArray((w + 40) * h) { 90 + rnd.nextInt(140) }
        val data = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (base[y * (w + 40) + (x - shift + 20)] + brightness).coerceIn(0, 255)
        }
        return LumaFrame(w, h, data)
    }

    private fun darkFrame() = LumaFrame(120, 160, IntArray(120 * 160) { 15 })

    /** Feeds still frames from [from] to [to] every 33 ms; returns the first time OCR was requested. */
    private fun feed(p: LensPipeline, from: Long, to: Long, frame: () -> LumaFrame = { pageFrame() }): Long? {
        var asked: Long? = null
        var t = from
        while (t <= to) {
            if (p.onFrame(frame(), t) && asked == null) asked = t
            t += 33
        }
        return asked
    }

    private fun under(i: Int) = page.lines[1].words[i].box.let { NPoint(it.centerX, it.bottom + 0.03f) }

    @Test
    fun startsAndAsksForOcrOnlyOnceTheFrameIsStill() {
        val p = pipeline()
        assertEquals(LensStatus.STARTING, p.state.status)
        val asked = feed(p, 0, 1_000)
        assertNotNull(asked)
        // First read waits for a "still enough" moment (150 ms), not a perfectly still one.
        assertTrue("asked at $asked", asked!! >= 150)
        assertEquals(LensStatus.LOOKING_FOR_PAGE, p.state.status)
    }

    @Test
    fun movingFramesNeverTriggerOcr() {
        val p = pipeline()
        var seed = 0
        assertNull(feed(p, 0, 2_000) { pageFrame(seed = ++seed) })
    }

    @Test
    fun ocrRunsOncePerPageNotPerFrame() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        assertEquals(LensStatus.READING_PAGE, p.state.status)
        assertNull("no second pass while one is running", feed(p, asked + 33, asked + 900))
        p.onOcrResult(page, pageFrame(), asked + 900)
        assertNull("no pass once the page is known", feed(p, asked + 933, asked + 5_000))
        assertEquals(LensStatus.NO_HAND, p.state.status)
        assertEquals(page.words.size, p.state.page!!.words.size)
    }

    @Test
    fun emptyOcrRetriesAfterAPause() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(PageText(0, emptyList(), 0, 1, 1), pageFrame(), asked + 100)
        assertNull(feed(p, asked + 133, asked + 1_400))
        assertNotNull(feed(p, asked + 1_433, asked + 3_000))
    }

    @Test
    fun darkRoomSaysLowLightAndWaits() {
        val p = pipeline()
        assertNull(feed(p, 0, 2_000) { darkFrame() })
        assertEquals(LensStatus.LOW_LIGHT, p.state.status)
    }

    @Test
    fun fingerDrivesLineWordAndDwell() {
        val p = pipeline()
        p.setPage(page)
        var completed: DwellEvent.Completed? = null
        var t = 0L
        while (t <= 1_700) {
            val e = p.onFinger(FingerTip(under(1), 1f, t), t)
            if (e is DwellEvent.Completed) completed = e
            t += 33
        }
        assertEquals(LensStatus.TRACKING, p.state.status)
        assertEquals(1, p.state.activeLine?.index)
        assertEquals("किताब", p.state.focusedWord?.text)
        assertEquals("किताब", completed?.word?.text)
    }

    @Test
    fun lockedPageIgnoresMotionAndNeverReOcrs() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(), asked)
        p.setLocked(true, asked)
        val before = p.state.page
        var seed = 100
        assertNull(feed(p, asked + 33, asked + 4_000) { pageFrame(seed = ++seed) })
        assertEquals(before, p.state.page)
        assertTrue(p.state.pageLocked)
        assertFalse(p.state.status == LensStatus.PAGE_LOST)
    }

    @Test
    fun lockedPageStillFollowsTheBookWhenItShifts() {
        // A hand-held phone or a nudged book: the highlight moves with the page, no re-read.
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(), asked)
        p.setLocked(true, asked)
        assertNull(feed(p, asked + 33, asked + 1_000) { pageFrame(shift = 3) })
        assertEquals(3f / 120f, p.pageTransform.dx, 0.004f)
        assertEquals(page.lines[0].box.left + 3f / 120f, p.state.page!!.lines[0].box.left, 0.004f)
    }

    @Test
    fun unlockingRescans() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(), asked)
        p.setLocked(true, asked + 10)
        p.setLocked(false, asked + 20)
        assertNotNull(feed(p, asked + 33, asked + 1_000))
    }

    @Test
    fun newPageDropsTheOldPageAndReadsAgain() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        assertTrue(p.onOcrResult(page, pageFrame(), asked))
        p.setLocked(true, asked + 10)
        p.newPage(asked + 20)
        assertNull("old words are gone", p.state.page)
        assertNull(p.referencePage)
        assertNull(p.state.activeLine)
        assertNull(p.state.focusedWord)
        assertFalse("New page also unlocks", p.state.pageLocked)
        assertEquals(LensStatus.LOOKING_FOR_PAGE, p.state.status)
        // Reads again once the new page is still.
        val again = feed(p, asked + 53, asked + 1_500) { pageFrame(seed = 7) }
        assertNotNull(again)
        p.onOcrStarted(again!!)
        val next = page.copy(lines = page.lines.take(1))
        assertTrue(p.onOcrResult(next, pageFrame(seed = 7), again + 100))
        assertEquals(1, p.state.page!!.lines.size)
        assertTrue("a new page gets a new id", p.state.page!!.pageId > 1)
    }

    @Test
    fun aReadOfTheOldPageThatFinishesAfterNewPageIsDropped() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.newPage(asked + 50)          // the child turns the page while the old read is running
        assertFalse(p.onOcrResult(page, pageFrame(), asked + 400))
        assertNull("the old page never comes back", p.state.page)
        assertNotNull("and the new page is read", feed(p, asked + 433, asked + 2_000))
    }

    @Test
    fun newPageForgetsTheFingerHighlight() {
        val p = pipeline()
        p.setPage(page)
        var t = 0L
        while (t <= 600) { p.onFinger(FingerTip(under(1), 1f, t), t); t += 33 }
        assertNotNull(p.state.focusedWord)
        p.newPage(t)
        assertNull(p.state.focusedWord)
        assertNull(p.state.activeLine)
        // A finger on the empty view points at nothing and never starts a dwell.
        var event: DwellEvent? = null
        while (t <= 3_000) { p.onFinger(FingerTip(under(1), 1f, t), t)?.let { event = it }; t += 33 }
        assertNull(event)
        assertNull(p.state.focusedWord)
    }

    @Test
    fun smallShiftMovesTheBoxes() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(), asked)
        feed(p, asked + 33, asked + 1_000) { pageFrame(shift = 6) }
        val moved = p.state.page!!.lines[0].box.left - page.lines[0].box.left
        assertEquals(6f / 120f, moved, 0.01f)
        assertEquals(LensStatus.NO_HAND, p.state.status)
    }

    @Test
    fun pageLostThenReOcr() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(seed = 1), asked)
        // A different page appears and stays still.
        val again = feed(p, asked + 33, asked + 3_000) { pageFrame(seed = 99) }
        assertNotNull(again)
        assertTrue(again!! - asked >= 1_000)
    }

    @Test
    fun noAutoReOcrWhileAHandIsOverThePage() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(seed = 1), asked)
        var t = asked + 33
        var askedAgain: Long? = null
        while (t < asked + 3_000) {
            p.onFinger(FingerTip(under(1), 1f, t), t)
            if (p.onFrame(pageFrame(seed = 99), t) && askedAgain == null) askedAgain = t
            t += 33
        }
        assertNull(askedAgain)
        // The hand over the page is what breaks tracking: keep the page and its highlight.
        assertEquals(LensStatus.TRACKING, p.state.status)
        // Hand leaves (past the 400 ms hold): now it reads the page again.
        p.onFinger(null, t)
        p.onFinger(null, t + 450)
        assertNotNull(feed(p, t + 483, t + 2_500) { pageFrame(seed = 99) })
    }

    @Test
    fun highlightIsKeptDuringTheGracePeriod() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(seed = 1), asked)
        var t = asked + 33
        repeat(10) { p.onFinger(FingerTip(under(1), 1f, t), t); p.onFrame(pageFrame(seed = 1), t); t += 33 }
        assertNotNull(p.state.activeLine)
        // Finger stays but its sample stream pauses; the camera loses the page (new texture).
        p.onFinger(null, t)
        p.onFinger(null, t + 450) // past the finger hold: no hand now
        val lostFrom = t + 483
        feed(p, lostFrom, lostFrom + 800) { pageFrame(seed = 77) }
        assertTrue("still tracking in the grace period", p.state.status != LensStatus.PAGE_LOST)
        assertTrue(p.recovering(lostFrom + 800))
        feed(p, lostFrom + 833, lostFrom + 1_400) { pageFrame(seed = 77) }
        assertEquals(LensStatus.PAGE_LOST, p.state.status)
        assertEquals(1, p.metrics.lostEvents)
    }

    @Test
    fun lineChangesOnlyWhenTheFingerIsClearlyOnTheNextLine() {
        val p = pipeline()
        p.setPage(page)
        val l1 = page.lines[1]
        val l2 = page.lines[2]
        val x = l1.words[1].box.centerX
        var t = 0L
        fun at(y: Float, ms: Long = 400) { val end = t + ms; while (t <= end) { p.onFinger(FingerTip(NPoint(x, y), 1f, t), t); t += 33 } }
        at(l1.box.bottom + 0.01f)
        assertEquals(l1.index, p.state.activeLine?.index)
        // Just past the point where the locator would pick the next line.
        val edge = l2.box.bottom - 0.7f * l2.box.height
        at(edge + 0.1f * l2.box.height)
        assertEquals("a nudge over the boundary keeps the line", l1.index, p.state.activeLine?.index)
        at(edge + 0.5f * l2.box.height)
        assertEquals(l2.index, p.state.activeLine?.index)
    }

    @Test
    fun metricsCountTimeToFirstHighlight() {
        val p = pipeline()
        val asked = feed(p, 0, 1_000)!!
        p.onOcrStarted(asked)
        p.onOcrResult(page, pageFrame(), asked + 200)
        p.onFinger(FingerTip(under(1), 1f, asked + 250), asked + 250)
        assertEquals(asked + 200, p.metrics.timeToFirstPageMs())
        assertEquals(asked + 250, p.metrics.timeToFirstHighlightMs())
    }
}
