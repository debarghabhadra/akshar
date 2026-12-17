package com.aksharlens.data.progress

/**
 * One spelling per word for tricky-word lists (plan task 37): "Book", "book" and "book," are the
 * same word, shown in lower case. Devanagari has no case, so Hindi words only lose stray
 * punctuation. Pure Kotlin.
 */
object WordKey {
    fun of(word: String): String =
        word.trim().trim { !it.isLetterOrDigit() && (it !in '\u0900'..'\u097F' || it in "\u0964\u0965\u0970") }.lowercase(java.util.Locale.ROOT)

    /** Keeps the first of each word, in order, by [of]. */
    fun distinct(words: List<String>): List<String> = words.map(::of).filter { it.isNotEmpty() }.distinct()
}
