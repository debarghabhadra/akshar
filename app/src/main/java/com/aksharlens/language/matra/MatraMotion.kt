package com.aksharlens.language.matra

import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.Glyph
import com.aksharlens.core.contracts.MatraSpec

/**
 * Pure timing and layout rules for [MatraBreakdownCard] (TASKS B5), so they can be unit-tested
 * and Track A / C can see exactly what the card does.
 *
 * Sequence (reduced motion off):
 *  1. Blocks appear one after another, [MatraSpec.BLOCK_STAGGER_MS] apart, each fading and growing
 *     in over [BLOCK_ENTER_MS]. A left ि first appears in its WRITTEN place (left of its consonant).
 *  2. After a short [HOLD_MS] pause, ि slides to its SPOKEN place (right of the consonant) and the
 *     consonant slides left, over [MatraSpec.LEFT_MATRA_SLIDE_MS] (≤ 400 ms). Played once, never looped.
 *  3. The caption "written first, said after" fades in.
 * Reduced motion on: everything is shown at once in spoken order, caption included.
 */
object MatraMotion {
    const val BLOCK_ENTER_MS = 180
    const val HOLD_MS = 250
    const val CAPTION_FADE_MS = 200

    /** Text under the blocks when a word has a left ि. Child-safe, sentence case. */
    const val LEFT_MATRA_CAPTION = "written first, said after"

    fun entryDelayMs(index: Int): Long = index.toLong() * MatraSpec.BLOCK_STAGGER_MS

    /** When the ि slide starts: after the last block has fully appeared, plus a short hold. */
    fun slideDelayMs(blockCount: Int): Long =
        entryDelayMs((blockCount - 1).coerceAtLeast(0)) + BLOCK_ENTER_MS + HOLD_MS

    fun hasLeftMatra(word: DecodedWord): Boolean = word.syllables.any { s -> hasLeftMatra(s.glyphs) }

    fun hasLeftMatra(glyphs: List<Glyph>): Boolean =
        glyphs.any { it.role == ColourRole.MATRA && it.writtenIndex < it.spokenIndex }

    /**
     * For each glyph (given in spoken order), how many block slots it starts away from its spoken
     * place: written rank minus spoken rank. For कि: क = +1 (starts right), ि = -1 (starts left).
     */
    fun slotShifts(glyphs: List<Glyph>): List<Int> {
        val spoken = glyphs.sortedBy { it.spokenIndex }
        val writtenRank = glyphs.sortedBy { it.writtenIndex }.withIndex().associate { (i, g) -> g to i }
        return spoken.mapIndexed { i, g -> (writtenRank[g] ?: i) - i }
    }

    /** Combining signs are drawn on a dotted circle so they never look broken (◌ि, ◌ं). */
    fun blockText(glyph: Glyph): String = when (glyph.role) {
        ColourRole.MATRA, ColourRole.MODIFIER -> "◌${glyph.text}"
        else -> glyph.text
    }

    /** Dark text on light blocks (amber, coral), white text on teal and sage. */
    fun usesDarkText(glyph: Glyph): Boolean {
        val c = MatraSpec.colourFor(glyph)
        return c == MatraSpec.AMBER || c == MatraSpec.CORAL
    }
}
