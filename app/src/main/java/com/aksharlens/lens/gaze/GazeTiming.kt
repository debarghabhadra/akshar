package com.aksharlens.lens.gaze

/**
 * Counts for the gaze tracker's once-a-second report (pure Kotlin, unit-tested): camera frames
 * that arrived, landmarker results, and the median landmarker time and frame-to-result lag.
 */
class GazeTiming(private val periodMs: Long = 1_000) {
    data class Report(val cameraFps: Int, val fps: Int, val inferMs: Long, val lagMs: Long)

    private val lock = Any()
    private var start = -1L
    private var frames = 0
    private val infer = ArrayList<Long>()
    private val lag = ArrayList<Long>()

    fun frameArrived(nowMs: Long) = synchronized(lock) {
        if (start < 0) start = nowMs
        frames++
    }

    fun result(inferMs: Long, lagMs: Long) = synchronized(lock) {
        if (inferMs >= 0) infer += inferMs
        if (lagMs >= 0) lag += lagMs
    }

    /** A report once per period, then the counts start again; null until a period has passed. */
    fun reportIfDue(nowMs: Long): Report? = synchronized(lock) {
        if (start < 0 || nowMs - start < periodMs) return null
        val secs = (nowMs - start) / 1000f
        val r = Report(
            cameraFps = Math.round(frames / secs),
            fps = Math.round(infer.size / secs),
            inferMs = median(infer),
            lagMs = median(lag),
        )
        start = nowMs
        frames = 0
        infer.clear()
        lag.clear()
        r
    }

    private fun median(v: List<Long>): Long = if (v.isEmpty()) 0 else v.sorted()[v.size / 2]
}
