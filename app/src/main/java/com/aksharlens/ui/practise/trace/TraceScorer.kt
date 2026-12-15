package com.aksharlens.ui.practise.trace

import kotlin.math.hypot

/**
 * Scores one tracing attempt on one letter (TASKS: Letter Trace). Pure Kotlin, no clock.
 *
 * Child-safe by design: nothing here says "wrong". Going off the letter only pauses the trail
 * and the haptic pulse; the card completes once enough of the letter has been covered.
 */
class TraceScorer(
    private val mask: LetterMask,
    private val config: Config = Config(),
) {
    data class Config(
        val brushCells: Int = 3,          // cells around the fingertip counted as covered (a fingertip is ~10 cells wide)
        val onLetterTolerance: Int = 1,   // cells of slack for "on the letter"
        val completeCoverage: Float = 0.7f,
        val tickSpacing: Float = 0.05f,   // normalised distance on the letter between haptic ticks
        val startRadius: Float = 0.18f,   // how close to the start dot the first stroke must begin
    )

    /** What the screen should do for one finger sample. */
    data class Feedback(val onLetter: Boolean, val tick: Boolean, val justCompleted: Boolean)

    private val covered = BooleanArray(mask.cols * mask.rows)
    private var coveredCount = 0
    private var last: Pair<Float, Float>? = null
    private var sinceTick = 0f
    private var firstOnLetter: Pair<Float, Float>? = null

    var isComplete: Boolean = false
        private set

    val coverage: Float get() = if (mask.size == 0) 0f else coveredCount.toFloat() / mask.size

    /** Finger lifted: the next point starts a new stroke (no line drawn across the gap). */
    fun lift() {
        last = null
    }

    fun add(x: Float, y: Float): Feedback {
        val on = mask.near(x, y, config.onLetterTolerance)
        val prev = last
        // Fill in between samples so a fast swipe still counts.
        if (prev != null) {
            val d = hypot(x - prev.first, y - prev.second)
            val steps = (d * mask.cols).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val t = i / steps.toFloat()
                paint(prev.first + (x - prev.first) * t, prev.second + (y - prev.second) * t)
            }
            if (on) sinceTick += d
        } else {
            paint(x, y)
        }
        last = x to y
        if (on && firstOnLetter == null) firstOnLetter = x to y

        var tick = false
        if (on && sinceTick >= config.tickSpacing) {
            tick = true
            sinceTick = 0f
        }
        var completed = false
        if (!isComplete && coverage >= config.completeCoverage) {
            isComplete = true
            completed = true
        }
        return Feedback(onLetter = on, tick = tick, justCompleted = completed)
    }

    /** True if the first touch on the letter began near [start] (a box-normalised guide point). */
    fun startedNear(start: GuidePoint): Boolean {
        val f = firstOnLetter ?: return false
        val b = mask.bounds
        val sx = b[0] + start.x * (b[2] - b[0])
        val sy = b[1] + start.y * (b[3] - b[1])
        return hypot(f.first - sx, f.second - sy) <= config.startRadius
    }

    fun clear() {
        covered.fill(false)
        coveredCount = 0
        last = null
        sinceTick = 0f
        firstOnLetter = null
        isComplete = false
    }

    /** Covered letter cells (for drawing the glowing trail on the letter). */
    fun isCovered(c: Int, r: Int): Boolean = c in 0 until mask.cols && r in 0 until mask.rows && covered[r * mask.cols + c]

    private fun paint(x: Float, y: Float) {
        val (c, r) = mask.cellOf(x, y)
        val b = config.brushCells
        for (dr in -b..b) for (dc in -b..b) {
            val cc = c + dc; val rr = r + dr
            if (dc * dc + dr * dr > b * b) continue
            if (mask[cc, rr] && !covered[rr * mask.cols + cc]) {
                covered[rr * mask.cols + cc] = true
                coveredCount++
            }
        }
    }
}

/** Progress through one set of cards. Stars count finished cards; there is no score. */
class TraceSession(val cards: List<TraceCard> = TraceCards.all) {
    var index: Int = 0
        private set
    private val done = mutableSetOf<Int>()

    val card: TraceCard get() = cards[index]
    val finishedCount: Int get() = done.size
    val progress: Float get() = (index + 1).toFloat() / cards.size

    fun markDone() {
        done += index
    }

    fun isDone(i: Int = index) = i in done

    /** Jump straight to card [i] (the letter strip). */
    fun goTo(i: Int) {
        index = i.coerceIn(0, cards.size - 1)
    }

    /** Next card, wrapping to the first after the last. */
    fun next() {
        index = (index + 1) % cards.size
    }
}
