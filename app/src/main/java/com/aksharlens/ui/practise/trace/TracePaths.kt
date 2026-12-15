package com.aksharlens.ui.practise.trace

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean centre-line strokes for English a–z, in school print order, on a notebook grid.
 *
 * Coordinates are in a unit square: x 0..1 left to right, y 0..1 top to bottom. The four
 * notebook lines are [TOP] (tall letters), [MID] (x-height), [BASE] (baseline) and [DROP]
 * (tails of g, j, p, q, y). Letter Trace draws the letter FROM these strokes as a thick track,
 * so what the child sees is exactly what the finger is checked against.
 *
 * Arcs use screen angles: 0° points right, 90° points down. A negative sweep goes
 * anticlockwise on screen (the way c, a, d, o are written).
 */
object TracePaths {
    const val TOP = 0.12f
    const val MID = 0.42f
    const val BASE = 0.80f
    const val DROP = 0.98f

    private const val CY = 0.61f // centre of a round bowl between MID and BASE
    private const val RX = 0.17f
    private const val RY = 0.19f

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float): List<GuidePoint> {
        val n = 8
        return (0..n).map { i -> val t = i / n.toFloat(); GuidePoint(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t) }
    }

    private fun arc(cx: Float, cy: Float, rx: Float, ry: Float, startDeg: Float, sweepDeg: Float): List<GuidePoint> {
        val n = (kotlin.math.abs(sweepDeg) / 6f).toInt().coerceAtLeast(4)
        return (0..n).map { i ->
            val a = (startDeg + sweepDeg * i / n) * PI / 180.0
            GuidePoint(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat())
        }
    }

    /** Joins parts into one stroke, dropping a repeated joint point. */
    private fun stroke(vararg parts: List<GuidePoint>): StrokeGuide {
        val pts = mutableListOf<GuidePoint>()
        parts.forEach { p -> p.forEach { if (pts.isEmpty() || dist(pts.last(), it) > 1e-4f) pts += it } }
        return StrokeGuide(pts)
    }

    private fun dist(a: GuidePoint, b: GuidePoint) = kotlin.math.hypot(a.x - b.x, a.y - b.y)

    /** A dot (i, j): a stroke so short that touching it is enough. */
    private fun dot(x: Float, y: Float) = StrokeGuide(listOf(GuidePoint(x, y), GuidePoint(x, y + 0.012f)))

    fun forLetter(letter: String): List<StrokeGuide> = all[letter].orEmpty()

    val all: Map<String, List<StrokeGuide>> = mapOf(
        // Round letters start at the top right and go anticlockwise, then the stem.
        "a" to listOf(stroke(arc(0.46f, CY, RX, RY, -30f, -360f)), stroke(line(0.63f, MID, 0.63f, BASE))),
        "b" to listOf(stroke(line(0.33f, TOP, 0.33f, BASE)), stroke(arc(0.50f, CY, RX, RY, 180f, 360f))),
        "c" to listOf(stroke(arc(0.52f, CY, RX, RY, -40f, -280f))),
        "d" to listOf(stroke(arc(0.46f, CY, RX, RY, -30f, -360f)), stroke(line(0.63f, TOP, 0.63f, BASE))),
        "e" to listOf(stroke(line(0.31f, CY, 0.67f, CY), arc(0.49f, CY, 0.18f, RY, 0f, -320f))),
        "f" to listOf(
            stroke(arc(0.56f, 0.24f, 0.11f, 0.10f, -20f, -160f), line(0.45f, 0.24f, 0.45f, BASE)),
            stroke(line(0.32f, MID, 0.62f, MID)),
        ),
        "g" to listOf(
            stroke(arc(0.46f, CY, RX, RY, -30f, -360f)),
            stroke(line(0.63f, MID, 0.63f, 0.88f), arc(0.50f, 0.88f, 0.13f, 0.10f, 0f, 160f)),
        ),
        "h" to listOf(
            stroke(line(0.33f, TOP, 0.33f, BASE)),
            stroke(arc(0.48f, 0.56f, 0.15f, 0.13f, 180f, 180f), line(0.63f, 0.56f, 0.63f, BASE)),
        ),
        "i" to listOf(stroke(line(0.50f, MID, 0.50f, BASE)), dot(0.50f, 0.27f)),
        "j" to listOf(
            stroke(line(0.56f, MID, 0.56f, 0.88f), arc(0.44f, 0.88f, 0.12f, 0.10f, 0f, 160f)),
            dot(0.56f, 0.27f),
        ),
        "k" to listOf(
            stroke(line(0.36f, TOP, 0.36f, BASE)),
            stroke(line(0.65f, MID, 0.36f, 0.63f), line(0.36f, 0.63f, 0.67f, BASE)),
        ),
        "l" to listOf(stroke(line(0.50f, TOP, 0.50f, BASE))),
        "m" to listOf(
            stroke(line(0.27f, MID, 0.27f, BASE)),
            stroke(arc(0.375f, 0.54f, 0.105f, 0.12f, 180f, 180f), line(0.48f, 0.54f, 0.48f, BASE)),
            stroke(arc(0.585f, 0.54f, 0.105f, 0.12f, 180f, 180f), line(0.69f, 0.54f, 0.69f, BASE)),
        ),
        "n" to listOf(
            stroke(line(0.34f, MID, 0.34f, BASE)),
            stroke(arc(0.49f, 0.56f, 0.15f, 0.13f, 180f, 180f), line(0.64f, 0.56f, 0.64f, BASE)),
        ),
        "o" to listOf(stroke(arc(0.50f, CY, 0.18f, RY, -90f, -360f))),
        "p" to listOf(stroke(line(0.33f, MID, 0.33f, DROP)), stroke(arc(0.50f, CY, RX, RY, 180f, 360f))),
        "q" to listOf(stroke(arc(0.46f, CY, RX, RY, -30f, -360f)), stroke(line(0.63f, MID, 0.63f, DROP))),
        "r" to listOf(
            stroke(line(0.38f, MID, 0.38f, BASE)),
            stroke(arc(0.52f, 0.56f, 0.14f, 0.13f, 180f, 120f)),
        ),
        "s" to listOf(
            stroke(arc(0.50f, 0.515f, 0.15f, 0.095f, -20f, -250f), arc(0.50f, 0.705f, 0.15f, 0.095f, -90f, 250f)),
        ),
        "t" to listOf(
            stroke(line(0.48f, 0.20f, 0.48f, 0.74f), arc(0.56f, 0.74f, 0.08f, 0.06f, 180f, -150f)),
            stroke(line(0.34f, MID, 0.62f, MID)),
        ),
        "u" to listOf(
            stroke(line(0.34f, MID, 0.34f, 0.67f), arc(0.49f, 0.67f, 0.15f, 0.13f, 180f, -180f)),
            stroke(line(0.64f, MID, 0.64f, BASE)),
        ),
        "v" to listOf(stroke(line(0.32f, MID, 0.50f, BASE), line(0.50f, BASE, 0.68f, MID))),
        "w" to listOf(
            stroke(
                line(0.24f, MID, 0.37f, BASE), line(0.37f, BASE, 0.50f, 0.52f),
                line(0.50f, 0.52f, 0.63f, BASE), line(0.63f, BASE, 0.76f, MID),
            ),
        ),
        "x" to listOf(stroke(line(0.33f, MID, 0.67f, BASE)), stroke(line(0.67f, MID, 0.33f, BASE))),
        "y" to listOf(stroke(line(0.33f, MID, 0.51f, 0.76f)), stroke(line(0.67f, MID, 0.38f, DROP))),
        "z" to listOf(stroke(line(0.33f, MID, 0.67f, MID), line(0.67f, MID, 0.33f, BASE), line(0.33f, BASE, 0.67f, BASE))),
    )
}
