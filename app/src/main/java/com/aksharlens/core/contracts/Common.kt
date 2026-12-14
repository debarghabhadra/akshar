package com.aksharlens.core.contracts

/*
 * FROZEN CONTRACTS — owned by the integrator.
 * Do not edit this package from a track branch. Ask the integrator and log it in docs/DECISIONS.md.
 * Everything here is pure Kotlin (no android.* imports) so it can be unit-tested on the JVM.
 */

/** Injectable clock so dwell/screening logic is testable. */
fun interface Clock {
    fun nowMs(): Long

    companion object {
        val SYSTEM = Clock { System.currentTimeMillis() }
    }
}

/** The two reading languages. [bcp47] is passed to TextToSpeech / SpeechRecognizer. */
enum class Lang(val bcp47: String) {
    HINDI("hi-IN"),
    ENGLISH("en-IN"),
}

/**
 * Point in **normalised upright-image coordinates**: (0,0) is the top-left and (1,1) the
 * bottom-right of the analysed camera frame *after* rotation to portrait.
 * Track A maps these to screen pixels in the overlay.
 */
data class NPoint(val x: Float, val y: Float)

/** Axis-aligned rectangle in the same normalised coordinates as [NPoint]. */
data class NRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    fun contains(p: NPoint): Boolean = p.x in left..right && p.y in top..bottom
}
