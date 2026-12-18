package com.aksharlens.data.handwriting

/** Which way up a page reads better, from the reader's own confidence. */
object WayUp {
    /**
     * Letter-weighted mean of each word's confidence ([letters] to least confident letter).
     * Upside-down writing reads as many short, unsure words, so it scores low; a page with
     * nothing read scores 0.
     */
    fun confidence(words: List<Pair<Int, Double>>): Double {
        val n = words.sumOf { it.first }
        return if (n == 0) 0.0 else words.sumOf { it.first * it.second } / n
    }
}
