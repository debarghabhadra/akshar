package com.aksharlens.ui.screening

import com.aksharlens.core.contracts.Clock
import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.ScreeningItem
import com.aksharlens.core.contracts.ScreeningRound

/**
 * Plain state machine for the Quick Check game, so the flow is unit-tested without a phone.
 *
 * Flow: round intro -> 3 items -> next round intro -> ... -> finished.
 * Gentle retry: a tap that doesn't match keeps the child on the item to listen once more, and that
 * option can't be tapped again. Only the first tap of each item is recorded, so the parent result
 * is the same as before. Nothing says "wrong". Response time starts when the item is shown and is
 * never displayed.
 */
class QuickCheckSession(val items: List<ScreeningItem>, private val clock: Clock) {

    sealed interface Step {
        data class RoundIntro(val round: ScreeningRound, val roundNumber: Int) : Step
        data class Item(val item: ScreeningItem, val index: Int) : Step
        data object Finished : Step
    }

    val rounds: List<ScreeningRound> = items.map { it.round }.distinct()
    val roundCount: Int get() = rounds.size

    private val _responses = mutableListOf<ItemResponse>()
    val responses: List<ItemResponse> get() = _responses.toList()

    var step: Step = if (items.isEmpty()) Step.Finished else Step.RoundIntro(items.first().round, 1)
        private set

    private var shownAtMs = 0L
    private var replays = 0
    private val _tried = mutableSetOf<String>()

    /** Options already tapped on the current item that didn't match. */
    val tried: Set<String> get() = _tried.toSet()

    /** Fraction of items answered: progress through steps, never time. */
    val progress: Float get() = if (items.isEmpty()) 1f else _responses.size.toFloat() / items.size

    fun roundNumberOf(round: ScreeningRound) = rounds.indexOf(round) + 1

    /** Child tapped "Let's go" on a round intro. */
    fun startRound() {
        val s = step as? Step.RoundIntro ?: return
        val first = items.indexOfFirst { it.round == s.round }
        showItem(first)
    }

    /** Play / speaker button. Unlimited, counted silently. */
    fun replay() {
        if (step is Step.Item) replays++
    }

    /** Whether [optionId] is the matching option of the item on screen (decides Ollie's words). */
    fun matches(optionId: String): Boolean = (step as? Step.Item)?.item?.expectedOptionId == optionId

    /**
     * Child tapped an option. The first tap of an item is recorded. Returns true when it matched and
     * the game moved on, false when the child stays on the item to listen once more.
     */
    fun answer(optionId: String): Boolean {
        val s = step as? Step.Item ?: return false
        val item = s.item
        if (item.options.none { it.id == optionId } || optionId in _tried) return false
        val matched = optionId == item.expectedOptionId
        if (_tried.isEmpty()) {
            _responses += ItemResponse(
                itemId = item.id,
                round = item.round,
                chosenOptionId = optionId,
                matchedExpected = matched,
                responseMs = (clock.nowMs() - shownAtMs).coerceAtLeast(0),
                replays = replays,
            )
        }
        if (!matched) {
            _tried += optionId
            return false
        }
        val next = s.index + 1
        step = when {
            next > items.lastIndex -> Step.Finished
            items[next].round != item.round -> Step.RoundIntro(items[next].round, roundNumberOf(items[next].round))
            else -> { showItem(next); step }
        }
        return true
    }

    private fun showItem(index: Int) {
        step = Step.Item(items[index], index)
        shownAtMs = clock.nowMs()
        replays = 0
        _tried.clear()
    }
}
