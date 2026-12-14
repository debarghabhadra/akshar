package com.aksharlens.lens.demo

import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.PageText
import com.aksharlens.lens.pipeline.LensPipeline

/**
 * Plays a recorded finger path over a known page through the SAME [LensPipeline] as the live
 * lens, so line highlight, word choice and dwell behave exactly as on stage. Pure Kotlin; the
 * replay engine adds the timing. The page is locked (no OCR, no tracking in a replay).
 */
class ReplayDriver(
    private val page: PageText,
    val path: List<Pair<Long, FingerTip?>>,
    private val pipeline: LensPipeline,
) {
    init {
        pipeline.setPage(page)
        pipeline.setLocked(true, 0)
    }

    /** Feed path entry [index] at absolute time [nowMs]; returns the dwell event, if any. */
    fun step(index: Int, nowMs: Long): DwellEvent? {
        val tip = path[index].second?.copy(timestampMs = nowMs)
        return pipeline.onFinger(tip, nowMs)
    }

    /** The pipeline's state, always labelled as a replay (we never present it as live). */
    val state: LensState get() = pipeline.state.copy(status = LensStatus.DEMO_REPLAY, page = page, pageLocked = true)
}
