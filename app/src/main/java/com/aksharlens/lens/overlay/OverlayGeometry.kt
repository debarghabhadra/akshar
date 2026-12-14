package com.aksharlens.lens.overlay

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect

/** A rectangle in view pixels (pure Kotlin so it can be unit-tested). */
data class PxRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    fun inset(d: Float) = PxRect(left - d, top - d, right + d, bottom + d)
}

data class PxPoint(val x: Float, val y: Float)

/**
 * Maps normalised upright-image coordinates to view pixels for PreviewView's FILL_CENTER
 * scale type: the image is scaled to cover the view, then centred and cropped.
 * Preview and analysis both use 4:3, so the same mapping fits the camera picture.
 */
class ImageToViewMapper(
    private val imageWidth: Float,
    private val imageHeight: Float,
    private val viewWidth: Float,
    private val viewHeight: Float,
) {
    private val scale = maxOf(viewWidth / imageWidth, viewHeight / imageHeight)
    private val offsetX = (viewWidth - imageWidth * scale) / 2f
    private val offsetY = (viewHeight - imageHeight * scale) / 2f

    fun map(p: NPoint) = PxPoint(p.x * imageWidth * scale + offsetX, p.y * imageHeight * scale + offsetY)

    fun map(r: NRect) = PxRect(
        r.left * imageWidth * scale + offsetX,
        r.top * imageHeight * scale + offsetY,
        r.right * imageWidth * scale + offsetX,
        r.bottom * imageHeight * scale + offsetY,
    )

    /** View pixel back to normalised image coordinates (for "tap a word"). */
    fun unmap(x: Float, y: Float) = NPoint(
        (x - offsetX) / (imageWidth * scale),
        (y - offsetY) / (imageHeight * scale),
    )

    /** Where the whole image lands in the view (may extend past the view edges). */
    fun imageRect() = PxRect(offsetX, offsetY, offsetX + imageWidth * scale, offsetY + imageHeight * scale)
}

object PopoverPlacement {
    /**
     * Top-left of a popover of size [w]x[h] anchored above [anchor] with a [gap], kept fully
     * on-screen inside [margin]. If there is no room above, it goes below the anchor.
     */
    fun place(anchor: PxRect, w: Float, h: Float, viewW: Float, viewH: Float, gap: Float, margin: Float, topInset: Float = 0f): PxPoint {
        val x = (anchor.centerX - w / 2f).coerceIn(margin, maxOf(margin, viewW - w - margin))
        val above = anchor.top - gap - h
        val y = if (above >= margin + topInset) above else {
            (anchor.bottom + gap).coerceAtMost(maxOf(margin + topInset, viewH - h - margin))
        }
        return PxPoint(x, y)
    }
}
