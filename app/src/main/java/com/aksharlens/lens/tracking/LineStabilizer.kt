package com.aksharlens.lens.tracking

/**
 * Line hysteresis (PRD M1): the highlighted line only changes after the finger has been on a
 * new line for [holdMs]. Losing the line (null) also waits [holdMs], so the strip doesn't blink.
 */
class LineStabilizer(private val holdMs: Long = 150L) {
    private var shown: Int? = null
    private var candidate: Int? = null
    private var candidateSince = 0L
    private var initialised = false

    fun update(lineIndex: Int?, nowMs: Long): Int? {
        if (!initialised) {
            initialised = true
            shown = lineIndex
            candidate = lineIndex
            candidateSince = nowMs
            return shown
        }
        if (shown == null && lineIndex != null) {
            // Nothing highlighted yet: show the first line straight away.
            shown = lineIndex
            candidate = lineIndex
            return shown
        }
        if (lineIndex == shown) {
            candidate = lineIndex
            return shown
        }
        if (lineIndex != candidate) {
            candidate = lineIndex
            candidateSince = nowMs
        }
        if (nowMs - candidateSince >= holdMs) shown = candidate
        return shown
    }

    fun reset() {
        initialised = false
        shown = null
        candidate = null
    }
}
