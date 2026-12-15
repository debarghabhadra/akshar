package com.aksharlens.lens.gaze

/**
 * Maps raw iris positions to "where along the line" (0 = line start, 1 = line end), from a short
 * calibration where the child looks at Ollie on the left, then on the right. Works whichever way
 * the front camera mirrors, because the two ends are measured, not assumed.
 */
class GazeCalibration(val left: Float, val right: Float) {
    fun map(h: Float): Float = (h - left) / (right - left)

    companion object {
        const val MIN_SPAN = 0.03f
        const val MIN_SAMPLES = 5

        /** Median of each look; null if the eyes weren't seen enough or barely moved. */
        fun from(lookLeft: List<GazeSample>, lookRight: List<GazeSample>): GazeCalibration? {
            val l = lookLeft.usable()
            val r = lookRight.usable()
            if (l.size < MIN_SAMPLES || r.size < MIN_SAMPLES) return null
            val lm = median(l)
            val rm = median(r)
            if (kotlin.math.abs(rm - lm) < MIN_SPAN) return null
            return GazeCalibration(lm, rm)
        }

        private fun List<GazeSample>.usable() = filter { it.faceFound && it.eyesOpen && !it.h.isNaN() }.map { it.h }
        internal fun median(v: List<Float>): Float = v.sorted().let { it[it.size / 2] }
    }
}

/** Parent-facing outcome of one Silent Reading Check. Never shown to the child. */
data class ReadingRhythm(
    val linesFollowed: Int,
    val reReads: Int,
    val longPauses: Int,
    val durationMs: Long,
    val trackedFraction: Float,
) {
    val enoughData: Boolean get() = trackedFraction >= 0.6f
    fun smooth(expectedLines: Int): Boolean = reReads <= expectedLines && longPauses <= 1

    /** Plain words for the parent summary (no scores, no labels). */
    fun summary(expectedLines: Int): String = when {
        !enoughData -> "Ollie couldn't see the eyes clearly enough this time. Try again in brighter light, with the phone at arm's length."
        smooth(expectedLines) -> "Reading rhythm: smooth. The eyes moved steadily along each line."
        else -> "Some re-reading noticed: the eyes went back over words $reReads times" +
            (if (longPauses > 0) " and paused $longPauses times" else "") + ". This is common while reading is still growing."
    }
}

/**
 * Turns a stream of gaze samples into reading-rhythm counts (pure Kotlin, unit-tested):
 * - a big jump back to the left after reaching the right side = moving to the next line;
 * - a smaller jump back within a line = re-reading;
 * - no forward progress for [Config.pauseMs] = a long pause.
 * Blinks and frames without a face are skipped, and counted for [ReadingRhythm.trackedFraction].
 */
class GazeSweepAnalyzer(private val cal: GazeCalibration, private val config: Config = Config()) {
    data class Config(
        val smoothWindow: Int = 5,
        val sweepDrop: Float = 0.45f,
        val sweepFrom: Float = 0.55f,
        val reReadDrop: Float = 0.15f,
        val recover: Float = 0.05f,
        val progressStep: Float = 0.02f,
        val pauseMs: Long = 1_500,
    )

    private val window = ArrayDeque<Float>()
    private var total = 0
    private var valid = 0
    private var firstT = -1L
    private var lastT = -1L
    private var lineMax = Float.NaN
    private var lines = 1
    private var reReads = 0
    private var inDip = false
    private var lastProgressT = -1L
    private var pauses = 0
    private var inPause = false

    fun add(s: GazeSample) {
        total++
        if (firstT < 0) firstT = s.tMs
        lastT = s.tMs
        if (!s.faceFound || !s.eyesOpen || s.h.isNaN()) return
        valid++
        window.addLast(cal.map(s.h))
        if (window.size > config.smoothWindow) window.removeFirst()
        val x = GazeCalibration.median(window.toList())

        if (lineMax.isNaN()) {
            lineMax = x
            lastProgressT = s.tMs
            return
        }
        when {
            lineMax >= config.sweepFrom && x < lineMax - config.sweepDrop -> {
                lines++
                lineMax = x
                inDip = false
                progress(s.tMs)
            }
            x > lineMax + config.progressStep -> {
                lineMax = x
                inDip = false
                progress(s.tMs)
            }
            x < lineMax - config.reReadDrop -> {
                if (!inDip) {
                    reReads++
                    inDip = true
                }
            }
            x >= lineMax - config.recover -> inDip = false
        }
        if (!inPause && s.tMs - lastProgressT >= config.pauseMs) {
            pauses++
            inPause = true
        }
    }

    private fun progress(t: Long) {
        lastProgressT = t
        inPause = false
    }

    fun result(): ReadingRhythm = ReadingRhythm(
        linesFollowed = lines,
        reReads = reReads,
        longPauses = pauses,
        durationMs = if (firstT < 0) 0 else lastT - firstT,
        trackedFraction = if (total == 0) 0f else valid.toFloat() / total,
    )
}
