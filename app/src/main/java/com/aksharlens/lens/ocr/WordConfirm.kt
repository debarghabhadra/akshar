package com.aksharlens.lens.ocr

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.contracts.WordLocator
import kotlin.math.abs
import kotlin.math.max

/**
 * Checks the word a dwell landed on against the camera picture of THAT moment.
 *
 * The page is read once and then followed by shifting it (PageTracker). When the phone is held
 * in the hand and moves closer or tilts, that shift is not enough and the boxes drift onto the
 * next word or line (phone test 2026-12-15: finger on "PERSONAL", card showed "etect").
 * So when a dwell completes, a small strip of the current frame around the fingertip is read
 * once more and the word above the fingertip is taken from that. This is one small read per
 * dwell (every 1.5 s at most), never per frame. Pure Kotlin.
 */
object WordConfirm {
    /** Strip around the tip: a few words each side, two lines above, a little below. */
    fun cropAround(tip: NPoint): NRect = NRect(
        (tip.x - HALF_W).coerceAtLeast(0f),
        (tip.y - ABOVE).coerceAtLeast(0f),
        (tip.x + HALF_W).coerceAtMost(1f),
        (tip.y + BELOW).coerceAtMost(1f),
    )

    data class Outcome(
        /** The word to show and speak, or null to stay silent (only a fragment was seen). */
        val word: WordBox?,
        /** The page boxes have drifted from the real page: read the page again. */
        val drifted: Boolean,
        val why: String,
    )

    /**
     * [crop]: the OCR of the strip, boxes normalised to the strip. [cropRect]: the strip in
     * frame coordinates. [original]: the word the tracked page put under the finger.
     */
    fun choose(
        crop: PageText?,
        cropRect: NRect,
        finger: NPoint,
        original: WordBox,
        locator: WordLocator,
        dict: EnglishWords?,
    ): Outcome {
        val originalOk = WordCheck.isWord(original.text, dict)
        if (crop == null || crop.isEmpty) {
            // Nothing read (blur, timeout): trust the page only if it is a real word.
            return Outcome(if (originalOk) original else null, drifted = false, why = "strip unread")
        }
        val mapped = toFrame(crop, cropRect)
        val seen = locator.wordAbove(finger, mapped)
            ?: return Outcome(if (originalOk) original else null, drifted = false, why = "no word above tip in strip")
        val seenText = WordCheck.clean(seen.text)
        val drifted = drifted(original.box, seen.box)
        val out = when {
            // Same place: the page was read from a sharper photo, so keep its spelling.
            originalOk && !drifted -> original.copy(box = seen.box)
            WordCheck.isWord(seen.text, dict) -> original.copy(text = seenText, box = seen.box, script = seen.script)
            // The strip saw part of the page word (cut off, or half under the nail).
            originalOk && contains(original.text, seenText) -> original.copy(box = seen.box)
            else -> null
        }
        return Outcome(out, drifted, if (out == null) "fragment '${seen.text}'" else "seen '${seen.text}'")
    }

    private fun contains(whole: String, part: String): Boolean {
        val w = WordCheck.clean(whole).lowercase()
        val p = part.lowercase()
        return p.isNotEmpty() && w.contains(p)
    }

    /** The two boxes are not the same word: centres more than a line apart, or no overlap in x. */
    internal fun drifted(a: NRect, b: NRect): Boolean {
        val h = max(max(a.height, b.height), 0.01f)
        val dy = abs(a.centerY - b.centerY)
        val overlapX = minOf(a.right, b.right) - maxOf(a.left, b.left)
        return dy > 0.8f * h || overlapX <= 0f
    }

    /** Strip boxes -> frame boxes. Words cut by the strip's left or right edge are dropped. */
    internal fun toFrame(crop: PageText, r: NRect): PageText {
        val lines = crop.lines.mapNotNull { line ->
            val words = line.words.filter { w ->
                val cutLeft = w.box.left <= EDGE && r.left > 0f
                val cutRight = w.box.right >= 1f - EDGE && r.right < 1f
                !cutLeft && !cutRight
            }.map { w -> w.copy(box = map(w.box, r)) }
            if (words.isEmpty()) return@mapNotNull null
            TextLine(
                index = line.index,
                text = words.joinToString(" ") { it.text },
                box = NRect(words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom }),
                words = words,
            )
        }
        return crop.copy(lines = lines)
    }

    private fun map(b: NRect, r: NRect) = NRect(
        r.left + b.left * r.width,
        r.top + b.top * r.height,
        r.left + b.right * r.width,
        r.top + b.bottom * r.height,
    )

    private const val HALF_W = 0.3f
    private const val ABOVE = 0.14f
    private const val BELOW = 0.04f
    private const val EDGE = 0.01f
}
