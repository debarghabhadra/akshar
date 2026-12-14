package com.aksharlens.core.fakes

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.RoundSummary
import com.aksharlens.core.contracts.ScreeningContent
import com.aksharlens.core.contracts.ScreeningItem
import com.aksharlens.core.contracts.ScreeningOption
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.core.contracts.ScreeningScorer
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.SupportFlag

/** 3 rounds x 3 Hindi items. Track C replaces/extends with reviewed content + English set. */
class FakeScreeningContent : ScreeningContent {
    override fun itemsFor(lang: Lang): List<ScreeningItem> = listOf(
        item("ln1", ScreeningRound.LETTER_NAMING, "Which letter makes this sound?", "क", listOf("क", "ख", "ग"), 0),
        item("ln2", ScreeningRound.LETTER_NAMING, "Which letter makes this sound?", "म", listOf("न", "म", "भ"), 1),
        item("ln3", ScreeningRound.LETTER_NAMING, "Which letter makes this sound?", "ध", listOf("घ", "द", "ध"), 2),
        item("rh1", ScreeningRound.RHYME, "Which word rhymes with 'मोर'?", "मोर", listOf("चोर", "मछली", "घर"), 0),
        item("rh2", ScreeningRound.RHYME, "Which word rhymes with 'नाना'?", "नाना", listOf("पानी", "गाना", "कमल"), 1),
        item("rh3", ScreeningRound.RHYME, "Which word rhymes with 'पेड़'?", "पेड़", listOf("बिल्ली", "आम", "भेड़"), 2),
        item("sm1", ScreeningRound.SOUND_MATCH, "Which word matches the sound?", "किताब", listOf("किताब", "सितार", "किसान"), 0, listOf("book", "sitar", "farmer")),
        item("sm2", ScreeningRound.SOUND_MATCH, "Which word starts with this sound?", "म", listOf("कमल", "मछली", "नल"), 1),
        item("sm3", ScreeningRound.SOUND_MATCH, "Which word matches the sound?", "दीया", listOf("दिया", "दीया", "दया"), 1),
    )

    private fun item(
        id: String, round: ScreeningRound, prompt: String, spoken: String,
        labels: List<String>, expected: Int, icons: List<String?> = listOf(null, null, null),
    ) = ScreeningItem(
        id = id, round = round, lang = Lang.HINDI, prompt = prompt, spokenPrompt = spoken,
        options = labels.mapIndexed { i, l -> ScreeningOption("$id-$i", l, icons[i]) },
        expectedOptionId = "$id-$expected",
    )
}

/** Implements the transparent PRD M4 rule. Track C may keep this as the real scorer. */
class FakeScreeningScorer : ScreeningScorer {
    override fun score(responses: List<ItemResponse>, lang: Lang, nowMs: Long): ScreeningResult {
        val rounds = ScreeningRound.entries.map { round ->
            val rs = responses.filter { it.round == round }
            val times = rs.map { it.responseMs }.sorted()
            RoundSummary(round, rs.count { it.matchedExpected }, rs.size, if (times.isEmpty()) 0 else times[times.size / 2])
        }
        val support = rounds.filter { it.total > 0 && it.matched <= 1 }.map { areaFor(it.round) }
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

    private fun areaFor(r: ScreeningRound) = when (r) {
        ScreeningRound.LETTER_NAMING -> SupportArea.LETTER_SOUNDS
        ScreeningRound.RHYME -> SupportArea.RHYME
        ScreeningRound.SOUND_MATCH -> SupportArea.FIRST_SOUNDS
    }

    private fun strengthFor(r: ScreeningRound) = when (r) {
        ScreeningRound.LETTER_NAMING -> Strength.LETTER_SOUNDS
        ScreeningRound.RHYME -> Strength.RHYME
        ScreeningRound.SOUND_MATCH -> Strength.FIRST_SOUNDS
    }
}
