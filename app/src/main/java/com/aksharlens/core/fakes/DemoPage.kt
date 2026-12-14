package com.aksharlens.core.fakes

import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.Script
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox

/**
 * The recorded demo page used by fakes and by demo safe mode.
 * Matches the Stitch "Live Lens" screen: "वह किताब पढ़ रहा है।" / "The boy reads his book."
 */
object DemoPage {
    private val hindiLines = listOf(
        "सुबह का समय था।",
        "वह किताब पढ़ रहा है।",
        "बच्चे स्कूल जा रहे थे।",
    )
    private val englishLines = listOf(
        "The boy reads his book.",
        "The teacher opened the book.",
    )

    val page: PageText = buildPage(hindiLines + englishLines)

    /** The word the demo finger rests on. */
    val kitaab: WordBox get() = page.words.first { it.text == "किताब" }

    private fun buildPage(lines: List<String>): PageText {
        var nextId = 0
        val textLines = lines.mapIndexed { li, line ->
            val top = 0.18f + li * 0.12f
            val bottom = top + 0.06f
            val tokens = line.split(" ")
            val totalChars = tokens.sumOf { it.length + 1 }.toFloat()
            var x = 0.08f
            val words = tokens.map { token ->
                val w = 0.84f * (token.length + 1) / totalChars
                val box = NRect(x, top, x + w * 0.9f, bottom)
                x += w
                WordBox(
                    id = nextId++,
                    text = token,
                    box = box,
                    lineIndex = li,
                    script = if (token.any { it in 'ऀ'..'ॿ' }) Script.DEVANAGARI else Script.LATIN,
                )
            }
            TextLine(li, line, NRect(0.08f, top, 0.92f, bottom), words)
        }
        return PageText(pageId = 1L, lines = textLines, recognizedAtMs = 0L, imageWidth = 1080, imageHeight = 1440)
    }

    /**
     * Recorded finger path: slides along line 1, rests under "किताब" for ~2.5 s (triggers decode),
     * moves on to "पढ़", then to the English line. Positions are just BELOW each word.
     * Each entry is (offsetMs from start, fingertip).
     */
    val fingerPath: List<Pair<Long, FingerTip?>> = buildList {
        val line1 = page.lines[1]
        val y = line1.box.bottom + 0.035f
        var t = 0L
        add(t to null); t += 800 // no hand yet
        // Slide in from the left edge to the first word
        for (i in 0..10) {
            add(t to FingerTip(NPoint(0.05f + i * 0.01f, y), 0.9f, t)); t += 50
        }
        // Rest under किताब with tiny jitter
        val k = line1.words[1].box
        for (i in 0 until 50) {
            val jitter = if (i % 2 == 0) 0.002f else -0.002f
            add(t to FingerTip(NPoint(k.centerX + jitter, y + jitter), 0.95f, t)); t += 50
        }
        // Move to पढ़
        val p = line1.words[2].box
        for (i in 0 until 40) {
            add(t to FingerTip(NPoint(p.centerX, y), 0.95f, t)); t += 50
        }
        // Down to the English line, rest under "book."
        val en = page.lines[3]
        val book = en.words.last().box
        for (i in 0 until 40) {
            add(t to FingerTip(NPoint(book.centerX, en.box.bottom + 0.035f), 0.95f, t)); t += 50
        }
        add(t to null)
    }

    val fingerPathDurationMs: Long get() = fingerPath.last().first + 1_000
}
