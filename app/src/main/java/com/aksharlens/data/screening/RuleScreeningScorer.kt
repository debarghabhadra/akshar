package com.aksharlens.data.screening

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.RoundSummary
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.core.contracts.ScreeningScorer
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.SupportFlag

/**
 * The transparent PRD M4 rule, nothing hidden:
 *  - a round with at most 1 of 3 matched becomes a Support Area;
 *  - a round with every item matched becomes a Strength;
 *  - two or more Support Areas -> "May need some support", otherwise "On track".
 * Response time and replays are kept for the parent summary only; they never change the flag.
 * If an item was answered more than once, the last answer counts.
 */
class RuleScreeningScorer : ScreeningScorer {
    override fun score(responses: List<ItemResponse>, lang: Lang, nowMs: Long): ScreeningResult {
        val lastPerItem = responses.associateBy { it.itemId }.values
        val rounds = ScreeningRound.entries.map { round ->
            val rs = lastPerItem.filter { it.round == round }
            RoundSummary(round, rs.count { it.matchedExpected }, rs.size, median(rs.map { it.responseMs }))
        }
        val support = rounds.filter { it.total > 0 && it.matched <= 1 }.map { supportAreaFor(it.round) }
        val strengths = rounds.filter { it.total > 0 && it.matched == it.total }.map { strengthFor(it.round) }
        return ScreeningResult(
            takenAtMs = nowMs,
            lang = lang,
            rounds = rounds,
            flag = if (support.size >= 2) SupportFlag.MAY_NEED_SUPPORT else SupportFlag.ON_TRACK,
            supportAreas = support,
            strengths = strengths,
        )
    }

    companion object {
        fun supportAreaFor(r: ScreeningRound) = when (r) {
            ScreeningRound.LETTER_NAMING -> SupportArea.LETTER_SOUNDS
            ScreeningRound.RHYME -> SupportArea.RHYME
            ScreeningRound.SOUND_MATCH -> SupportArea.FIRST_SOUNDS
        }

        fun strengthFor(r: ScreeningRound) = when (r) {
            ScreeningRound.LETTER_NAMING -> Strength.LETTER_SOUNDS
            ScreeningRound.RHYME -> Strength.RHYME
            ScreeningRound.SOUND_MATCH -> Strength.FIRST_SOUNDS
        }

        fun median(values: List<Long>): Long {
            if (values.isEmpty()) return 0
            val s = values.sorted()
            return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        }
    }
}
