package com.aksharlens.core.contracts

/*
 * Play-based screening ("Quick Check"). Owned by Track C.
 * NOT a diagnosis. Child never sees right/wrong; parents see "On track" or "May need some support".
 */

enum class ScreeningRound(val childTitle: String) {
    LETTER_NAMING("Find the letter"),
    RHYME("Find the rhyme"),
    SOUND_MATCH("Match the sound"),
}

data class ScreeningOption(
    val id: String,
    /** Shown on the 84dp answer card, e.g. "किताब" or "क". */
    val label: String,
    /** Optional illustration key, e.g. "book", "sitar", "farmer". */
    val iconKey: String? = null,
)

data class ScreeningItem(
    val id: String,
    val round: ScreeningRound,
    val lang: Lang,
    /** On-screen prompt, e.g. "Which word matches the sound?" */
    val prompt: String,
    /** What TTS says when the play button is tapped, e.g. "किताब". */
    val spokenPrompt: String,
    val options: List<ScreeningOption>,
    val expectedOptionId: String,
)

/** Recorded silently. [responseMs] is never shown to the child. */
data class ItemResponse(
    val itemId: String,
    val round: ScreeningRound,
    val chosenOptionId: String,
    val matchedExpected: Boolean,
    val responseMs: Long,
    val replays: Int,
)

data class RoundSummary(
    val round: ScreeningRound,
    val matched: Int,
    val total: Int,
    val medianResponseMs: Long,
)

enum class SupportFlag(val parentText: String) {
    ON_TRACK("On track"),
    MAY_NEED_SUPPORT("May need some support"),
}

data class ScreeningResult(
    val id: Long = 0,
    val takenAtMs: Long,
    val lang: Lang,
    val rounds: List<RoundSummary>,
    val flag: SupportFlag,
    val supportAreas: List<SupportArea>,
    val strengths: List<Strength>,
)

interface ScreeningContent {
    /** 3 rounds x 3 items, in play order. */
    fun itemsFor(lang: Lang): List<ScreeningItem>
}

/**
 * Transparent rule (PRD M4): a round with <= 1 of 3 matched becomes a SupportArea;
 * >= 2 SupportAreas -> MAY_NEED_SUPPORT. Rounds with 3/3 become Strengths.
 */
interface ScreeningScorer {
    fun score(responses: List<ItemResponse>, lang: Lang, nowMs: Long): ScreeningResult
}
