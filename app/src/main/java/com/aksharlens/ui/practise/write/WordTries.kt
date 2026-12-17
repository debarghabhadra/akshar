package com.aksharlens.ui.practise.write

import com.aksharlens.data.progress.Outcome

/**
 * Write what you hear, try again until right: keeps how a word's first try went while the child
 * writes it again. The first try is what the skill memory learns from, so a word that needed
 * another go still comes back for practice. Any word that needed another go, or was moved past,
 * is reported as [Outcome.HELPED].
 */
class WordTries {
    /** How many times the child has started this word (1 on the first try). */
    var tries = 1
        private set
    private var first: WriteResult? = null

    /** The child asked to write the word again after [notRight]. */
    fun tryAgain(notRight: WriteResult) {
        if (first == null) first = notRight
        tries++
    }

    /** The child wrote it right: [right] on the first try, else the first try's signals. */
    fun right(right: WriteResult): WriteResult = first?.copy(outcome = Outcome.HELPED) ?: right

    /** The child went on to the next word; [current] is the try on screen, if there is one. */
    fun next(current: WriteResult? = null): WriteResult =
        (first ?: current)?.copy(outcome = Outcome.HELPED) ?: WriteResult(Outcome.HELPED, null, emptyList())
}
