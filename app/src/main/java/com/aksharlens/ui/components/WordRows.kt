package com.aksharlens.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Splits a word's pieces (letters or aksharas) into rows so a long word never runs off the
 * screen (Debargha, 2026-12-19: "vegetables" was cut off). Up to [MAX_ONE_ROW] pieces stay on
 * one row; a longer word breaks onto two rows at the syllable break nearest the middle.
 */
object WordRows {
    const val MAX_ONE_ROW = 7

    /**
     * Rows of piece indices. [syllables] are the word's syllables in order (their text joined is
     * the word); a break is only made where a piece and a syllable both end. Falls back to the
     * middle when no syllable break lines up.
     */
    fun rows(pieces: List<String>, syllables: List<String> = emptyList(), maxOneRow: Int = MAX_ONE_ROW): List<IntRange> {
        val n = pieces.size
        if (n <= maxOneRow) return listOf(0 until n)
        // Character offsets where each piece ends, and where each syllable ends.
        val pieceEnds = pieces.runningFold(0) { acc, p -> acc + p.length }.drop(1)
        val sylEnds = syllables.runningFold(0) { acc, s -> acc + s.length }.drop(1).toSet()
        // A break after piece i (1..n-1 pieces on the first row), both rows at most maxOneRow when possible.
        val candidates = (1 until n).filter { pieceEnds[it - 1] in sylEnds }
        val fits = candidates.filter { it <= maxOneRow && n - it <= maxOneRow }
        val half = n / 2.0
        val cut = (fits.ifEmpty { candidates }).minByOrNull { kotlin.math.abs(it - half) } ?: (n + 1) / 2
        return listOf(0 until cut, cut until n)
    }

    /** The box size that lets the longest row fit [widthDp], between [minDp] and [maxDp]. */
    fun boxSize(widthDp: Float, longestRow: Int, gapDp: Float, maxDp: Float, minDp: Float = 36f): Float {
        if (longestRow <= 0) return maxDp
        return ((widthDp - gapDp * (longestRow - 1)) / longestRow).coerceIn(minDp, maxDp)
    }
}

/**
 * Lays out one box per piece of a word in one or two centred rows, with box sizes that fit the
 * width. [box] draws piece [index] at [size].
 */
@Composable
fun WordPieceRows(
    pieces: List<String>,
    syllables: List<String>,
    modifier: Modifier = Modifier,
    maxBox: Dp = 52.dp,
    gap: Dp = 6.dp,
    box: @Composable (index: Int, size: Dp) -> Unit,
) {
    val rows = WordRows.rows(pieces, syllables)
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val size = WordRows.boxSize(maxWidth.value, rows.maxOf { it.count() }, gap.value, maxBox.value).dp
        Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
            rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    r.forEach { i -> box(i, size) }
                }
            }
        }
    }
}
