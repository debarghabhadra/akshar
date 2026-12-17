package com.aksharlens.lens.pipeline

/**
 * Steadiness numbers for the live lens (polish plan task 7), pure Kotlin so the same counters
 * run on the phone (shown in Developer mode through DevLog) and in JVM tests.
 *
 * - time to first page / first highlight, from the first camera frame;
 * - lost events per minute (tracking gave up, past the grace period);
 * - highlight changes per second (active line or focused word switched), over the last 10 s;
 * - page jitter: how far the tracked page moves per frame while the camera is still.
 */
class LensMetrics(private val windowMs: Long = 10_000L) {
    var startMs: Long? = null
        private set
    var firstPageMs: Long? = null
        private set
    var firstHighlightMs: Long? = null
        private set
    var lostEvents = 0
        private set
    var highlightChanges = 0
        private set

    private val lostTimes = ArrayDeque<Long>()
    private val changeTimes = ArrayDeque<Long>()
    private var lastLine: Int? = null
    private var lastWord: Int? = null
    private var jitterSum = 0.0
    private var jitterN = 0

    fun onFrame(nowMs: Long) {
        if (startMs == null) startMs = nowMs
    }

    fun onPage(nowMs: Long) {
        if (firstPageMs == null) firstPageMs = nowMs
    }

    fun onLost(nowMs: Long) {
        lostEvents++
        lostTimes.addLast(nowMs)
    }

    fun onHighlight(line: Int?, word: Int?, nowMs: Long) {
        if (line != null && firstHighlightMs == null) firstHighlightMs = nowMs
        if (line != lastLine || word != lastWord) {
            if (lastLine != null || lastWord != null) {
                highlightChanges++
                changeTimes.addLast(nowMs)
            }
            lastLine = line
            lastWord = word
        }
    }

    /** Page movement this frame (normalised), counted only while the camera is still. */
    fun onStillJitter(delta: Float) {
        jitterSum += delta
        jitterN++
    }

    fun timeToFirstPageMs(): Long? = firstPageMs?.let { it - (startMs ?: it) }
    fun timeToFirstHighlightMs(): Long? = firstHighlightMs?.let { it - (startMs ?: it) }

    fun lostPerMinute(nowMs: Long): Float {
        trim(lostTimes, nowMs, 60_000L)
        val span = minOf(60_000L, nowMs - (startMs ?: nowMs)).coerceAtLeast(1_000L)
        return lostTimes.size * 60_000f / span
    }

    fun changesPerSecond(nowMs: Long): Float {
        trim(changeTimes, nowMs, windowMs)
        val span = minOf(windowMs, nowMs - (startMs ?: nowMs)).coerceAtLeast(1_000L)
        return changeTimes.size * 1_000f / span
    }

    /** Mean page movement per still frame, in thousandths of the frame width. */
    fun stillJitterMilli(): Float = if (jitterN == 0) 0f else (jitterSum / jitterN * 1000.0).toFloat()

    fun snapshot(nowMs: Long): Map<String, String> = buildMap {
        timeToFirstPageMs()?.let { put("lens.firstPageMs", it.toString()) }
        timeToFirstHighlightMs()?.let { put("lens.firstHighlightMs", it.toString()) }
        put("lens.lostPerMin", "%.1f".format(lostPerMinute(nowMs)))
        put("lens.highlightChangesPerSec", "%.2f".format(changesPerSecond(nowMs)))
        put("lens.stillJitter", "%.2f".format(stillJitterMilli()))
    }

    private fun trim(q: ArrayDeque<Long>, nowMs: Long, span: Long) {
        while (q.isNotEmpty() && nowMs - q.first() > span) q.removeFirst()
    }
}
