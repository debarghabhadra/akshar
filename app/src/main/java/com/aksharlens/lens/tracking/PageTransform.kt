package com.aksharlens.lens.tracking

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.TextLine

/**
 * Page motion since the OCR frame, in normalised upright coordinates:
 * x' = m00 x + m01 y + dx, y' = m10 x + m11 y + dy.
 *
 * The tracker fits a similarity (slide, tilt and zoom) in pixels; in normalised coordinates
 * that becomes this affine form because the frame is not square. With the defaults it is a
 * plain translation, as before.
 */
data class PageTransform(
    val dx: Float,
    val dy: Float,
    val m00: Float = 1f,
    val m01: Float = 0f,
    val m10: Float = 0f,
    val m11: Float = 1f,
) {
    val isTranslation: Boolean get() = m00 == 1f && m01 == 0f && m10 == 0f && m11 == 1f

    fun map(p: NPoint) = NPoint(m00 * p.x + m01 * p.y + dx, m10 * p.x + m11 * p.y + dy)

    /** The point on the OCR frame that is now at [p]. */
    fun unmap(p: NPoint): NPoint {
        val det = m00 * m11 - m01 * m10
        if (kotlin.math.abs(det) < 1e-6f) return NPoint(p.x - dx, p.y - dy)
        val x = p.x - dx
        val y = p.y - dy
        return NPoint((m11 * x - m01 * y) / det, (-m10 * x + m00 * y) / det)
    }

    /** Axis-aligned box around the moved corners (a few degrees of tilt barely grows it). */
    fun apply(r: NRect): NRect {
        if (isTranslation) return NRect(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy)
        val a = map(NPoint(r.left, r.top))
        val b = map(NPoint(r.right, r.top))
        val c = map(NPoint(r.left, r.bottom))
        val d = map(NPoint(r.right, r.bottom))
        return NRect(
            minOf(a.x, b.x, c.x, d.x),
            minOf(a.y, b.y, c.y, d.y),
            maxOf(a.x, b.x, c.x, d.x),
            maxOf(a.y, b.y, c.y, d.y),
        )
    }

    /** The OCR result moved onto the current frame. Word ids and line indexes are kept. */
    fun apply(page: PageText): PageText {
        if (this == IDENTITY) return page
        return page.copy(
            lines = page.lines.map { line ->
                TextLine(
                    index = line.index,
                    text = line.text,
                    box = apply(line.box),
                    words = line.words.map { it.copy(box = apply(it.box)) },
                )
            },
        )
    }

    /** Moves [t] of the way from this transform to [other] (smoothing). */
    fun lerp(other: PageTransform, t: Float) = PageTransform(
        dx + t * (other.dx - dx),
        dy + t * (other.dy - dy),
        m00 + t * (other.m00 - m00),
        m01 + t * (other.m01 - m01),
        m10 + t * (other.m10 - m10),
        m11 + t * (other.m11 - m11),
    )

    /** Largest change of any point of the unit square between the two transforms. */
    fun distanceTo(o: PageTransform): Float {
        var worst = 0f
        for (p in CORNERS) {
            val a = map(p)
            val b = o.map(p)
            worst = maxOf(worst, kotlin.math.abs(a.x - b.x), kotlin.math.abs(a.y - b.y))
        }
        return worst
    }

    companion object {
        val IDENTITY = PageTransform(0f, 0f)
        private val CORNERS = listOf(NPoint(0f, 0f), NPoint(1f, 0f), NPoint(0f, 1f), NPoint(1f, 1f), NPoint(0.5f, 0.5f))
    }
}
