package com.aksharlens.ui.practise.trace

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.aksharlens.R
import com.aksharlens.core.contracts.Lang

/**
 * Places one letter in a box the same way for drawing and for the coverage mask, so the trail,
 * the guides and the scoring all line up with what the child sees.
 */
class GlyphRender(private val letter: String, private val typeface: Typeface) {
    private val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = this@GlyphRender.typeface
        textSize = 100f
    }
    private val bounds = Rect().also { base.getTextBounds(letter, 0, letter.length, it) }

    /** Text size and baseline origin that fit the letter in a [w] x [h] box with a margin. */
    fun layout(w: Float, h: Float, fill: Float = 0.74f): Triple<Float, Float, Float> {
        val bw = bounds.width().coerceAtLeast(1).toFloat()
        val bh = bounds.height().coerceAtLeast(1).toFloat()
        val scale = minOf(w * fill / bw, h * fill / bh)
        val x = (w - bw * scale) / 2f - bounds.left * scale
        val y = (h - bh * scale) / 2f - bounds.top * scale
        return Triple(100f * scale, x, y)
    }

    fun paint(w: Float, h: Float, style: Paint.Style = Paint.Style.FILL): Paint {
        val (size, _, _) = layout(w, h)
        return Paint(base).apply { textSize = size; this.style = style }
    }

    /** The letter's outline as a path in a [w] x [h] box (for clipping the trail). */
    fun path(w: Float, h: Float): Path {
        val (size, x, y) = layout(w, h)
        val p = Paint(base).apply { textSize = size }
        return Path().also { p.getTextPath(letter, 0, letter.length, x, y, it) }
    }

    fun draw(canvas: Canvas, w: Float, h: Float, paint: Paint) {
        val (_, x, y) = layout(w, h)
        canvas.drawText(letter, x, y, paint)
    }

    /** Coverage mask for a box of this aspect ratio (rendered small; normalised coordinates). */
    fun mask(w: Float, h: Float, cols: Int = 40): LetterMask {
        val mw = 200
        val mh = (200f * h / w).toInt().coerceIn(50, 400)
        val bmp = createBitmap(mw, mh)
        draw(Canvas(bmp), mw.toFloat(), mh.toFloat(), paint(mw.toFloat(), mh.toFloat()))
        val px = IntArray(mw * mh)
        bmp.getPixels(px, 0, mw, 0, 0, mw, mh)
        bmp.recycle()
        val alpha = IntArray(px.size) { (px[it] ushr 24) and 0xFF }
        val rows = (cols * mh / mw.toFloat()).toInt().coerceAtLeast(10)
        return LetterMask.fromAlpha(mw, mh, alpha, cols, rows)
    }

    companion object {
        fun typefaceFor(context: Context, lang: Lang): Typeface =
            runCatching {
                ResourcesCompat.getFont(context, if (lang == Lang.HINDI) R.font.noto_devanagari_400 else R.font.lexend_400)
            }.getOrNull() ?: Typeface.DEFAULT
    }
}
