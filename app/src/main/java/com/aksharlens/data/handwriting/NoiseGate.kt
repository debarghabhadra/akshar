package com.aksharlens.data.handwriting

/**
 * Drops "words" that are not writing, so the reader doesn't invent words from a photo's
 * shadows, the paper's edge, the desk or a stray pen mark (port of gate.py in
 * ml/handwriting-ocr). Two rules, each tuned on rae's real pages and on harder copies of them
 * (shadows, blur, crooked on a desk) so that no real page lost a word:
 *  1. A line whose darkest ink is much fainter than the page's writing is not writing: real
 *     pencil and pen lines are dark, shadows and paper edges are grey.
 *  2. A line holding a single short word (at most [LONE_MAX] letters) that the reader is unsure of
 *     is a stray mark, not a word.
 * Pure Kotlin, so tests check it.
 */
object NoiseGate {
    /** A line is faint when its ink is lighter than ink + FAINT x (paper - ink). */
    const val FAINT = 0.5
    /** Pages with less contrast than this between writing and paper are left alone. */
    const val MIN_CONTRAST = 40.0
    const val LONE_MAX = 2

    /**
     * One line as read: [ink] is the 1st percentile of its (lightly blurred) grey crop, [paper]
     * its median, [words] what the reader read on it.
     */
    class Line(val ink: Double, val paper: Double, val words: List<ReadWord>)

    /** The words of each line that are kept (same order and count of lines as [lines]). */
    fun filter(lines: List<Line>): List<List<ReadWord>> {
        if (lines.isEmpty()) return emptyList()
        // the page's writing: the typical ink of lines that carry at least 2 words
        val writing = lines.filter { it.words.size >= 2 }.ifEmpty { lines }
        val ink = Stats.median(writing.map { it.ink }.toDoubleArray())
        val paper = Stats.median(lines.map { it.paper }.toDoubleArray())
        val contrast = paper - ink
        return lines.map { line ->
            when {
                contrast > MIN_CONTRAST && line.ink > ink + FAINT * contrast -> emptyList()
                line.words.size == 1 && isStrayMark(line.words[0]) -> emptyList()
                else -> line.words
            }
        }
    }

    private fun isStrayMark(w: ReadWord): Boolean = !w.sure && w.letters.count { it.letter.isLetter() } <= LONE_MAX

    /** 1st percentile and median of 8-bit pixels (already lightly blurred). */
    fun inkAndPaper(px: ByteArray): Pair<Double, Double> =
        if (px.isEmpty()) 255.0 to 255.0 else Stats.percentileU8(px, 1.0) to Stats.percentileU8(px, 50.0)

}
