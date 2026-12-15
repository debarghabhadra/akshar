package com.aksharlens.ui.practise.trace

import kotlin.math.hypot

/**
 * The "watch me first" animation before each letter (Duolingo-style): a pen draws the letter
 * stroke by stroke, in order, then the child's turn starts. Pure Kotlin so the timing and the
 * partial strokes are unit-tested; the screen only draws what this returns.
 *
 * It plays once per card (never loops), can be skipped by touching the card, replays from
 * "Show me", and is skipped entirely when the phone's animations are turned off.
 */
object TraceDemo {
    /** One stroke takes this long to draw; a short rest follows so each stroke reads as its own. */
    const val STROKE_MS = 650
    const val REST_MS = 180

    /** Letters with no stroke guide: the outline draws itself, then the letter fills in. */
    const val OUTLINE_MS = 1400

    fun durationMs(strokeCount: Int): Int =
        if (strokeCount == 0) OUTLINE_MS else strokeCount * (STROKE_MS + REST_MS)

    /**
     * The visible part of every stroke at [progress], where progress runs from 0 to
     * strokes.size: stroke i is complete once progress >= i + 1. Each result list holds the
     * drawn polyline, ending at the pen tip. Empty strokes are not returned.
     */
    fun visible(strokes: List<StrokeGuide>, progress: Float): List<List<GuidePoint>> =
        strokes.mapIndexedNotNull { i, st ->
            val f = (progress - i).coerceIn(0f, 1f)
            if (f <= 0f) null else prefix(st.points, f)
        }

    /** Where the pen is at [progress], or null when it is between letters / done. */
    fun penAt(strokes: List<StrokeGuide>, progress: Float): GuidePoint? {
        if (strokes.isEmpty() || progress <= 0f || progress >= strokes.size) return null
        val i = progress.toInt().coerceIn(0, strokes.size - 1)
        return prefix(strokes[i].points, progress - i).last()
    }

    /** The first [fraction] (0..1) of a polyline by length. */
    fun prefix(points: List<GuidePoint>, fraction: Float): List<GuidePoint> {
        if (points.size < 2 || fraction >= 1f) return points
        val lens = points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
        val total = lens.sum()
        if (total <= 0f) return points
        var left = total * fraction.coerceAtLeast(0f)
        val out = mutableListOf(points[0])
        for ((k, l) in lens.withIndex()) {
            if (left >= l) {
                out += points[k + 1]
                left -= l
            } else {
                val t = if (l == 0f) 0f else left / l
                val a = points[k]; val b = points[k + 1]
                out += GuidePoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                break
            }
        }
        return out
    }
}
