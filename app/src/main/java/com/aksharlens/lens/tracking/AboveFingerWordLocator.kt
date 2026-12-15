package com.aksharlens.lens.tracking

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.contracts.WordLocator
import kotlin.math.max

/**
 * Word-above-fingertip locator (TASKS A4).
 *
 * The fingertip covers the word under it, so the child is pointing at the line whose
 * bottom edge is just above the tip. A line still counts as "above" when the tip overlaps
 * the lower [overlapFraction] of it: the tip is the nail's edge, and a child's nail usually
 * rests on the word itself (checked on real photos, 2026-12-15). The line the tip sits in
 * wins over the one above it.
 * Lines further than [maxGapLines] line heights above the tip are ignored.
 *
 * On that line, the word whose x-range contains the tip wins; otherwise the nearest word by
 * horizontal edge distance, as long as the tip is within [edgeMargin] of the line's ends.
 */
class AboveFingerWordLocator(
    private val maxGapLines: Float = 1.5f,
    private val overlapFraction: Float = 0.7f,
    private val edgeMargin: Float = 0.08f,
) : WordLocator {

    override fun lineFor(finger: NPoint, page: PageText): TextLine? {
        var best: TextLine? = null
        var bestGap = Float.MAX_VALUE
        for (line in page.lines) {
            if (line.words.isEmpty()) continue
            val b = line.box
            val h = max(b.height, 0.005f)
            // The line must be above the tip (or the tip only in its lower part).
            if (finger.y < b.bottom - overlapFraction * h) continue
            val gap = finger.y - b.bottom
            if (gap > maxGapLines * h) continue
            if (finger.x < b.left - edgeMargin || finger.x > b.right + edgeMargin) continue
            if (gap < bestGap) {
                bestGap = gap
                best = line
            }
        }
        return best
    }

    override fun wordAbove(finger: NPoint, page: PageText): WordBox? {
        val line = lineFor(finger, page) ?: return null
        return nearestWordInX(finger.x, line)
    }

    companion object {
        fun nearestWordInX(x: Float, line: TextLine): WordBox? {
            var best: WordBox? = null
            var bestD = Float.MAX_VALUE
            for (w in line.words) {
                val d = when {
                    x < w.box.left -> w.box.left - x
                    x > w.box.right -> x - w.box.right
                    else -> 0f
                }
                // Prefer containment; tie-break by centre distance.
                val score = d * 10f + kotlin.math.abs(x - w.box.centerX) * 0.01f
                if (score < bestD) {
                    bestD = score
                    best = w
                }
            }
            return best
        }
    }
}
