package com.aksharlens.data

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.ReadingProfile
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.SupportArea

/**
 * Builds the parent's Reading Profile from local data only. Pure, so it is unit-tested.
 *
 * Rules (simple and explainable to a parent):
 *  - Strengths and support areas come from the latest Quick Check.
 *  - If two or more tricky words carry ि or ी, "Tricky matras" is added as a support area.
 *  - Nothing is invented: with no Quick Check yet, both lists are empty and the screen says so.
 */
object ProfileAssembler {
    const val MAX_TRICKY_WORDS = 10
    private const val MATRA_WORDS_FOR_SUPPORT = 2

    fun assemble(
        child: ChildProfile?,
        latest: ScreeningResult?,
        trickyWords: List<String>,
        lastEventMs: Long?,
    ): ReadingProfile? {
        child ?: return null
        val tricky = com.aksharlens.data.progress.WordKey.distinct(trickyWords).take(MAX_TRICKY_WORDS)
        val matraWords = tricky.count { w -> w.contains('ि') || w.contains('ी') }
        val support = buildList {
            addAll(latest?.supportAreas.orEmpty())
            if (matraWords >= MATRA_WORDS_FOR_SUPPORT) add(SupportArea.TRICKY_MATRAS)
        }.distinct()
        return ReadingProfile(
            child = child,
            strengths = latest?.strengths.orEmpty(),
            supportAreas = support,
            latestScreening = latest,
            trickyWords = tricky,
            updatedAtMs = maxOf(latest?.takenAtMs ?: 0L, lastEventMs ?: 0L),
        )
    }
}
