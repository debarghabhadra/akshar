package com.aksharlens.lens.tracking

import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.TextLine

/** Page motion since the OCR keyframe: a translation in normalised upright coordinates. */
data class PageTransform(val dx: Float, val dy: Float) {
    fun apply(r: NRect) = NRect(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy)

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

    companion object {
        val IDENTITY = PageTransform(0f, 0f)
    }
}
