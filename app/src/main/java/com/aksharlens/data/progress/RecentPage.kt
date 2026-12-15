package com.aksharlens.data.progress

/**
 * The words of the last page read in Live Lens, in reading order, kept in memory only (never on
 * disk). "Check my writing" uses them when the child copied that page (plan W3).
 */
object RecentPage {
    @Volatile var words: List<String> = emptyList()
        private set
    @Volatile var atMs: Long = 0L
        private set

    fun set(words: List<String>, nowMs: Long) {
        if (words.isEmpty()) return
        this.words = words
        atMs = nowMs
    }

    fun clear() { words = emptyList(); atMs = 0L }
}
