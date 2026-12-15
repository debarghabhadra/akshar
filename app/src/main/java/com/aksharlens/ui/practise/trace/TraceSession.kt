package com.aksharlens.ui.practise.trace

/** Progress through one set of cards. Stars count finished cards; there is no score. */
class TraceSession(val cards: List<TraceCard> = TraceCards.all) {
    var index: Int = 0
        private set
    private val done = mutableSetOf<Int>()

    val card: TraceCard get() = cards[index]
    val finishedCount: Int get() = done.size
    val progress: Float get() = (index + 1).toFloat() / cards.size

    fun markDone() {
        done += index
    }

    fun isDone(i: Int = index) = i in done

    /** Jump straight to card [i] (the letter strip). */
    fun goTo(i: Int) {
        index = i.coerceIn(0, cards.size - 1)
    }

    /** Next card, wrapping to the first after the last. */
    fun next() {
        index = (index + 1) % cards.size
    }
}
