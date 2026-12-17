package com.aksharlens.lens.pipeline

import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordLocator
import com.aksharlens.lens.hand.FingerSmoother
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import com.aksharlens.lens.tracking.LineStabilizer
import com.aksharlens.lens.tracking.LumaFrame
import com.aksharlens.lens.tracking.PageTracker
import com.aksharlens.lens.tracking.PageTransform
import kotlin.math.abs

/**
 * The brain of the live lens, with no Android in it (so it is unit-tested on the JVM).
 *
 * Inputs, from the camera engine:
 *  - [onFrame] for every analysed frame (tiny luma copy): light, stillness, page tracking, and
 *    whether an OCR pass should start now.
 *  - [onOcrStarted] / [onOcrResult] / [onOcrFailed] around the single OCR pass per page.
 *  - [onFinger] for every hand-tracking result (or null when no hand).
 * Output: [state] (what the overlay draws) and dwell events returned from [onFinger].
 *
 * OCR runs only when there is no page yet, after [rescan] / unlocking, or after tracking was
 * lost for more than [Config.lostRescanMs], and only on a still, bright-enough frame.
 * Never per frame.
 *
 * Not thread-safe: the engine calls it under one lock.
 */
class LensPipeline(
    private val locator: WordLocator,
    private val dwell: DwellDetector,
    private val tracker: PageTracker = PageTracker(),
    private val smoother: FingerSmoother = FingerSmoother(),
    private val lines: LineStabilizer = LineStabilizer(),
    private val config: Config = Config(),
) {
    data class Config(
        val stillDiff: Float = 7f,          // mean abs luma diff between frames that counts as "still"
        val stillForMs: Long = 300L,        // how long the page must be still before OCR
        val firstStillDiff: Float = 11f,    // no page yet: "still enough" is looser, so the first read starts sooner
        val firstStillForMs: Long = 150L,
        val lowLightLuma: Float = 45f,      // mean luma below this = dim
        val lowLightForMs: Long = 1_000L,
        val lostRescanMs: Long = 1_500L,    // re-OCR after tracking lost this long, once still again
        val lostShowMs: Long = 1_200L,      // grace: keep the last highlight this long while tracking recovers
        val emptyRetryMs: Long = 1_500L,    // wait after an OCR pass that found no text
        val noHandHintMs: Long = 3_000L,    // TESTING §2 row 10: NO_HAND after 3 s
        val transformAlpha: Float = 0.35f,  // smoothing of small page moves (sensor noise)
        val transformFastAlpha: Float = 0.8f, // a real move of the page is followed quickly
        val transformFastMove: Float = 0.01f, // page move (fraction of the frame) that counts as real
        val lineMargin: Float = 0.3f,       // finger must be this many line heights into the next line
    )

    /** Steadiness counters (time to first highlight, lost events, highlight changes). */
    val metrics = LensMetrics()

    private var refPage: PageText? = null
    private var currentPage: PageText? = null
    private var transform = PageTransform.IDENTITY
    private var nextPageId = 1L

    private var started = false
    private var prevFrame: LumaFrame? = null
    private var stillSince: Long? = null
    private var darkSince: Long? = null
    private var lowLight = false
    private var lostSince: Long? = null
    private var lostCounted = false
    private var ocrInFlight = false
    private var rescanRequested = false
    private var lastEmptyOcrMs: Long? = null
    private var locked = false
    private var finger: FingerTip? = null
    private var handGoneSince: Long? = null
    /** Bumped by [newPage]; an OCR pass started before it belongs to the old page. */
    private var pageEpoch = 0
    private var ocrEpoch = 0

    var state: LensState = LensState()
        private set

    val pageLocked: Boolean get() = locked

    /** The page as OCR saw it (before tracking moved it), for the demo recorder. */
    val referencePage: PageText? get() = refPage

    /** Current page shift since the OCR frame. */
    val pageTransform: PageTransform get() = transform

    /** Tracking failed a moment ago and the last position is being held (the grace period). */
    fun recovering(nowMs: Long): Boolean = lostSince != null && !isLost(nowMs)

    /** Returns true when the engine should run OCR on THIS frame (and pass it to [onOcrResult]). */
    fun onFrame(frame: LumaFrame, nowMs: Long): Boolean {
        started = true
        metrics.onFrame(nowMs)

        // Light.
        if (frame.mean() < config.lowLightLuma) {
            if (darkSince == null) darkSince = nowMs
        } else {
            darkSince = null
        }
        lowLight = darkSince?.let { nowMs - it >= config.lowLightForMs } ?: false

        // Stillness.
        val prev = prevFrame
        val stillLimit = if (refPage == null) config.firstStillDiff else config.stillDiff
        val still = prev != null && frame.meanAbsDiff(prev) < stillLimit
        stillSince = if (still) (stillSince ?: nowMs) else null
        prevFrame = frame

        // Page tracking, also while locked: Lock Page only stops re-reading the page; the
        // highlight still follows the book (or a hand-held phone) as it shifts.
        if (refPage != null && tracker.hasKeyframe) {
            when (val r = tracker.track(frame)) {
                is PageTracker.Result.Tracked -> {
                    lostSince = null
                    lostCounted = false
                    val t = r.transform
                    val move = transform.distanceTo(t)
                    val a = if (move >= config.transformFastMove) config.transformFastAlpha else config.transformAlpha
                    val before = transform
                    setTransform(transform.lerp(t, a))
                    if (still) metrics.onStillJitter(before.distanceTo(transform))
                }
                // A hand over the page is the usual reason tracking fails. The book is still
                // where it was, so keep the last position instead of hiding the highlight.
                // Locked: never "lost" (there is no re-read); keep the last position.
                PageTracker.Result.Lost -> if (!locked && finger == null && lostSince == null) lostSince = nowMs
                PageTracker.Result.NoKeyframe -> Unit
            }
        }

        val wantOcr = shouldOcr(nowMs)
        publish(nowMs)
        return wantOcr
    }

    private fun shouldOcr(nowMs: Long): Boolean {
        if (ocrInFlight || darkSince != null) return false // dim frames read badly; wait for light
        val stillFor = stillSince?.let { nowMs - it } ?: return false
        val page = refPage
        if (stillFor < (if (page == null) config.firstStillForMs else config.stillForMs)) return false
        return when {
            page == null -> lastEmptyOcrMs?.let { nowMs - it >= config.emptyRetryMs } ?: true
            locked -> false
            rescanRequested -> true
            // Auto re-read only when no hand is over the page: a hand covering the text also
            // breaks tracking, and an OCR pass then would lose the words under it.
            finger != null -> false
            else -> lostSince?.let { nowMs - it >= config.lostRescanMs } ?: false
        }
    }

    fun onOcrStarted(nowMs: Long) {
        ocrInFlight = true
        ocrEpoch = pageEpoch
        rescanRequested = false
        publish(nowMs)
    }

    /**
     * [keyframe] is the tiny luma copy of the frame that was OCR'd (null = no tracking).
     * Returns false when the result was dropped: it was empty, or it was read before [newPage].
     */
    fun onOcrResult(page: PageText, keyframe: LumaFrame?, nowMs: Long): Boolean {
        ocrInFlight = false
        if (ocrEpoch != pageEpoch) {
            // Read from the page the child has just turned away from.
            publish(nowMs)
            return false
        }
        if (page.isEmpty) {
            lastEmptyOcrMs = nowMs
            // Keep the old page, if any: an empty pass is usually a hand over the text.
            publish(nowMs)
            return false
        }
        lastEmptyOcrMs = null
        metrics.onPage(nowMs)
        setPage(page.copy(pageId = nextPageId++))
        if (keyframe != null) tracker.setKeyframe(keyframe) else tracker.clear()
        publish(nowMs)
        return true
    }

    fun onOcrFailed(nowMs: Long) {
        ocrInFlight = false
        if (ocrEpoch == pageEpoch) lastEmptyOcrMs = nowMs
        publish(nowMs)
    }

    /** Replay / tests: use a known page with no camera. */
    fun setPage(page: PageText) {
        refPage = page
        transform = PageTransform.IDENTITY
        currentPage = page
        lostSince = null
        lines.reset()
        dwell.reset()
    }

    fun onFinger(raw: FingerTip?, nowMs: Long): DwellEvent? {
        started = true
        val f = smoother.update(raw, nowMs)
        finger = f
        if (f == null) {
            if (handGoneSince == null) handGoneSince = nowMs
        } else {
            handGoneSince = null
        }

        val page = currentPage
        val usable = page != null && !isLost(nowMs)
        val found = if (usable && f != null) locator.lineFor(f.position, page!!) else null
        val rawLine = if (usable && f != null) keepLine(f.position, found, page!!) else null
        val lineIdx = lines.update(rawLine?.index, nowMs)
        val activeLine = if (usable) page!!.lines.firstOrNull { it.index == lineIdx } else null
        // While the highlight is still holding the old line (hysteresis), the finger is already
        // elsewhere: point at no word, so a dwell never starts on a word the finger has left.
        val word = if (activeLine != null && f != null && rawLine?.index == activeLine.index) {
            AboveFingerWordLocator.nearestWordInX(f.position.x, activeLine)
        } else {
            null
        }
        val event = dwell.onSample(word, f, nowMs)
        state = state.copy(finger = f, activeLine = activeLine, focusedWord = word)
        publish(nowMs)
        metrics.onHighlight(state.activeLine?.index, state.focusedWord?.id, nowMs)
        return event
    }

    /**
     * Distance hysteresis (polish plan task 4): the shown line stays until the finger is clearly
     * on the next one. The finger is nudged [Config.lineMargin] line heights back towards the
     * shown line; if the locator would still pick the shown line from there, it is kept.
     */
    private fun keepLine(at: NPoint, found: TextLine?, page: PageText): TextLine? {
        val shownIdx = state.activeLine?.index ?: return found
        val shown = page.lines.firstOrNull { it.index == shownIdx } ?: return found
        if (found?.index == shown.index) return found
        val m = config.lineMargin * shown.box.height
        val nudges = when {
            found == null -> listOf(-m, m)
            found.box.bottom > shown.box.bottom -> listOf(-m) // finger moved down: nudge it back up
            else -> listOf(m)
        }
        for (d in nudges) {
            if (locator.lineFor(NPoint(at.x, at.y + d), page)?.index == shown.index) return shown
        }
        return found
    }

    /** After a quick first read: read the page once more from a sharper photo. */
    fun requestRefine(nowMs: Long) {
        if (locked) return
        rescanRequested = true
        publish(nowMs)
    }

    fun setLocked(value: Boolean, nowMs: Long) {
        if (locked == value) return
        locked = value
        if (!value) {
            // Unlocking means "read the page again" (PRD M1).
            rescanRequested = true
            lostSince = null
        }
        publish(nowMs)
    }

    fun rescan(nowMs: Long) {
        rescanRequested = true
        locked = false
        publish(nowMs)
    }

    /**
     * "New page": forget the page that was read (its words, tracking and highlight) and read
     * whatever is under the camera next, once the picture is still. Also unlocks the page.
     * An OCR pass already running for the old page is dropped when it comes back.
     */
    fun newPage(nowMs: Long) {
        pageEpoch++
        refPage = null
        currentPage = null
        transform = PageTransform.IDENTITY
        tracker.clear()
        lines.reset()
        dwell.reset()
        lostSince = null
        lostCounted = false
        lastEmptyOcrMs = null
        stillSince = null // wait for the new page to be still, not the hand turning it
        locked = false
        rescanRequested = true
        state = state.copy(page = null, activeLine = null, focusedWord = null)
        publish(nowMs)
    }

    private fun setTransform(t: PageTransform) {
        if (abs(t.dx - transform.dx) < 1e-4f && abs(t.dy - transform.dy) < 1e-4f) return
        transform = t
        currentPage = refPage?.let { t.apply(it) }
    }

    private fun isLost(nowMs: Long): Boolean {
        val lost = lostSince?.let { nowMs - it >= config.lostShowMs } ?: false
        if (lost && !lostCounted) {
            lostCounted = true
            metrics.onLost(nowMs)
        }
        return lost
    }

    private fun publish(nowMs: Long) {
        val page = currentPage
        val lost = isLost(nowMs)
        val handGoneLong = handGoneSince?.let { nowMs - it >= config.noHandHintMs } ?: true
        val status = when {
            !started -> LensStatus.STARTING
            page == null && lowLight -> LensStatus.LOW_LIGHT
            page == null && ocrInFlight -> LensStatus.READING_PAGE
            page == null -> LensStatus.LOOKING_FOR_PAGE
            lost -> LensStatus.PAGE_LOST
            finger == null && handGoneLong -> LensStatus.NO_HAND
            else -> LensStatus.TRACKING
        }
        state = if (lost || page == null) {
            state.copy(status = status, page = page, activeLine = null, focusedWord = null, pageLocked = locked)
        } else {
            // The strip moves with the page: refresh the active line and word boxes from it.
            val line = state.activeLine?.let { a -> page.lines.firstOrNull { it.index == a.index } }
            val word = state.focusedWord?.let { w -> line?.words?.firstOrNull { it.id == w.id } }
            state.copy(status = status, page = page, pageLocked = locked, activeLine = line, focusedWord = word)
        }
    }
}
