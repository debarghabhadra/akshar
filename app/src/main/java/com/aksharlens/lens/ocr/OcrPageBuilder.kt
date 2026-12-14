package com.aksharlens.lens.ocr

import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.Script
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox

/** Recogniser-independent OCR output in image pixels (upright image). */
data class OcrWord(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)
data class OcrLine(val words: List<OcrWord>)

/**
 * Turns raw OCR lines into a contract [PageText]: normalised boxes, reading order
 * (top to bottom, then left to right), stable word ids, per-word script.
 * Pure Kotlin so it is unit-testable without ML Kit.
 */
object OcrPageBuilder {

    fun build(pageId: Long, lines: List<OcrLine>, imageWidth: Int, imageHeight: Int, nowMs: Long): PageText {
        val w = imageWidth.toFloat()
        val h = imageHeight.toFloat()
        val cleaned = lines
            .map { line -> line.words.filter { it.text.isNotBlank() && it.right > it.left && it.bottom > it.top } }
            .filter { it.isNotEmpty() }
            .map { words -> words.sortedBy { it.left } }
            .sortedWith(compareBy({ it.minOf { w -> w.top } + it.maxOf { w -> w.bottom } }, { it.first().left }))

        var nextId = 0
        val textLines = cleaned.mapIndexed { li, words ->
            val boxes = words.map { ow ->
                WordBox(
                    id = nextId++,
                    text = ow.text.trim(),
                    box = NRect(ow.left / w, ow.top / h, ow.right / w, ow.bottom / h),
                    lineIndex = li,
                    script = scriptOf(ow.text),
                )
            }
            TextLine(
                index = li,
                text = boxes.joinToString(" ") { it.text },
                box = NRect(
                    boxes.minOf { it.box.left },
                    boxes.minOf { it.box.top },
                    boxes.maxOf { it.box.right },
                    boxes.maxOf { it.box.bottom },
                ),
                words = boxes,
            )
        }
        return PageText(pageId, textLines, nowMs, imageWidth, imageHeight)
    }

    fun scriptOf(text: String): Script {
        var dev = 0
        var lat = 0
        for (c in text) {
            when {
                (c in '\u0900'..'\u097F' && c !in '\u0964'..'\u096F') || c in '\uA8E0'..'\uA8FF' -> dev++ // danda and digits are not letters
                c in 'A'..'Z' || c in 'a'..'z' -> lat++
            }
        }
        return when {
            dev > 0 && lat > 0 -> Script.MIXED
            dev > 0 -> Script.DEVANAGARI
            lat > 0 -> Script.LATIN
            else -> Script.UNKNOWN
        }
    }
}
