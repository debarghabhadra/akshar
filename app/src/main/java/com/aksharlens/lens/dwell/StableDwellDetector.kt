package com.aksharlens.lens.dwell

import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.WordBox
import kotlin.math.abs

/**
 * Jitter-tolerant dwell detector (TASKS A3, TESTING §1.3).
 *
 * - A dwell starts when the finger points at a word, and completes after [dwellMs].
 * - While the fingertip stays within [jitterTolerance] (fraction of frame width) of where the
 *   dwell started, or of the dwelled word's box, a different word id from the locator does not
 *   restart it (the locator can flicker between neighbours when the tip shakes on a boundary).
 * - Gaps with no word/finger shorter than [maxDropoutMs] are ignored; longer gaps cancel.
 * - Completed fires at most once per continuous dwell (no repeated speech while the child holds).
 *
 * Pure Kotlin, single-threaded: call it from one thread only.
 */
class StableDwellDetector(
    override val dwellMs: Long = DwellDetector.DEFAULT_DWELL_MS,
    private val jitterTolerance: Float = 0.04f,
    private val maxDropoutMs: Long = 200L,
) : DwellDetector {

    private var word: WordBox? = null
    private var anchorX = 0f
    private var anchorY = 0f
    private var startMs = 0L
    private var lastSeenMs = 0L
    private var fired = false

    override fun onSample(word: WordBox?, finger: FingerTip?, nowMs: Long): DwellEvent? {
        val current = this.word
        if (word == null || finger == null) {
            if (current != null && nowMs - lastSeenMs > maxDropoutMs) {
                reset()
                return DwellEvent.Cancelled
            }
            return null
        }

        val p = finger.position
        if (current == null) return start(word, p.x, p.y, nowMs)

        // A gap longer than the dropout budget that we never got a null sample for.
        if (nowMs - lastSeenMs > maxDropoutMs) return start(word, p.x, p.y, nowMs)

        val b = current.box
        // Vertical tolerance is capped by the line height, so moving to the next line always restarts.
        val yTol = minOf(jitterTolerance, maxOf(b.height * 0.6f, 0.01f))
        val sameRow = abs(p.y - anchorY) <= yTol
        val nearAnchor = sameRow && abs(p.x - anchorX) <= jitterTolerance
        val nearWord = sameRow && p.x >= b.left - jitterTolerance && p.x <= b.right + jitterTolerance
        val sameDwell = word.id == current.id || nearAnchor || nearWord
        if (!sameDwell) return start(word, p.x, p.y, nowMs)

        lastSeenMs = nowMs
        if (word.id == current.id) {
            // Let the anchor follow slow drift along the same word.
            anchorX += (p.x - anchorX) * 0.1f
            anchorY += (p.y - anchorY) * 0.1f
        }
        if (!fired && nowMs - startMs >= dwellMs) {
            fired = true
            return DwellEvent.Completed(current, nowMs)
        }
        return null
    }

    private fun start(word: WordBox, x: Float, y: Float, nowMs: Long): DwellEvent {
        this.word = word
        anchorX = x
        anchorY = y
        startMs = nowMs
        lastSeenMs = nowMs
        fired = false
        return DwellEvent.Started(word, nowMs)
    }

    override fun reset() {
        word = null
        fired = false
    }
}
