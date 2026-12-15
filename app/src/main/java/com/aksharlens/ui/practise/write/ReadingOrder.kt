package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.NRect
import kotlin.math.abs

/**
 * Puts handwritten words in reading order. Children's lines slope, so OCR often returns each
 * word as its own "line" and sorting by height scrambles the sentence ("school walked to" for
 * "He walked to school"). Here words are taken left to right, and each joins the row whose last
 * word sits at about its height (following the slope); rows then go top to bottom.
 */
object ReadingOrder {
    fun order(words: List<Pair<String, NRect>>): List<String> {
        if (words.size < 2) return words.map { it.first }
        val rows = mutableListOf<MutableList<Pair<String, NRect>>>()
        for (w in words.sortedBy { it.second.left }) {
            val h = w.second.height.coerceAtLeast(1e-4f)
            val row = rows.filter { r -> abs(r.last().second.centerY - w.second.centerY) <= 0.8f * maxOf(h, r.last().second.height) }
                .minByOrNull { r -> abs(r.last().second.centerY - w.second.centerY) }
            if (row != null) row += w else rows += mutableListOf(w)
        }
        return rows.sortedBy { r -> r.first().second.centerY }.flatMap { r -> r.map { it.first } }
    }
}
