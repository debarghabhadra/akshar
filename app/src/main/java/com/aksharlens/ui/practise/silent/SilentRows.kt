package com.aksharlens.ui.practise.silent

/** One row of text on screen: a passage line, or part of one that wrapped. Pixels on screen. */
internal data class RowGeom(val line: Int, val text: String, val rightPx: Float, val centreYPx: Float)

/**
 * What the eye tracker follows: the rows on screen, where each sits from the first (0) to the
 * last (1), where each ends across the calibrated width (0..1), and which passage line each
 * belongs to (for the highlight).
 */
internal data class TrackRows(val texts: List<String>, val lineY: List<Float>, val lineEnds: List<Float>, val rowLine: List<Int>)

/** [leftPx] and [rightPx] are Ollie's left and right calibration spots on screen. */
internal fun trackRows(rows: List<RowGeom>, leftPx: Float, rightPx: Float): TrackRows? {
    if (rows.isEmpty() || rightPx - leftPx <= 1f) return null
    val w = rightPx - leftPx
    return TrackRows(
        texts = rows.map { it.text },
        lineY = lineFractions(rows.mapIndexed { i, r -> i to r.centreYPx }.toMap(), rows.size),
        lineEnds = rows.map { ((it.rightPx - leftPx) / w).coerceIn(0.05f, 1f) },
        rowLine = rows.map { it.line },
    )
}
